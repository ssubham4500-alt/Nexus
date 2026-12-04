import { KnowledgePanelPerson, ProductItem, ProviderDocument } from "./providers/types";
import { isUnsafeFetchHost } from "./providers/productProvider";
import { decodeHtmlEntities } from "./db/brandRegistry";

const DEFAULT_MODEL_CHAIN = [
  process.env.OPENROUTER_MODEL || "meta-llama/llama-3.3-70b-instruct:free",
  "google/gemini-2.0-flash-exp:free",
  "mistralai/mistral-7b-instruct:free"
].filter(Boolean);

export type DetectedLanguage = "en" | "hi" | "hinglish";

export interface DinoUserContext {
  displayName?: string;
  claimedPersona?: string;
  preferredLanguage?: string;
}

/**
 * Detects whether the query is English, Hindi (Devanagari), or Hinglish (Romanized Hindi).
 */
export function detectUserLanguage(text: string): DetectedLanguage {
  const clean = (text || "").trim();
  if (!clean) return "en";

  // Devanagari Unicode block (\u0900-\u097F)
  if (/[\u0900-\u097F]/.test(clean)) {
    return "hi";
  }

  // Common Romanized Hindi words / grammar markers (Hinglish)
  const hinglishWords =
    /\b(kya|kaise|kaisa|kaisi|kaun|kaha|kahan|kyu|kyun|kab|hai|hain|ho|tha|thi|the|karo|karna|chahiye|batao|bataiye|mera|meri|mere|tum|aap|hum|yeh|ye|woh|wo|aur|lekin|par|se|mein|me|ko|ke|ki|ka|nai|nahi|nahin|haan|accha|achha|sasta|sabse|wala|wali|wale|samjhao|matlab|jaankari|jankari|dikhao|kitna|kitni|kitne|kaunsa|kaunsi|kar|de|do|bhi)\b/gi;
  const matches = clean.match(hinglishWords) || [];
  if (matches.length >= 2 || (matches.length === 1 && clean.split(/\s+/).length <= 5)) {
    return "hinglish";
  }
  return "en";
}

function languageInstruction(lang: DetectedLanguage): string {
  switch (lang) {
    case "hi":
      return "The user asked in Hindi (Devanagari). Respond completely in clear, natural Hindi (Devanagari script).";
    case "hinglish":
      return "The user asked in Hinglish (Hindi written in English/Roman letters). Respond naturally in Hinglish using conversational Romanized Hindi.";
    default:
      return "Respond in clear, concise English matching the user's phrasing.";
  }
}

export function ensureAnsweredByDino(text: string): string {
  const trimmed = (text || "").trim();
  if (!trimmed) return "Answered by Dino";
  if (/answered by dino\.?$/i.test(trimmed)) return trimmed;
  return `${trimmed}\n\nAnswered by Dino`;
}

/**
 * Fetches clean readable article/page text from a public URL (SSRF-safe)
 * so Dino AI can answer using actual website content rather than short snippets alone.
 */
export async function fetchReadableWebpageText(url: string, maxChars: number = 1600): Promise<string> {
  if (!url || !url.startsWith("http") || isUnsafeFetchHost(url)) return "";
  try {
    const res = await fetch(url, {
      headers: {
        "User-Agent": "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36",
        Accept: "text/html,application/xhtml+xml,text/plain"
      },
      signal: AbortSignal.timeout(2600)
    });
    if (!res.ok) return "";
    const ct = (res.headers.get("content-type") || "").toLowerCase();
    if (!ct.includes("html") && !ct.includes("text")) return "";
    const html = (await res.text()).slice(0, 260_000);
    const stripped = html
      .replace(/<script[\s\S]*?<\/script>|<style[\s\S]*?<\/style>|<noscript[\s\S]*?<\/noscript>|<svg[\s\S]*?<\/svg>/gi, " ")
      .replace(/<header[\s\S]*?<\/header>|<footer[\s\S]*?<\/footer>|<nav[\s\S]*?<\/nav>|<aside[\s\S]*?<\/aside>|<form[\s\S]*?<\/form>/gi, " ");
    const paragraphs: string[] = [];
    const pRe = /<p[^>]*>([\s\S]*?)<\/p>/gi;
    let pm: RegExpExecArray | null;
    while ((pm = pRe.exec(stripped)) !== null) {
      const text = decodeHtmlEntities(pm[1].replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim());
      if (text.length >= 45 && !/^(cookie|sign in|log in|skip to|menu)/i.test(text)) {
        paragraphs.push(text);
        if (paragraphs.join(" ").length >= maxChars) break;
      }
    }
    if (paragraphs.length > 0) {
      return paragraphs.join(" ").slice(0, maxChars);
    }
    const fallback = decodeHtmlEntities(stripped.replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim());
    return fallback.slice(0, maxChars);
  } catch {
    return "";
  }
}

