import crypto from "crypto";
import { ProductItem, ProviderDocument } from "./types";
import { SqliteFts5Index } from "../db/sqliteIndex";
import { decodeHtmlEntities } from "../db/brandRegistry";

const SHOPPING_INTENT_REGEX =
  /\b(buy|price|cost|best|under|below|above|around|cheap|budget|affordable|deal|deals|discount|offer|offers|sale|shop|shopping|order|online|review|specs|unboxing|combo|pack|kit|phone|smartphone|mobile|laptop|shoes|sneakers|sandals|slippers|watch|smartwatch|headphones|earbuds|earphones|tws|neckband|tv|television|camera|tablet|ipad|macbook|airpods|vivo|iphone|samsung|galaxy|oneplus|realme|redmi|poco|iqoo|oppo|motorola|nothing|xiaomi|pixel|nike|adidas|puma|reebok|bata|campus|sparx|amazon|flipkart|myntra|ajio|nykaa|meesho|croma|purplle|1mg|bigbasket|charger|adapter|powerbank|keyboard|mouse|monitor|router|fridge|refrigerator|washing|ac|cooler|mixer|trimmer|razor|shaver|jacket|hoodie|jeans|kurta|saree|shirt|tshirt|backpack|bag|bottle|perfume|deo|deodorant|facewash|face\s*wash|cleanser|moisturizer|moisturiser|serum|cream|lotion|shampoo|conditioner|soap|oil|gel|scrub|sunscreen|toner|mask|beard|skincare|skin\s*care|haircare|grooming|cosmetics|lipstick|protein|whey|supplement|vitamin|creatine|muuchstac|muchstac|beardo|ustraa|mamaearth|minimalist|cetaphil|nivea|garnier|loreal|mcaffeine|plum|dermaco|dotandkey)\b/i;

const DEVICE_OR_MODEL_REGEX =
  /\b(vivo|iphone|samsung|galaxy|oneplus|realme|redmi|poco|pixel|macbook|ipad|airpods|iqoo|oppo|moto|motorola|lenovo|asus|hp|dell|acer|msi|sony|bose|jbl|boat|noise|fireboltt|fastrack|titan)\s+[a-z0-9+]{1,12}\b/i;

const RETAIL_DOMAIN_REGEX =
  /(amazon\.|flipkart\.|myntra\.|ajio\.|nykaa\.|meesho\.|tatacliq\.|croma\.|reliancedigital\.|vijaysales\.|purplle\.|1mg\.|pharmeasy\.|bigbasket\.|blinkit\.|zepto\.|instamart\.|snapdeal\.|nike\.|adidas\.|puma\.|muuchstac\.|mamaearth\.|beardo\.|beminimalist\.|mcaffeine\.|apple\.|samsung\.|mi\.com|vivo\.|realme\.|oneplus\.|bestbuy\.|walmart\.)/i;

export function isShoppingQuery(query: string): boolean {
  const clean = query.trim();
  if (!clean) return false;
  if (SHOPPING_INTENT_REGEX.test(clean)) return true;
  if (DEVICE_OR_MODEL_REGEX.test(clean)) return true;
  if (/(₹|\$|€|£|rs\.?|inr)\s*\d+/i.test(clean)) return true;
  if (/\b\d{3,6}\b/.test(clean) && /\b(under|below|around|range|rs|inr|for)\b/i.test(clean)) return true;
  return false;
}

export function hasRetailSignals(query: string, webDocs: ProviderDocument[]): boolean {
  if (isShoppingQuery(query)) return true;
  let retailHits = 0;
  for (const d of webDocs) {
    const dom = (d.domain || "").toLowerCase();
    const urlLow = (d.url || "").toLowerCase();
    const txt = `${d.title} ${d.snippet}`;
    if (
      RETAIL_DOMAIN_REGEX.test(dom) ||
      /\/(product|products|dp|gp\/product|p\/itm|shop|buy)\b/i.test(urlLow) ||
      /(₹|Rs\.?\s*[0-9]+|Add to cart|Buy online)/i.test(txt)
    ) {
      retailHits++;
    }
  }
  return retailHits >= 1;
}

