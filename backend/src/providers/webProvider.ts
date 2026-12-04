import { ProviderDocument, SearchProvider } from "./types";
import { decodeHtmlEntities, isWikipediaHost } from "../db/brandRegistry";

export class WebSearchProvider implements SearchProvider {
  name = "NEXUS Live Web Provider";
  category: "All" = "All";

  isConfigured(): boolean {
    return true;
  }

  async search(query: string, page: number = 1, limit: number = 10): Promise<ProviderDocument[]> {
    const trimmed = query.trim();
    if (!trimmed) return [];

    // Optional: Brave Search API if key is configured
    const braveApiKey = process.env.BRAVE_SEARCH_API_KEY;
    if (braveApiKey) {
      try {
        const braveRes = await fetch(
          `https://api.search.brave.com/res/v1/web/search?q=${encodeURIComponent(trimmed)}&count=${limit}&offset=${(page - 1) * limit}`,
          {
            headers: {
              Accept: "application/json",
              "X-Subscription-Token": braveApiKey
            },
            signal: AbortSignal.timeout(4000)
          }
        );
        if (braveRes.ok) {
          const data: any = await braveRes.json();
          const webResults = data.web?.results || [];
          if (webResults.length > 0) {
            return webResults.map((item: any, idx: number) => {
              let host = "web";
              try {
                host = new URL(item.url).hostname.replace(/^www\./, "");
              } catch {}
              const wiki = isWikipediaHost(host);
              return {
                id: `brave-${idx}-${Date.now()}`,
                url: item.url,
                canonicalUrl: item.url,
                title: decodeHtmlEntities(item.title || host),
                snippet: decodeHtmlEntities(item.description || ""),
                domain: host,
                score: wiki ? Math.max(1.0, 4.0 - idx * 0.4) : Math.max(2.0, 14.0 - idx * 0.5),
                crawledAt: new Date().toISOString().split("T")[0],
                category: "All" as const,
                language: item.language || "en",
                source: host,
                faviconUrl: `https://www.google.com/s2/favicons?domain=${host}&sz=64`,
                imageUrl: item.thumbnail?.src || undefined,
                isExternallySourced: true
              };
            });
          }
        }
      } catch (err) {
        console.warn("Brave API search error, falling back:", err);
      }
    }

    // Primary public web search adapter (DuckDuckGo HTML -> Bing HTML -> Wikipedia + Google News)
    const collected: ProviderDocument[] = [];
    const seenUrls = new Set<string>();

    const pushDoc = (url: string, title: string, snippet: string, domain: string, score: number, source: string = domain) => {
      if (!url.startsWith("http://") && !url.startsWith("https://")) return;
      const norm = url.toLowerCase().replace(/\/$/, "");
      if (seenUrls.has(norm)) return;
      seenUrls.add(norm);
      const wiki = isWikipediaHost(domain) || isWikipediaHost(url);
      collected.push({
        id: `web-${collected.length}-${Date.now()}`,
        url,
        canonicalUrl: url,
        title: decodeHtmlEntities(title || domain),
        snippet: decodeHtmlEntities(snippet || `${title} — ${domain}`),
        domain,
        score: wiki ? Math.min(score, 4.0) : score,
        crawledAt: new Date().toISOString().split("T")[0],
        category: "All",
        language: "en",
        source: decodeHtmlEntities(source),
        faviconUrl: `https://www.google.com/s2/favicons?domain=${encodeURIComponent(domain)}&sz=64`,
        isExternallySourced: true
      });
    };

    try {
      const searchUrl = `https://html.duckduckgo.com/html/?q=${encodeURIComponent(trimmed)}`;
      const response = await fetch(searchUrl, {
        headers: {
          "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
          Accept: "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
          "Accept-Language": "en-IN,en;q=0.9"
        },
        signal: AbortSignal.timeout(4500)
      });

      if (response.status === 200) {
        const html = await response.text();
        if (!html.includes("anomaly-modal")) {
          const titleRegex = /<h2 class="result__title">[\s\S]*?<a[^>]*class="result__a"[^>]*href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/g;
          const snippetRegex = /<a class="result__snippet"[^>]*>([\s\S]*?)<\/a>/g;

          const titles: { url: string; title: string }[] = [];
          let m: RegExpExecArray | null;
          while ((m = titleRegex.exec(html)) !== null) {
            const rawHref = m[1];
            let actualUrl = rawHref;
            if (rawHref.includes("uddg=")) {
              try {
                const u = new URL(rawHref.startsWith("http") ? rawHref : "https://duckduckgo.com" + rawHref);
                actualUrl = decodeURIComponent(u.searchParams.get("uddg") || rawHref);
              } catch {
                actualUrl = rawHref;
              }
            }
            const cleanTitle = decodeHtmlEntities(m[2].replace(/<[^>]*>/g, "").trim());
            titles.push({ url: actualUrl, title: cleanTitle });
          }

          const snippets: string[] = [];
          let s: RegExpExecArray | null;
          while ((s = snippetRegex.exec(html)) !== null) {
            snippets.push(decodeHtmlEntities(s[1].replace(/<[^>]*>/g, "").trim()));
          }

          for (let i = 0; i < titles.length; i++) {
            const item = titles[i];
            let host = "";
            try {
              host = new URL(item.url).hostname.replace(/^www\./, "");
            } catch {
              continue;
            }
            pushDoc(item.url, item.title, snippets[i] || "", host, Math.max(2.0, 12.0 - i * 0.4));
          }
        }
      }
    } catch (err: any) {
      console.warn("DDG web fetch warning:", err.message);
    }

    // Fallback 1: Bing HTML Search (handles DDG 202 anti-bot challenges cleanly)
    if (collected.length < 4) {
      try {
        const bingUrl = `https://www.bing.com/search?q=${encodeURIComponent(trimmed)}&cc=IN&setlang=en`;
        const bRes = await fetch(bingUrl, {
          headers: {
            "User-Agent": "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
            Accept: "text/html,application/xhtml+xml",
            "Accept-Language": "en-IN,en;q=0.9"
          },
          signal: AbortSignal.timeout(4500)
        });
        if (bRes.ok) {
          const bHtml = await bRes.text();
          const algoRegex = /<li[^>]*class="[^"]*\bb_algo\b[^"]*"[^>]*>([\s\S]*?)<\/li>/gi;
          let bm: RegExpExecArray | null;
          let idx = 0;
          while ((bm = algoRegex.exec(bHtml)) !== null && collected.length < limit + 6) {
            const block = bm[1];
            const linkMatch = /<h2[^>]*>[\s\S]*?<a[^>]*href="(https?:\/\/[^"]+)"[^>]*>([\s\S]*?)<\/a>/i.exec(block)
              || /<a[^>]*href="(https?:\/\/[^"]+)"[^>]*>([\s\S]*?)<\/a>/i.exec(block);
            if (!linkMatch) continue;
            let destUrl = decodeHtmlEntities(linkMatch[1]);
            // Decode Bing click-redirect `u=a1<base64url>`
            if (destUrl.includes("bing.com/ck/a") && destUrl.includes("u=")) {
              try {
                const uObj = new URL(destUrl);
                const uParam = uObj.searchParams.get("u") || "";
                const b64 = uParam.startsWith("a1") ? uParam.slice(2) : uParam;
                const decoded = Buffer.from(b64.replace(/-/g, "+").replace(/_/g, "/"), "base64").toString("utf8");
                if (decoded.startsWith("http://") || decoded.startsWith("https://")) {
                  destUrl = decoded;
                }
              } catch {}
            }
            let host = "";
            try {
              host = new URL(destUrl).hostname.replace(/^www\./, "");
            } catch {
              continue;
            }
            if (host.endsWith("bing.com")) continue;
            const cleanTitle = decodeHtmlEntities(linkMatch[2].replace(/<[^>]*>/g, " ").replace(/\s+/g, " ").trim());
            const snipMatch = /<div class="b_caption"[^>]*>[\s\S]*?<p[^>]*>([\s\S]*?)<\/p>/i.exec(block)
              || /<p[^>]*>([\s\S]*?)<\/p>/i.exec(block);
            const cleanSnip = snipMatch
              ? decodeHtmlEntities(snipMatch[1].replace(/<[^>]*>/g, " ").replace(/\s+/g, " ").trim())
              : "";
            pushDoc(destUrl, cleanTitle, cleanSnip, host, Math.max(2.0, 11.5 - idx * 0.4));
            idx++;
          }
        }
      } catch (err: any) {
        console.warn("Bing web fallback warning:", err.message);
      }
    }

    // Fallback 2: Wikipedia Search API (using policy-compliant descriptive User-Agent so Wikimedia doesn't 429)
    if (collected.length < 4) {
      try {
        const fallbackUrl = `https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encodeURIComponent(trimmed)}&format=json&utf8=1&srlimit=${Math.min(limit, 5)}&sroffset=${(page - 1) * limit}&srprop=snippet|timestamp`;
        const res = await fetch(fallbackUrl, {
          headers: { "User-Agent": "NEXUS-Search/4.0 (https://nexus.search; support@nexus.search)" },
          signal: AbortSignal.timeout(3500)
        });
        if (res.ok) {
          const data: any = await res.json();
          const items = data.query?.search || [];
          items.forEach((item: any, idx: number) => {
            const cleanSnippet = decodeHtmlEntities((item.snippet || "").replace(/<[^>]*>/g, ""));
            const slug = encodeURIComponent(String(item.title || "").replace(/\s+/g, "_"));
            const pageUrl = `https://en.wikipedia.org/wiki/${slug}`;
            pushDoc(pageUrl, String(item.title || ""), cleanSnippet, "en.wikipedia.org", Math.max(1.5, 3.8 - idx * 0.2), "Wikipedia");
          });
        }
      } catch {}
    }

    // Fallback 3: Google News RSS authoritative news links if still sparse
    if (collected.length < 5) {
      try {
        const rssUrl = `https://news.google.com/rss/search?q=${encodeURIComponent(trimmed)}&hl=en-IN&gl=IN&ceid=IN:en`;
        const nRes = await fetch(rssUrl, {
          headers: { "User-Agent": "NEXUS-Search/4.0" },
          signal: AbortSignal.timeout(3500)
        });
        if (nRes.ok) {
          const xml = await nRes.text();
          const itemRe = /<item>([\s\S]*?)<\/item>/gi;
          let im: RegExpExecArray | null;
          let idx = 0;
          while ((im = itemRe.exec(xml)) !== null && idx < 5) {
            const x = im[1];
            const t = (/<title>([\s\S]*?)<\/title>/i.exec(x)?.[1] || "").replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1").trim();
            const l = (/<link>([\s\S]*?)<\/link>/i.exec(x)?.[1] || "").trim();
            const srcName = (/<source[^>]*>([\s\S]*?)<\/source>/i.exec(x)?.[1] || "News").trim();
            const srcHref = (/<source[^>]*url="([^"]+)"/i.exec(x)?.[1] || "");
            let host = "news.google.com";
            try {
              host = new URL(srcHref || l).hostname.replace(/^www\./, "");
            } catch {}
            if (t && l) {
              pushDoc(l, t, `${t} (${srcName})`, host, Math.max(1.2, 5.5 - idx * 0.3), srcName);
              idx++;
            }
          }
        }
      } catch {}
    }

    const startIdx = (page - 1) * limit;
    return collected.slice(startIdx, startIdx + limit);
  }
}