function buildPersonaContext(persona?: KnowledgePanelPerson | null): string {
  if (!persona) return "";
  return [
    `[NEXUS Persona Profile - ${persona.verified ? "Verified" : "User Submitted/Claimed"}]`,
    `Name: ${persona.fullName} (${persona.subtitle || persona.category})`,
    persona.ageYears ? `Age: ${persona.ageYears} (Born ${persona.dateOfBirth}${persona.isDeceased ? `, Died ${persona.dateOfDeath}` : ""})` : "",
    persona.city || persona.nationality ? `Location/Nationality: ${[persona.city, persona.nationality].filter(Boolean).join(", ")}` : "",
    persona.spouseOrFamily ? `Family/Spouse: ${persona.spouseOrFamily}` : "",
    persona.knownFor ? `Known for: ${persona.knownFor}` : "",
    persona.bio ? `Bio: ${persona.bio.slice(0, 420)}` : "",
    persona.website ? `Official Website: ${persona.website}` : "",
    `Source: ${persona.sourceLabel} (${persona.sourceUrl})`
  ]
    .filter(Boolean)
    .join("\n");
}

function buildProductsContext(products?: ProductItem[]): string {
  if (!products || products.length === 0) return "";
  return [
    "[Real-Time Shopping Products Found]",
    ...products.slice(0, 6).map(
      (p, idx) =>
        `P${idx + 1}: ${p.title} — ${p.priceText} at ${p.storeName} (${p.storeDomain})${p.rating ? `, ★${p.rating}` : ""}${p.deliveryInfo ? `, ${p.deliveryInfo}` : ""} | Link: ${p.productUrl}`
    )
  ].join("\n");
}

function buildUserContextHeader(userContext?: DinoUserContext): string {
  if (!userContext) return "";
  const parts: string[] = [];
  if (userContext.displayName && userContext.displayName !== "Guest Explorer") {
    parts.push(`Signed-in User: ${userContext.displayName}`);
  }
  if (userContext.claimedPersona) {
    parts.push(`User's NEXUS Persona Profile: ${userContext.claimedPersona}`);
  }
  if (userContext.preferredLanguage && userContext.preferredLanguage !== "All") {
    parts.push(`Preferred Search Language Setting: ${userContext.preferredLanguage}`);
  }
  return parts.length > 0 ? `[Personalization]\n${parts.join("\n")}` : "";
}

/**
 * Generates a concise Dino AI Overview strictly using server-side OPENROUTER_API_KEY.
 * Reads deep page body_text, live web content, products, and NEXUS Persona profiles.
 */