export function isUnsafeFetchHost(rawUrl: string): boolean {
  try {
    const u = new URL(rawUrl);
    if (u.protocol !== "http:" && u.protocol !== "https:") return true;
    const h = u.hostname.toLowerCase();
    if (!h || !h.includes(".")) return true;
    if (
      h === "localhost" ||
      h === "127.0.0.1" ||
      h === "0.0.0.0" ||
      h === "::1" ||
      h.endsWith(".local") ||
      h.endsWith(".internal") ||
      h.endsWith(".shivonex.com") ||
      h.endsWith(".civilx.com") ||
      h.startsWith("10.") ||
      h.startsWith("192.168.") ||
      h.startsWith("169.254.") ||
      /^172\.(1[6-9]|2\d|3[0-1])\./.test(h)
    ) {
      return true;
    }
    return false;
  } catch {
    return true;
  }
}

async function isRobotsAllowed(pageUrl: string): Promise<boolean> {
  try {
    const u = new URL(pageUrl);
    const robotsUrl = `${u.protocol}//${u.host}/robots.txt`;
    const res = await fetch(robotsUrl, {
      headers: { "User-Agent": "NEXUS-Spider/4.0" },
      signal: AbortSignal.timeout(1600)
    });
    if (!res.ok) return true;
    const txt = await res.text();
    let inWildcard = false;
    for (const rawLine of txt.split(/\r?\n/)) {
      const line = rawLine.split("#")[0].trim();
      if (!line) continue;
      if (/^user-agent:\s*\*/i.test(line)) {
        inWildcard = true;
      } else if (/^user-agent:/i.test(line)) {
        inWildcard = false;
      } else if (inWildcard && /^disallow:\s*(.+)$/i.test(line)) {
        const rule = line.replace(/^disallow:\s*/i, "").trim();
        if (rule === "/") return false;
        if (rule && u.pathname.startsWith(rule)) return false;
      }
    }
    return true;
  } catch {
    return true;
  }
}

function formatPriceText(amount?: number, currency?: string, rawText?: string): string {
  if (rawText && rawText.trim().length > 0 && /[0-9]/.test(rawText)) {
    const clean = rawText.trim();
    if (/^[₹$€£]/.test(clean) || /(INR|USD|EUR|GBP)/i.test(clean)) return clean;
    if (currency === "INR" || !currency) return `₹${clean}`;
    return `${currency} ${clean}`;
  }
  if (typeof amount === "number" && Number.isFinite(amount) && amount > 0) {
    const cur = (currency || "INR").toUpperCase();
    const sym = cur === "INR" ? "₹" : cur === "USD" ? "$" : cur === "EUR" ? "€" : cur === "GBP" ? "£" : `${cur} `;
    return `${sym}${Math.round(amount).toLocaleString("en-IN")}`;
  }
  return "";
}

function resolveAbsoluteUrl(rawUrl: string, baseUrl: string): string {
  const clean = (rawUrl || "").trim();
  if (!clean || clean.startsWith("data:")) return "";
  try {
    if (clean.startsWith("//")) return `https:${clean}`;
    return new URL(clean, baseUrl).toString();
  } catch {
    return clean.startsWith("http") ? clean : "";
  }
}

function extractMetaTag(html: string, attrName: string, attrVal: string): string {
  const re1 = new RegExp(
    `<meta[^>]*${attrName}=["']${attrVal}["'][^>]*content=["']([^"']+)["']`,
    "i"
  );
  const re2 = new RegExp(
    `<meta[^>]*content=["']([^"']+)["'][^>]*${attrName}=["']${attrVal}["']`,
    "i"
  );
  return decodeHtmlEntities((re1.exec(html)?.[1] || re2.exec(html)?.[1] || "").trim());
}