export async function generateServerAiOverview(
  query: string,
  topDocs: ProviderDocument[],
  persona?: KnowledgePanelPerson | null,
  extras?: {
    bodyTexts?: Map<string, string>;
    products?: ProductItem[];
    userContext?: DinoUserContext;
  }
): Promise<string | null> {
  if ((!topDocs || topDocs.length === 0) && !persona && (!extras?.products || extras.products.length === 0)) {
    return null;
  }

  const docsSlice = (topDocs || []).slice(0, 4);
  const lang = detectUserLanguage(query);
  const personaCtx = buildPersonaContext(persona);
  const productsCtx = buildProductsContext(extras?.products);
  const userCtx = buildUserContextHeader(extras?.userContext);
  const apiKey = (process.env.OPENROUTER_API_KEY || "").trim();

  if (apiKey) {
    const contextBlock = [
      userCtx,
      personaCtx,
      productsCtx,
      docsSlice
        .map((d, i) => {
          const deep = extras?.bodyTexts?.get(d.url);
          const content = deep && deep.length > d.snippet.length ? deep.slice(0, 750) : d.snippet.slice(0, 320);
          return `[${i + 1}] ${d.title} (${d.url}): ${content}`;
        })
        .join("\n\n")
    ]
      .filter(Boolean)
      .join("\n\n");

    for (const model of DEFAULT_MODEL_CHAIN) {
      try {
        const res = await fetch("https://openrouter.ai/api/v1/chat/completions", {
          method: "POST",
          headers: {
            "Authorization": `Bearer ${apiKey}`,
            "Content-Type": "application/json",
            "HTTP-Referer": process.env.PUBLIC_BASE_URL || "https://nexus.search",
            "X-Title": "Dino AI Overview - NEXUS"
          },
          body: JSON.stringify({
            model,
            messages: [
              {
                role: "system",
                content:
                  `You are Dino AI, the intelligent answer engine inside NEXUS Search. Write a concise, factual 2-4 sentence synthesis answering the user's query using ONLY the numbered web sources, extracted page content, shopping prices, and verified NEXUS Persona data provided. ${languageInstruction(lang)} Cite sources inline as [1], [2], etc. End with 'Answered by Dino'. Do NOT include any branding other than Dino AI.`
              },
              {
                role: "user",
                content: `Query: ${query}\n\nReal-time Sources:\n${contextBlock}`
              }
            ],
            max_tokens: 280,
            temperature: 0.25
          }),
          signal: AbortSignal.timeout(4500)
        });

        if (res.ok) {
          const data: any = await res.json();
          const content = data?.choices?.[0]?.message?.content?.trim();
          if (content && content.length > 20) {
            return ensureAnsweredByDino(content);
          }
        }
      } catch {
        // Try next OpenRouter model
      }
    }
  }

  // Deterministic grounded extractive fallback if OPENROUTER_API_KEY is unset or unavailable
  const intro =
    lang === "hi"
      ? `"${query}" के लिए Dino AI सारांश:`
      : lang === "hinglish"
      ? `"${query}" ke liye Dino AI Overview:`
      : `Dino AI Overview for "${query}":`;

  const points: string[] = [];
  if (persona) {
    points.push(`${persona.fullName} — ${persona.bio.slice(0, 200)} [${persona.sourceLabel}]`);
  }
  if (extras?.products && extras.products.length > 0) {
    const pSummary = extras.products
      .slice(0, 3)
      .map((p) => `${p.title} (${p.priceText} on ${p.storeName})`)
      .join(" • ");
    points.push(`Live Store Prices: ${pSummary}`);
  }
  docsSlice.slice(0, 3).forEach((d, i) => {
    const deep = extras?.bodyTexts?.get(d.url);
    const snippet = (deep && deep.length > 60 ? deep : d.snippet).slice(0, 170);
    points.push(`[${i + 1}] ${d.title} (${d.domain}): ${snippet}`);
  });

  return ensureAnsweredByDino(`${intro}\n\n${points.join("\n\n")}`);
}

/**
 * Generates an enriched Deep Research dossier using server-side OpenRouter proxy if configured.
 */