function extractPriceFromText(text: string): { priceText: string; amount: number; currency: string } | null {
  const m = text.match(/(?:(₹|Rs\.?|INR|\$|USD|€|£)\s*([1-9][0-9,]{1,8}(?:\.\d{1,2})?))/i);
  if (!m) return null;
  const rawSym = m[1].toUpperCase();
  const numStr = m[2].replace(/,/g, "");
  const numeric = parseFloat(numStr);
  if (!Number.isFinite(numeric) || numeric < 20) return null;
  const currency = rawSym === "$" || rawSym === "USD" ? "USD" : rawSym === "€" ? "EUR" : rawSym === "£" ? "GBP" : "INR";
  return {
    priceText: formatPriceText(numeric, currency),
    amount: numeric,
    currency
  };
}

export function extractProductsFromHtml(pageUrl: string, html: string): ProductItem[] {
  const found: ProductItem[] = [];
  let domain = "shop";
  try {
    domain = new URL(pageUrl).hostname.replace(/^www\./, "");
  } catch {}
  const storeName =
    extractMetaTag(html, "property", "og:site_name") ||
    domain.split(".")[0].replace(/^./, (c) => c.toUpperCase());
  const storeLogoUrl = `https://www.google.com/s2/favicons?domain=${encodeURIComponent(domain)}&sz=64`;
  const ogFallbackImg = resolveAbsoluteUrl(
    extractMetaTag(html, "property", "og:image") ||
      extractMetaTag(html, "property", "og:image:secure_url") ||
      extractMetaTag(html, "name", "twitter:image"),
    pageUrl
  );

  // 1. Schema.org JSON-LD Product / Offer / ItemList blocks
  const ldRegex = /<script[^>]*type=["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/gi;
  let match: RegExpExecArray | null;
  while ((match = ldRegex.exec(html)) !== null) {
    try {
      const json = JSON.parse(match[1].trim());
      const queue: any[] = Array.isArray(json) ? [...json] : [json];
      while (queue.length > 0) {
        const node = queue.shift();
        if (!node || typeof node !== "object") continue;
        if (Array.isArray(node["@graph"])) queue.push(...node["@graph"]);
        if (Array.isArray(node.itemListElement)) {
          for (const el of node.itemListElement) {
            queue.push(el?.item || el);
          }
        }
        const typeStr = Array.isArray(node["@type"]) ? node["@type"].join(",") : String(node["@type"] || "");
        if (!/Product|IndividualProduct/i.test(typeStr)) continue;

        const title = decodeHtmlEntities(String(node.name || "").trim());
        const rawImgNode = Array.isArray(node.image) ? node.image[0] : node.image;
        const rawImg = typeof rawImgNode === "string" ? rawImgNode : rawImgNode?.url || rawImgNode?.contentUrl || "";
        const imgUrl = resolveAbsoluteUrl(String(rawImg || ""), pageUrl) || ogFallbackImg;
        const offersRaw = Array.isArray(node.offers) ? node.offers[0] : node.offers;
        const nestedOffer = Array.isArray(offersRaw?.offers) ? offersRaw.offers[0] : offersRaw;
        const rawPrice = nestedOffer?.price ?? nestedOffer?.lowPrice ?? nestedOffer?.priceSpecification?.price;
        const parsedPrice =
          typeof rawPrice === "number" ? rawPrice : parseFloat(String(rawPrice || "").replace(/[^\d.]/g, ""));
        const currency = String(
          nestedOffer?.priceCurrency || (String(rawPrice || "").includes("$") ? "USD" : "INR")
        );
        const priceText = formatPriceText(Number.isFinite(parsedPrice) ? parsedPrice : undefined, currency);
        const prodUrl = resolveAbsoluteUrl(String(nestedOffer?.url || node.url || pageUrl), pageUrl) || pageUrl;
        const rating = parseFloat(String(node.aggregateRating?.ratingValue || ""));
        const reviewCount = parseInt(
          String(node.aggregateRating?.reviewCount || node.aggregateRating?.ratingCount || "0"),
          10
        );
        const avail = String(nestedOffer?.availability || "");
        const delivery = nestedOffer?.shippingDetails
          ? "Free delivery"
          : /free delivery|free shipping/i.test(html)
          ? "Free delivery"
          : undefined;

        if (title && priceText && imgUrl.startsWith("http") && !imgUrl.toLowerCase().endsWith(".svg")) {
          found.push({
            id: `prod_${crypto.createHash("md5").update(`${prodUrl}:${title}`).digest("hex").slice(0, 12)}`,
            title: title.slice(0, 140),
            priceText,
            priceAmount: Number.isFinite(parsedPrice) ? parsedPrice : undefined,
            currency,
            imageUrl: imgUrl,
            productUrl: prodUrl,
            storeName: String(nestedOffer?.seller?.name || storeName),
            storeDomain: domain,
            storeLogoUrl,
            rating: Number.isFinite(rating) && rating > 0 && rating <= 5 ? Math.round(rating * 10) / 10 : undefined,
            reviewCount: reviewCount > 0 ? reviewCount : undefined,
            deliveryInfo: delivery || (avail.includes("InStock") ? "In stock" : undefined),
            inStock: !avail.includes("OutOfStock")
          });
        }
      }
    } catch {
      // Ignore malformed JSON-LD blocks
    }
  }

  // 2. Microdata itemprop="price" + Open Graph product tags
  if (found.length === 0) {
    const ogTitle =
      extractMetaTag(html, "property", "og:title") ||
      extractMetaTag(html, "name", "twitter:title") ||
      decodeHtmlEntities((/<title>([^<]{3,140})<\/title>/i.exec(html)?.[1] || "").trim());
    const ogAmount =
      extractMetaTag(html, "property", "product:price:amount") ||
      extractMetaTag(html, "property", "og:price:amount") ||
      (/itemprop=["']price["'][^>]*content=["']([^"']+)["']/i.exec(html)?.[1] || "");
    const ogCurrency =
      extractMetaTag(html, "property", "product:price:currency") ||
      extractMetaTag(html, "property", "og:price:currency") ||
      (/itemprop=["']priceCurrency["'][^>]*content=["']([^"']+)["']/i.exec(html)?.[1] || "INR");
    const parsed = parseFloat(ogAmount.replace(/[^\d.]/g, ""));
    if (ogTitle && ogFallbackImg.startsWith("http") && Number.isFinite(parsed) && parsed > 0) {
      found.push({
        id: `prod_${crypto.createHash("md5").update(pageUrl).digest("hex").slice(0, 12)}`,
        title: ogTitle.slice(0, 140),
        priceText: formatPriceText(parsed, ogCurrency),
        priceAmount: parsed,
        currency: ogCurrency,
        imageUrl: ogFallbackImg,
        productUrl: pageUrl,
        storeName,
        storeDomain: domain,
        storeLogoUrl,
        deliveryInfo: /free delivery|free shipping/i.test(html) ? "Free delivery" : undefined,
        inStock: true
      });
    }
  }

  // 3. Heuristic price fallback if HTML body shows a realistic retail price alongside og:image / prominent img
  if (found.length === 0) {
    const ogTitle =
      extractMetaTag(html, "property", "og:title") ||
      decodeHtmlEntities((/<title>([^<]{3,140})<\/title>/i.exec(html)?.[1] || "").trim());
    const bodyText = html.replace(/<script[\s\S]*?<\/script>|<style[\s\S]*?<\/style>/gi, " ");
    const parsedPrice = extractPriceFromText(bodyText.slice(0, 60_000));
    let imgCandidate = ogFallbackImg;
    if (!imgCandidate || /(header\/images\/.*logo|vs-logo|brand-logo)/i.test(imgCandidate)) {
      const imgRegex = /<img[^>]*src=["'](https?:\/\/[^"']+\.(?:jpg|jpeg|png|webp)[^"']*)["']/gi;
      let im: RegExpExecArray | null;
      while ((im = imgRegex.exec(html)) !== null) {
        if (!/(logo|icon|sprite|pixel|1x1|avatar|placeholder|banner-ad)/i.test(im[1])) {
          imgCandidate = im[1];
          break;
        }
      }
    }
    if (ogTitle && imgCandidate.startsWith("http") && !imgCandidate.toLowerCase().endsWith(".svg") && parsedPrice) {
      found.push({
        id: `prod_${crypto.createHash("md5").update(pageUrl).digest("hex").slice(0, 12)}`,
        title: ogTitle.slice(0, 140),
        priceText: parsedPrice.priceText,
        priceAmount: parsedPrice.amount,
        currency: parsedPrice.currency,
        imageUrl: imgCandidate,
        productUrl: pageUrl,
        storeName,
        storeDomain: domain,
        storeLogoUrl,
        deliveryInfo: /free delivery|free shipping/i.test(html) ? "Free delivery" : undefined,
        inStock: true
      });
    }
  }

  return found.slice(0, 6);
}

interface DiscoveredRetailCandidate {
  url: string;
  title: string;
  snippet: string;
  domain: string;
}

async function discoverShoppingCandidates(cleanQuery: string): Promise<DiscoveredRetailCandidate[]> {
  const candidates: DiscoveredRetailCandidate[] = [];
  const seen = new Set<string>();
  const ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

  const queries = [
    `${cleanQuery} price buy online`,
    `${cleanQuery} amazon OR flipkart OR croma OR myntra OR reliancedigital`
  ];

  const batches = await Promise.all(
    queries.map(async (q) => {
      try {
        const res = await fetch(`https://html.duckduckgo.com/html/?q=${encodeURIComponent(q)}`, {
          headers: { "User-Agent": ua, Accept: "text/html" },
          signal: AbortSignal.timeout(4000)
        });
        if (!res.ok) return [];
        const html = await res.text();
        const titleRegex =
          /<h2 class="result__title">[\s\S]*?<a[^>]*class="result__a"[^>]*href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/gi;
        const snippetRegex = /<a class="result__snippet"[^>]*>([\s\S]*?)<\/a>/gi;

        const links: Array<{ url: string; title: string }> = [];
        let m: RegExpExecArray | null;
        while ((m = titleRegex.exec(html)) !== null && links.length < 10) {
          let rawUrl = m[1];
          if (rawUrl.includes("uddg=")) {
            try {
              const u = new URL(rawUrl.startsWith("http") ? rawUrl : `https://duckduckgo.com${rawUrl}`);
              rawUrl = u.searchParams.get("uddg") || rawUrl;
            } catch {}
          }
          const title = decodeHtmlEntities(m[2].replace(/<[^>]*>/g, "").trim());
          if (rawUrl.startsWith("http") && !isUnsafeFetchHost(rawUrl)) {
            links.push({ url: rawUrl, title });
          }
        }

        const snippets: string[] = [];
        let s: RegExpExecArray | null;
        while ((s = snippetRegex.exec(html)) !== null && snippets.length < 10) {
          snippets.push(decodeHtmlEntities(s[1].replace(/<[^>]*>/g, "").trim()));
        }

        return links.map((l, idx) => {
          let domain = "shop";
          try {
            domain = new URL(l.url).hostname.replace(/^www\./, "");
          } catch {}
          return {
            url: l.url,
            title: l.title,
            snippet: snippets[idx] || "",
            domain
          };
        });
      } catch {
        return [];
      }
    })
  );

  for (const batch of batches) {
    for (const item of batch) {
      if (seen.has(item.url)) continue;
      seen.add(item.url);
      candidates.push(item);
    }
  }
  return candidates;
}

async function fetchQuickProductImages(queryTitle: string): Promise<string[]> {
  try {
    const res = await fetch(
      `https://api.openverse.org/v1/images/?q=${encodeURIComponent(queryTitle)}&page_size=6`,
      { headers: { "User-Agent": "NEXUS-Shopping/4.0" }, signal: AbortSignal.timeout(2200) }
    );
    if (!res.ok) return [];
    const data: any = await res.json();
    return (data?.results || [])
      .map((r: any) => String(r?.thumbnail || r?.url || ""))
      .filter((u: string) => u.startsWith("http") && !u.toLowerCase().endsWith(".svg"));
  } catch {
    return [];
  }
}

async function fetchAmazonIndiaProducts(cleanQuery: string): Promise<ProductItem[]> {
  const out: ProductItem[] = [];
  try {
    const res = await fetch(`https://www.amazon.in/s?k=${encodeURIComponent(cleanQuery)}`, {
      headers: {
        "User-Agent": "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
        Accept: "text/html,application/xhtml+xml",
        "Accept-Language": "en-IN,en;q=0.9"
      },
      signal: AbortSignal.timeout(4200)
    });
    if (!res.ok) return out;
    const html = await res.text();
    const blocks = html.split(/data-component-type="s-search-result"/).slice(1, 14);
    const seenAsin = new Set<string>();
    for (const b of blocks) {
      const asin = /data-asin="(B[A-Z0-9]{9})"/i.exec(b)?.[1];
      if (!asin || seenAsin.has(asin)) continue;
      seenAsin.add(asin);

      const altTitle =
        /class="s-image"[^>]*alt="([^"]+)"/i.exec(b)?.[1] ||
        /alt="([^"]+)"[^>]*class="s-image"/i.exec(b)?.[1] ||
        /aria-label="([^"]+)"/i.exec(b)?.[1] ||
        "";
      const h2Title = /<h2[^>]*>([\s\S]*?)<\/h2>/i.exec(b)?.[1]?.replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim() || "";
      const rawTitle = altTitle.length > h2Title.length + 4 ? altTitle : h2Title || altTitle;
      const title = decodeHtmlEntities(rawTitle).replace(/^Sponsored Ad\s*-\s*/i, "").trim();

      const img =
        /class="s-image"[^>]*src="(https:\/\/[^"]+)"/i.exec(b)?.[1] ||
        /src="(https:\/\/m\.media-amazon\.com\/images\/I\/[^"]+)"/i.exec(b)?.[1] ||
        "";
      const wholePrice = /class="a-price-whole">([^<]+)</i.exec(b)?.[1] || "";
      const priceNum = parseFloat(wholePrice.replace(/[^\d.]/g, ""));
      if (!title || !img.startsWith("http") || !Number.isFinite(priceNum) || priceNum <= 0) continue;

      const ratingRaw = /class="a-icon-alt">([0-9.]+)\s+out of 5/i.exec(b)?.[1];
      const rating = ratingRaw ? Math.round(parseFloat(ratingRaw) * 10) / 10 : undefined;
      const revRaw =
        /aria-label="([0-9,]+)\s+ratings?"/i.exec(b)?.[1] ||
        /class="a-size-base s-underline-text">([0-9,]+)</i.exec(b)?.[1] ||
        "";
      const reviewCount = parseInt(revRaw.replace(/,/g, ""), 10);
      const delivery = /(FREE delivery[^<]{0,45})/i.exec(b)?.[1]?.replace(/\s+/g, " ").trim() || "Amazon India";
      const prodUrl = `https://www.amazon.in/dp/${asin}`;

      out.push({
        id: `amz_${asin}`,
        title: title.slice(0, 120),
        priceText: formatPriceText(priceNum, "INR"),
        priceAmount: priceNum,
        currency: "INR",
        imageUrl: img,
        productUrl: prodUrl,
        storeName: "Amazon.in",
        storeDomain: "amazon.in",
        storeLogoUrl: "https://www.google.com/s2/favicons?domain=amazon.in&sz=64",
        rating: rating && rating > 0 && rating <= 5 ? rating : undefined,
        reviewCount: Number.isFinite(reviewCount) && reviewCount > 0 ? reviewCount : undefined,
        deliveryInfo: delivery,
        inStock: true
      });
      if (out.length >= 6) break;
    }
  } catch {}
  return out;
}