export async function generateOpenRouterResearchSection(
  query: string,
  sources: Array<{ title: string; url: string; domain: string; snippet: string }>
): Promise<string | null> {
  const apiKey = (process.env.OPENROUTER_API_KEY || "").trim();
  if (!apiKey || sources.length === 0) return null;

  const sourceList = sources
    .slice(0, 6)
    .map((s, i) => `[${i + 1}] ${s.title} (${s.domain}) - ${s.url}\n${s.snippet}`)
    .join("\n\n");

  for (const model of DEFAULT_MODEL_CHAIN) {
    try {
      const res = await fetch("https://openrouter.ai/api/v1/chat/completions", {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${apiKey}`,
          "Content-Type": "application/json",
          "HTTP-Referer": process.env.PUBLIC_BASE_URL || "https://nexus.search",
          "X-Title": "Dino AI Deep Research"
        },
        body: JSON.stringify({
          model,
          messages: [
            {
              role: "system",
              content:
                "You are Dino AI Deep Research for NEXUS. Produce a structured Markdown executive analysis comparing sources, highlighting empirical milestones, and noting open questions. Cite sources inline as [1], [2]."
            },
            {
              role: "user",
              content: `Research Topic: ${query}\n\nDiscovered Sources:\n${sourceList}`
            }
          ],
          max_tokens: 700,
          temperature: 0.3
        }),
        signal: AbortSignal.timeout(9000)
      });
      if (res.ok) {
        const data: any = await res.json();
        const text = data?.choices?.[0]?.message?.content?.trim();
        if (text && text.length > 60) return ensureAnsweredByDino(text);
      }
    } catch {}
  }

  return null;
}

export interface AiModeCitation {
  index: number;
  title: string;
  url: string;
  domain: string;
  faviconUrl: string;
  snippet: string;
}

export interface AiModeChatTurn {
  role: "user" | "assistant";
  content: string;
}

export interface AiModeChatResult {
  answer: string;
  citations: AiModeCitation[];
  followUpQuestions: string[];
}

export function buildCitationsFromDocs(
  docs: ProviderDocument[],
  persona?: KnowledgePanelPerson | null,
  bodyTexts?: Map<string, string>
): AiModeCitation[] {
  const list: AiModeCitation[] = [];
  if (persona) {
    let domain = "personality.shivonex.com";
    try {
      domain = new URL(persona.sourceUrl).hostname.replace(/^www\./, "");
    } catch {}
    list.push({
      index: 1,
      title: `${persona.fullName} — NEXUS Persona`,
      url: persona.sourceUrl,
      domain,
      faviconUrl: `https://www.google.com/s2/favicons?domain=${encodeURIComponent(domain)}&sz=64`,
      snippet: persona.bio.slice(0, 260)
    });
  }
  docs.slice(0, 5).forEach((d) => {
    const deep = bodyTexts?.get(d.url);
    list.push({
      index: list.length + 1,
      title: d.title || d.domain,
      url: d.url,
      domain: d.domain,
      faviconUrl: d.faviconUrl || `https://www.google.com/s2/favicons?domain=${encodeURIComponent(d.domain)}&sz=64`,
      snippet: (deep && deep.length > d.snippet.length ? deep : d.snippet).slice(0, 900)
    });
  });
  return list;
}

export function buildContextualFollowUps(query: string, citations: AiModeCitation[], lang: DetectedLanguage = "en"): string[] {
  const clean = query.trim().replace(/[?.!]+$/, "");
  const topDomain = citations[0]?.domain;
  if (lang === "hi") {
    return [
      `${clean} के बारे में ताज़ा अपडेट क्या हैं?`,
      `${clean} के मुख्य तथ्य और विवरण बताएं`,
      topDomain ? `${topDomain} पर ${clean} का सारांश दिखाएं` : `${clean} का चरण-दर-चरण विवरण दें`
    ];
  }
  if (lang === "hinglish") {
    return [
      `${clean} ke baare mein latest updates kya hain?`,
      `${clean} ke key points aur details batao`,
      topDomain ? `${topDomain} par ${clean} ka summary do` : `${clean} ko step-by-step samjhao`
    ];
  }
  return [
    `What are the latest updates on ${clean}?`,
    `Compare key facts and highlights of ${clean}`,
    topDomain ? `Summarize what ${topDomain} says about ${clean}` : `Give a step-by-step breakdown of ${clean}`
  ];
}

function buildFallbackMarkdownAnswer(
  query: string,
  citations: AiModeCitation[],
  persona?: KnowledgePanelPerson | null,
  products?: ProductItem[]
): string {
  const lang = detectUserLanguage(query);
  if (citations.length === 0 && !persona && (!products || products.length === 0)) {
    const emptyMsg =
      lang === "hi"
        ? `**${query}** के लिए अभी कोई लाइव वेब परिणाम नहीं मिला। कृपया दूसरे शब्दों के साथ फिर से खोजें।`
        : lang === "hinglish"
        ? `**${query}** ke liye abhi live sources nahi mile. Kripya thoda alag keywords se dobara try karein.`
        : `No live web pages matched **${query}** right now. Try rephrasing with more specific keywords or check your connection.`;
    return ensureAnsweredByDino(emptyMsg);
  }

  const header =
    lang === "hi"
      ? `### "${query}" के लिए Dino AI उत्तर`
      : lang === "hinglish"
      ? `### "${query}" ke liye Dino AI Answer`
      : `### Dino AI Answer for "${query}"`;

  const personaLine = persona
    ? `\n\n**NEXUS Persona (${persona.verified ? "Verified" : "Profile"}):** ${persona.fullName} — ${persona.bio.slice(0, 260)}`
    : "";

  const productSection =
    products && products.length > 0
      ? `\n\n**Live Store Listings:**\n` +
        products
          .slice(0, 4)
          .map((p) => `- **${p.title}** — ${p.priceText} on [${p.storeName}](${p.productUrl})`)
          .join("\n")
      : "";

  const bullets = citations
    .slice(0, 4)
    .map((c) => `- **${c.title}** ([${c.domain}](${c.url})) [${c.index}]: ${(c.snippet || "Relevant resource indexed by NEXUS.").slice(0, 240)}`)
    .join("\n");

  return ensureAnsweredByDino(`${header}${personaLine}${productSection}\n\n${bullets}`);
}

export function extractFollowUpsFromMarkdown(
  rawText: string,
  query: string,
  citations: AiModeCitation[],
  lang: DetectedLanguage
): {
  answer: string;
  followUpQuestions: string[];
} {
  const marker = "FOLLOW_UPS:";
  const idx = rawText.lastIndexOf(marker);
  if (idx === -1) {
    return {
      answer: ensureAnsweredByDino(rawText.trim()),
      followUpQuestions: buildContextualFollowUps(query, citations, lang)
    };
  }
  const answer = ensureAnsweredByDino(rawText.slice(0, idx).trim());
  const tail = rawText.slice(idx + marker.length).trim();
  const parsed = tail
    .split(/\n/)
    .map((line) => line.replace(/^[-*\d.)\s]+/, "").trim())
    .filter((line) => line.length > 8 && line.length < 120)
    .slice(0, 4);
  return {
    answer: answer || ensureAnsweredByDino(rawText.trim()),
    followUpQuestions: parsed.length > 0 ? parsed : buildContextualFollowUps(query, citations, lang)
  };
}