async function fetchFlipkartProducts(cleanQuery: string): Promise<ProductItem[]> {
  const out: ProductItem[] = [];
  try {
    const res = await fetch(`https://www.flipkart.com/search?q=${encodeURIComponent(cleanQuery)}`, {
      headers: {
        "User-Agent": "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
        Accept: "text/html,application/xhtml+xml",
        "Accept-Language": "en-IN,en;q=0.9"
      },
      signal: AbortSignal.timeout(4000)
    });
    if (!res.ok) return out;
    const html = await res.text();
    const linkRegex = /href="(\/[^"]*\/p\/itm[^"?]+[^"]*)"/gi;
    const seenPath = new Set<string>();
    let m: RegExpExecArray | null;
    while ((m = linkRegex.exec(html)) !== null && out.length < 5) {
      const rel = decodeHtmlEntities(m[1]);
      const basePath = rel.split("?")[0];
      if (seenPath.has(basePath)) continue;
      seenPath.add(basePath);

      const start = Math.max(0, m.index - 400);
      const end = Math.min(html.length, m.index + 2400);
      const slice = html.slice(start, end);
      const img = /(https:\/\/rukminim[0-9]*\.flixcart\.com\/image\/[^"'\\]+)/i.exec(slice)?.[1] || "";
      const title =
        /alt="([^"]{6,140})"/i.exec(slice)?.[1] ||
        /title="([^"]{6,140})"/i.exec(slice)?.[1] ||
        "";
      const priceMatch = /₹\s*([0-9,]{2,8})/.exec(slice);
      const priceNum = priceMatch ? parseFloat(priceMatch[1].replace(/,/g, "")) : 0;
      if (!img.startsWith("http") || !title) continue;

      const prodUrl = `https://www.flipkart.com${rel}`;
      out.push({
        id: `fk_${crypto.createHash("md5").update(basePath).digest("hex").slice(0, 10)}`,
        title: decodeHtmlEntities(title).slice(0, 120),
        priceText: priceNum > 0 ? formatPriceText(priceNum, "INR") : "Check on Flipkart",
        priceAmount: priceNum > 0 ? priceNum : undefined,
        currency: "INR",
        imageUrl: img,
        productUrl: prodUrl,
        storeName: "Flipkart",
        storeDomain: "flipkart.com",
        storeLogoUrl: "https://www.google.com/s2/favicons?domain=flipkart.com&sz=64",
        deliveryInfo: /free delivery/i.test(slice) ? "Free delivery" : "Flipkart",
        inStock: true
      });
    }
  } catch {}
  return out;
}