export async function generateAiModeResponse(
  query: string,
  history: AiModeChatTurn[],
  topDocs: ProviderDocument[],
  persona?: KnowledgePanelPerson | null,
  extras?: {
    bodyTexts?: Map<string, string>;
    products?: ProductItem[];
    userContext?: DinoUserContext;
  }
): Promise<AiModeChatResult> {
  const citations = buildCitationsFromDocs(topDocs, persona, extras?.bodyTexts);
  const lang = detectUserLanguage(query);
  const apiKey = (process.env.OPENROUTER_API_KEY || "").trim();

  if (apiKey && (citations.length > 0 || persona || (extras?.products?.length || 0) > 0)) {
    const contextBlock = [
      buildUserContextHeader(extras?.userContext),
      buildPersonaContext(persona),
      buildProductsContext(extras?.products),
      citations.map((c) => `[${c.index}] ${c.title} (${c.domain}) - ${c.url}\n${c.snippet}`).join("\n\n")
    ]
      .filter(Boolean)
      .join("\n\n");

    const trimmedHistory = history.slice(-6).map((h) => ({
      role: h.role,
      content: h.content.slice(0, 800)
    }));

    for (const model of DEFAULT_MODEL_CHAIN) {
      try {
        const res = await fetch("https://openrouter.ai/api/v1/chat/completions", {
          method: "POST",
          headers: {
            "Authorization": `Bearer ${apiKey}`,
            "Content-Type": "application/json",
            "HTTP-Referer": process.env.PUBLIC_BASE_URL || "https://nexus.search",
            "X-Title": "Dino AI Mode"
          },
          body: JSON.stringify({
            model,
            messages: [
              {
                role: "system",
                content:
                  `You are Dino AI, the real-time conversational search assistant in NEXUS. ${languageInstruction(lang)} Answer clearly using Markdown (concise headings, bullet points, bold highlights). Cite sources inline using [1], [2], etc. matching the real-time NEXUS extracted page text, shopping listings, and NEXUS Persona profile data provided. End your answer with the exact final line 'Answered by Dino'. After that, output 'FOLLOW_UPS:' followed by 3 short follow-up questions in the same language on separate lines.`
              },
              ...trimmedHistory,
              {
                role: "user",
                content: `Question: ${query}\n\nReal-time NEXUS Context:\n${contextBlock}`
              }
            ],
            max_tokens: 900,
            temperature: 0.3
          }),
          signal: AbortSignal.timeout(15000)
        });

        if (res.ok) {
          const data: any = await res.json();
          const content = data?.choices?.[0]?.message?.content?.trim();
          if (content && content.length > 20) {
            const parsed = extractFollowUpsFromMarkdown(content, query, citations, lang);
            return {
              answer: parsed.answer,
              citations,
              followUpQuestions: parsed.followUpQuestions
            };
          }
        }
      } catch {
        // Try next OpenRouter model
      }
    }
  }

  return {
    answer: buildFallbackMarkdownAnswer(query, citations, persona, extras?.products),
    citations,
    followUpQuestions: buildContextualFollowUps(query, citations, lang)
  };
}

export async function streamAiModeResponse(
  query: string,
  history: AiModeChatTurn[],
  topDocs: ProviderDocument[],
  onToken: (delta: string) => void,
  persona?: KnowledgePanelPerson | null,
  extras?: {
    bodyTexts?: Map<string, string>;
    products?: ProductItem[];
    userContext?: DinoUserContext;
  }
): Promise<AiModeChatResult> {
  const citations = buildCitationsFromDocs(topDocs, persona, extras?.bodyTexts);
  const lang = detectUserLanguage(query);
  const apiKey = (process.env.OPENROUTER_API_KEY || "").trim();

  if (apiKey) {
    const contextBlock = [
      buildUserContextHeader(extras?.userContext),
      buildPersonaContext(persona),
      buildProductsContext(extras?.products),
      citations.map((c) => `[${c.index}] ${c.title} (${c.domain}) - ${c.url}\n${c.snippet}`).join("\n\n")
    ]
      .filter(Boolean)
      .join("\n\n");

    const trimmedHistory = history.slice(-6).map((h) => ({
      role: h.role,
      content: h.content.slice(0, 800)
    }));

    for (const model of DEFAULT_MODEL_CHAIN) {
      try {
        const res = await fetch("https://openrouter.ai/api/v1/chat/completions", {
          method: "POST",
          headers: {
            "Authorization": `Bearer ${apiKey}`,
            "Content-Type": "application/json",
            "HTTP-Referer": process.env.PUBLIC_BASE_URL || "https://nexus.search",
            "X-Title": "Dino AI Mode"
          },
          body: JSON.stringify({
            model,
            stream: true,
            messages: [
              {
                role: "system",
                content:
                  `You are Dino AI, the real-time conversational search assistant in NEXUS. ${languageInstruction(lang)} Answer clearly using Markdown (concise headings, bullet points, bold highlights). Cite real-time grounded web content, shopping products, and NEXUS Persona profiles inline using [1], [2], etc. End your answer with the exact final line 'Answered by Dino'. After that, add 'FOLLOW_UPS:' followed by 3 short follow-up questions in the same language on separate lines.`
              },
              ...trimmedHistory,
              {
                role: "user",
                content: contextBlock
                  ? `Question: ${query}\n\nReal-time NEXUS Context:\n${contextBlock}`
                  : query
              }
            ],
            max_tokens: 900,
            temperature: 0.3
          }),
          signal: AbortSignal.timeout(22000)
        });

        if (res.ok && res.body) {
          const reader = res.body.getReader();
          const decoder = new TextDecoder();
          let buffer = "";
          let fullText = "";

          while (true) {
            const { value, done } = await reader.read();
            if (done) break;
            buffer += decoder.decode(value, { stream: true });
            const lines = buffer.split("\n");
            buffer = lines.pop() || "";

            for (const line of lines) {
              const trimmedLine = line.trim();
              if (!trimmedLine.startsWith("data:")) continue;
              const payload = trimmedLine.slice(5).trim();
              if (payload === "[DONE]") continue;
              try {
                const parsed = JSON.parse(payload);
                const delta = parsed?.choices?.[0]?.delta?.content;
                if (typeof delta === "string" && delta.length > 0) {
                  fullText += delta;
                  onToken(delta);
                }
              } catch {
                // ignore partial SSE JSON
              }
            }
          }

          if (fullText.trim().length > 15) {
            const extracted = extractFollowUpsFromMarkdown(fullText, query, citations, lang);
            return {
              answer: extracted.answer,
              citations,
              followUpQuestions: extracted.followUpQuestions
            };
          }
        }
      } catch {
        // Fallback to next model or grounded deterministic streaming
      }
    }
  }

  // Deterministic grounded streaming fallback when OPENROUTER_API_KEY is not set
  const fallbackText = buildFallbackMarkdownAnswer(query, citations, persona, extras?.products);
  const chunks = fallbackText.match(/(\S+\s*)/g) || [fallbackText];
  for (const chunk of chunks) {
    onToken(chunk);
    await new Promise((r) => setTimeout(r, 14));
  }
  return {
    answer: fallbackText,
    citations,
    followUpQuestions: buildContextualFollowUps(query, citations, lang)
  };
}