export class ProductSearchProvider {
  constructor(private sqliteIndex?: SqliteFts5Index) {}

  async searchProducts(query: string, webDocs: ProviderDocument[], limit: number = 10): Promise<ProductItem[]> {
    const clean = query.trim();
    if (!clean || !hasRetailSignals(clean, webDocs)) return [];

    // 1. Query crawled SQLite FTS5 / LIKE products first
    const fromDb = this.sqliteIndex ? this.sqliteIndex.searchProducts(clean, limit) : [];
    const results: ProductItem[] = [...fromDb];
    const seen = new Set(results.map((p) => `${p.storeDomain}:${p.title.toLowerCase().slice(0, 40)}`));

    // 2. Live retail search directly from Amazon.in & Flipkart (Google Shopping-style rich cards)
    if (results.length < limit) {
      const [amzItems, fkItems] = await Promise.all([
        fetchAmazonIndiaProducts(clean),
        fetchFlipkartProducts(clean)
      ]);
      const interleaved: ProductItem[] = [];
      const maxLen = Math.max(amzItems.length, fkItems.length);
      for (let i = 0; i < maxLen; i++) {
        if (i < amzItems.length) interleaved.push(amzItems[i]);
        if (i < fkItems.length) interleaved.push(fkItems[i]);
      }
      for (const prod of interleaved) {
        const k = `${prod.storeDomain}:${prod.title.toLowerCase().slice(0, 40)}`;
        if (!seen.has(k)) {
          seen.add(k);
          results.push(prod);
        }
      }
      if (interleaved.length > 0 && this.sqliteIndex) {
        this.sqliteIndex.upsertProducts(interleaved);
      }
    }

    // 3. Discover & crawl retail/product URLs from web results if still < 5
    let ddgCandidates: DiscoveredRetailCandidate[] = [];
    const candidateUrls = new Set<string>();
    for (const d of webDocs) {
      if (!isUnsafeFetchHost(d.url)) candidateUrls.add(d.url);
    }

    if (results.length < 4) {
      ddgCandidates = await discoverShoppingCandidates(clean);
      for (const c of ddgCandidates) {
        if (!isUnsafeFetchHost(c.url)) candidateUrls.add(c.url);
      }
    }

    const urlsToCrawl = Array.from(candidateUrls).slice(0, 8);
    if (results.length < 5 && urlsToCrawl.length > 0) {
      const extractedBatches = await Promise.all(
        urlsToCrawl.map(async (targetUrl) => {
          try {
            const allowed = await isRobotsAllowed(targetUrl);
            if (!allowed) return [];
            const res = await fetch(targetUrl, {
              headers: {
                "User-Agent": "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36",
                Accept: "text/html,application/xhtml+xml",
                "Accept-Language": "en-IN,en;q=0.9"
              },
              signal: AbortSignal.timeout(3400)
            });
            if (!res.ok) return [];
            const ct = (res.headers.get("content-type") || "").toLowerCase();
            if (!ct.includes("html")) return [];
            const html = (await res.text()).slice(0, 400_000);
            return extractProductsFromHtml(targetUrl, html);
          } catch {
            return [];
          }
        })
      );

      const newlyDiscovered: ProductItem[] = [];
      for (const batch of extractedBatches) {
        for (const prod of batch) {
          const k = `${prod.storeDomain}:${prod.title.toLowerCase().slice(0, 40)}`;
          if (!seen.has(k)) {
            seen.add(k);
            results.push(prod);
            newlyDiscovered.push(prod);
          }
        }
      }

      // 3. Fallback: derive Google-Shopping-like cards from retail DDG / web snippets that contain genuine live prices
      if (results.length < 3) {
        const snippetPool: Array<{ url: string; title: string; snippet: string; domain: string; thumb?: string }> = [
          ...ddgCandidates,
          ...webDocs.map((d) => ({
            url: d.url,
            title: d.title,
            snippet: d.snippet,
            domain: d.domain,
            thumb: d.thumbnailUrl || d.imageUrl
          }))
        ];

        let quickImgs: string[] | null = null;
        let quickIdx = 0;
        for (const item of snippetPool) {
          if (results.length >= limit) break;
          const parsed = extractPriceFromText(`${item.title} ${item.snippet}`);
          if (!parsed) continue;
          const k = `${item.domain}:${item.title.toLowerCase().slice(0, 40)}`;
          if (seen.has(k)) continue;
          let thumb = item.thumb && item.thumb.startsWith("http") ? item.thumb : "";
          if (!thumb) {
            if (quickImgs === null) quickImgs = await fetchQuickProductImages(clean);
            if (quickImgs.length > 0) {
              thumb = quickImgs[quickIdx % quickImgs.length];
              quickIdx++;
            }
          }
          if (!thumb) continue;
          seen.add(k);
          const store = item.domain.split(".")[0].replace(/^./, (c) => c.toUpperCase());
          const prod: ProductItem = {
            id: `prod_snip_${crypto.createHash("md5").update(item.url).digest("hex").slice(0, 12)}`,
            title: item.title.slice(0, 120),
            priceText: parsed.priceText,
            priceAmount: parsed.amount,
            currency: parsed.currency,
            imageUrl: thumb,
            productUrl: item.url,
            storeName: store,
            storeDomain: item.domain,
            storeLogoUrl: `https://www.google.com/s2/favicons?domain=${encodeURIComponent(item.domain)}&sz=64`,
            deliveryInfo: /free delivery|free shipping/i.test(item.snippet) ? "Free delivery" : "Check store",
            inStock: true
          };
          results.push(prod);
          newlyDiscovered.push(prod);
        }
      }

      if (newlyDiscovered.length > 0 && this.sqliteIndex) {
        this.sqliteIndex.upsertProducts(newlyDiscovered);
      }
    }

    return results.slice(0, limit);
  }
}