/**
 * Summarizes or answers a user question about ANY open website inside the browser.
 */
export async function summarizePageWithDinoAi(input: {
  url: string;
  title?: string;
  textExcerpt?: string;
  question?: string;
  userContext?: DinoUserContext;
}): Promise<string> {
  const question = (input.question || "").trim();
  const lang = detectUserLanguage(question || input.title || "");
  let excerpt = (input.textExcerpt || "").trim();
  if (excerpt.length < 180 && input.url.startsWith("http") && !isUnsafeFetchHost(input.url)) {
    const fetched = await fetchReadableWebpageText(input.url, 2200);
    if (fetched.length > excerpt.length) excerpt = fetched;
  }

  const apiKey = (process.env.OPENROUTER_API_KEY || "").trim();
  if (apiKey && excerpt.length > 40) {
    const prompt = question
      ? `Question about this webpage: ${question}`
      : "Summarize the key points, purpose, and notable takeaways of this webpage in concise Markdown bullet points.";
    for (const model of DEFAULT_MODEL_CHAIN) {
      try {
        const res = await fetch("https://openrouter.ai/api/v1/chat/completions", {
          method: "POST",
          headers: {
            Authorization: `Bearer ${apiKey}`,
            "Content-Type": "application/json",
            "HTTP-Referer": process.env.PUBLIC_BASE_URL || "https://nexus.search",
            "X-Title": "Dino AI Page Reader"
          },
          body: JSON.stringify({
            model,
            messages: [
              {
                role: "system",
                content: `You are Dino AI integrated inside NEXUS Browser. ${languageInstruction(lang)} Base your answer ONLY on the open webpage content provided. End with 'Answered by Dino'.`
              },
              {
                role: "user",
                content: `${buildUserContextHeader(input.userContext)}\nURL: ${input.url}\nTitle: ${input.title || "Webpage"}\n\n${prompt}\n\nExtracted Page Text:\n${excerpt.slice(0, 2600)}`
              }
            ],
            max_tokens: 420,
            temperature: 0.25
          }),
          signal: AbortSignal.timeout(8000)
        });
        if (res.ok) {
          const data: any = await res.json();
          const content = data?.choices?.[0]?.message?.content?.trim();
          if (content && content.length > 20) return ensureAnsweredByDino(content);
        }
      } catch {}
    }
  }

  const sentences = excerpt
    .split(/(?<=[.!?])\s+/)
    .map((s) => s.trim())
    .filter((s) => s.length > 25)
    .slice(0, 4);
  const titleLine = input.title ? `**${input.title}** (${input.url})` : input.url;
  const bullets =
    sentences.length > 0
      ? sentences.map((s) => `- ${s}`).join("\n")
      : `- Page inspected: ${titleLine}`;
  return ensureAnsweredByDino(`### Dino AI Page Summary\n${titleLine}\n\n${bullets}`);
}

/**
 * Assists creators in personality.shivonex.com with a crisp encyclopedic bio & Known For summary.
 */
export async function assistPersonaWithDinoAi(input: {
  fullName: string;
  subtitle?: string;
  category?: string;
  knownFor?: string;
  city?: string;
  bio?: string;
}): Promise<{ bio: string; knownFor: string }> {
  const cleanName = (input.fullName || "").trim() || "Public Figure";
  const apiKey = (process.env.OPENROUTER_API_KEY || "").trim();
  if (apiKey) {
    for (const model of DEFAULT_MODEL_CHAIN) {
      try {
        const res = await fetch("https://openrouter.ai/api/v1/chat/completions", {
          method: "POST",
          headers: {
            Authorization: `Bearer ${apiKey}`,
            "Content-Type": "application/json",
            "HTTP-Referer": process.env.PUBLIC_BASE_URL || "https://nexus.search",
            "X-Title": "Dino AI Persona Assistant"
          },
          body: JSON.stringify({
            model,
            messages: [
              {
                role: "system",
                content:
                  "You are Dino AI helping an author write a neutral, factual 2-3 sentence encyclopedia Knowledge Panel bio and a short Known For line. Return JSON ONLY with keys \"knownFor\" and \"bio\"."
              },
              {
                role: "user",
                content: `Name: ${cleanName}\nSubtitle: ${input.subtitle || ""}\nCategory: ${input.category || ""}\nCity: ${input.city || ""}\nDraft Known For: ${input.knownFor || ""}\nDraft Bio: ${input.bio || ""}`
              }
            ],
            max_tokens: 260,
            temperature: 0.3
          }),
          signal: AbortSignal.timeout(7000)
        });
        if (res.ok) {
          const data: any = await res.json();
          const raw = data?.choices?.[0]?.message?.content?.trim() || "";
          const jsonMatch = /\{[\s\S]*\}/.exec(raw);
          if (jsonMatch) {
            const parsed = JSON.parse(jsonMatch[0]);
            if (parsed?.bio && parsed?.knownFor) {
              return { bio: String(parsed.bio).trim(), knownFor: String(parsed.knownFor).trim() };
            }
          }
        }
      } catch {}
    }
  }

  const role = input.subtitle?.trim() || input.category?.trim() || "Notable Figure";
  const place = input.city?.trim() ? ` based in ${input.city.trim()}` : "";
  const kf = input.knownFor?.trim() || `${role}${place}`;
  const bio =
    input.bio?.trim() && input.bio.trim().length > 40
      ? `${input.bio.trim()} Recognized primarily as ${kf}.`
      : `${cleanName} is a ${role}${place}, widely recognized for ${kf}. Verified profile managed via NEXUS Persona.`;
  return { bio, knownFor: kf };
}

/**
 * Generates actionable Dino AI SEO recommendations for console.shivonex.com page audits.
 */
export async function aiSeoAuditWithDinoAi(audit: {
  url: string;
  httpStatus: number;
  ttfbMs: number;
  title?: string;
  description?: string;
  mobileFriendly: boolean;
  structuredDataTypes?: string[];
  issues?: string[];
}): Promise<string> {
  const apiKey = (process.env.OPENROUTER_API_KEY || "").trim();
  if (apiKey) {
    for (const model of DEFAULT_MODEL_CHAIN) {
      try {
        const res = await fetch("https://openrouter.ai/api/v1/chat/completions", {
          method: "POST",
          headers: {
            Authorization: `Bearer ${apiKey}`,
            "Content-Type": "application/json",
            "HTTP-Referer": process.env.PUBLIC_BASE_URL || "https://nexus.search",
            "X-Title": "Dino AI Console SEO Audit"
          },
          body: JSON.stringify({
            model,
            messages: [
              {
                role: "system",
                content:
                  "You are Dino AI SEO Advisor inside NEXUS Search Console. Give 3 concise, high-impact Markdown action steps based on the audit telemetry. End with 'Answered by Dino'."
              },
              {
                role: "user",
                content: JSON.stringify(audit)
              }
            ],
            max_tokens: 300,
            temperature: 0.25
          }),
          signal: AbortSignal.timeout(7000)
        });
        if (res.ok) {
          const data: any = await res.json();
          const content = data?.choices?.[0]?.message?.content?.trim();
          if (content && content.length > 20) return ensureAnsweredByDino(content);
        }
      } catch {}
    }
  }

  const tips: string[] = [];
  if (audit.issues && audit.issues.length > 0) {
    audit.issues.forEach((iss) => tips.push(`- Fix: ${iss}`));
  }
  if (!audit.structuredDataTypes || audit.structuredDataTypes.length === 0) {
    tips.push("- Add Schema.org JSON-LD (`WebPage`, `Product`, or `Person`) so NEXUS Search & Dino AI can surface rich cards.");
  }
  if (audit.ttfbMs > 700) {
    tips.push(`- Optimize TTFB (${audit.ttfbMs} ms -> aim under 400 ms) using edge caching or compressed assets.`);
  }
  if (tips.length === 0) {
    tips.push("- Strong technical SEO baseline. Submit your XML sitemap in Coverage & Tools to accelerate indexing.");
  }
  return ensureAnsweredByDino(`### Dino AI SEO Recommendations for ${audit.url}\n\n${tips.join("\n")}`);
}
