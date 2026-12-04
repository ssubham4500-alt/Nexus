import crypto from "crypto";
import { ProviderDocument } from "./types";
import { decodeHtmlEntities, matchCuratedBrand } from "../db/brandRegistry";
import { SqliteFts5Index } from "../db/sqliteIndex";
import { isUnsafeFetchHost } from "./productProvider";

interface ImageCandidate {
  id: string;
  imageUrl: string;
  thumbnailUrl: string;
  sourcePage: string;
  domain: string;
  title: string;
  altText: string;
  width?: number;
  height?: number;
  license?: string;
  credit?: string;
  score: number;
  sourceName: string;
  originBucket: "official_brand" | "crawled_fts" | "wikipedia_wikidata" | "wikimedia_commons" | "openverse" | "web_og";
}

export interface ImageSearchWithBreakdown {
  documents: ProviderDocument[];
  debugCounts: Record<string, number>;
}

const OPENVERSE_CACHE = new Map<string, { ts: number; items: ImageCandidate[] }>();
let openverseCooldownUntil = 0;

/**
 * Normalizes complex queries such as "Pralay (missile)" into a progressive
 * list of clean queries for multi-source lookup:
 * ["Pralay (missile)", "Pralay missile", "Pralay"]
 */
export function normalizeImageQueries(rawQuery: string): string[] {
  const original = rawQuery.trim();
  if (!original) return [];

  const noParens = original
    .replace(/\(([^)]*)\)/g, " $1 ")
    .replace(/["'[\]{}?!:;]+/g, " ")
    .replace(/\s+/g, " ")
    .trim();

  const entityOnly = original
    .replace(/\([^)]*\)/g, " ")
    .replace(/["'[\]{}?!:;,.]+/g, " ")
    .replace(/\s+/g, " ")
    .trim();

  const stopWords = new Set(["the", "a", "an", "of", "in", "on", "for", "and", "or", "with", "image", "images", "photo", "photos", "pic", "pics", "wallpaper", "logo", "screenshots"]);
  const keywordOnly = noParens
    .split(/\s+/)
    .filter((w) => w.length > 1 && !stopWords.has(w.toLowerCase()))
    .join(" ");

  const firstToken = entityOnly.split(/\s+/).find((w) => w.length > 2) || "";

  const variants: string[] = [];
  for (const candidate of [noParens, entityOnly, original, keywordOnly, firstToken]) {
    const clean = candidate.trim();
    if (clean && !variants.some((v) => v.toLowerCase() === clean.toLowerCase())) {
      variants.push(clean);
    }
  }
  return variants;
}

export class ImageSearchProvider {
  name = "NEXUS Visual Image Search";
  category: "Images" = "Images";

  constructor(private sqliteIndex?: SqliteFts5Index) {}

  isConfigured(): boolean {
    return true;
  }

  private isValidImageUrl(url: string): boolean {
    if (!url || !url.startsWith("http")) return false;
    const lower = url.toLowerCase();
    // Allow Special:FilePath SVG only when resized via ?width=... (Wikimedia serves raster PNG)
    const isWikimediaRasterizedSvg =
      lower.includes("commons.wikimedia.org/wiki/special:filepath/") && lower.includes("width=");
    const pathPart = lower.split("?")[0];
    if (!isWikimediaRasterizedSvg && pathPart.endsWith(".svg")) return false;
    if (
      lower.includes("favicon") ||
      lower.includes("pixel.") ||
      lower.includes("1x1") ||
      lower.includes("spacer") ||
      lower.includes("spinner") ||
      lower.includes("commons-logo") ||
      lower.includes("wikipedia-logo")
    ) {
      return false;
    }
    return true;
  }

  private async verifyImageUrl(url: string): Promise<boolean> {
    if (!this.isValidImageUrl(url) || isUnsafeFetchHost(url)) return false;
    const headers = {
      "User-Agent": "Mozilla/5.0 (compatible; NEXUS-ImageBot/4.0; +https://nexus.search)",
      Accept: "image/avif,image/webp,image/png,image/jpeg,image/*,*/*;q=0.8"
    };
    try {
      const headRes = await fetch(url, {
        method: "HEAD",
        headers,
        redirect: "follow",
        signal: AbortSignal.timeout(2400)
      });
      if (headRes.ok) {
        const ct = (headRes.headers.get("content-type") || "").toLowerCase();
        if (!ct || ct.startsWith("image/") || ct.includes("octet-stream")) return true;
      }
      if (headRes.status === 405 || headRes.status === 403 || headRes.status === 400) {
        const getRes = await fetch(url, {
          method: "GET",
          headers: { ...headers, Range: "bytes=0-1024" },
          redirect: "follow",
          signal: AbortSignal.timeout(2400)
        });
        if (getRes.ok || getRes.status === 206) {
          const ct = (getRes.headers.get("content-type") || "").toLowerCase();
          return !ct || ct.startsWith("image/") || ct.includes("octet-stream");
        }
      }
      return false;
    } catch {
      try {
        const getRes = await fetch(url, {
          method: "GET",
          headers: { ...headers, Range: "bytes=0-1024" },
          redirect: "follow",
          signal: AbortSignal.timeout(2200)
        });
        if (getRes.ok || getRes.status === 206) {
          const ct = (getRes.headers.get("content-type") || "").toLowerCase();
          return !ct || ct.startsWith("image/") || ct.includes("octet-stream");
        }
      } catch {}
      return false;
    }
  }

  /**
   * Scrapes official brand homepage + sitelinks (e.g., github.com, github.com/features)
   * for OG social cards, Twitter cards, Apple Touch Icons (brand logo), and prominent UI screenshots.
   */
  private async fetchBrandAndOfficialSiteImages(q: string): Promise<ImageCandidate[]> {
    const out: ImageCandidate[] = [];
    const curated = matchCuratedBrand(q);
    const urlsToInspect = new Set<string>();

    if (curated) {
      urlsToInspect.add(curated.url);
      for (const sl of (curated.sitelinks || []).slice(0, 3)) {
        if (sl.url && !isUnsafeFetchHost(sl.url)) urlsToInspect.add(sl.url);
      }
    }

    if (this.sqliteIndex) {
      const topDocs = this.sqliteIndex.search(q, 1, 5);
      for (const d of topDocs) {
        if (d.imageUrl && this.isValidImageUrl(d.imageUrl)) {
          out.push({
            id: `img-brand-doc-${d.id}`,
            imageUrl: d.imageUrl,
            thumbnailUrl: d.thumbnailUrl || d.imageUrl,
            sourcePage: d.url,
            domain: d.domain,
            title: d.title || q,
            altText: d.title || q,
            score: d.isNavigational ? 17.2 : 13.5,
            sourceName: d.domain,
            originBucket: "official_brand"
          });
        }
        if (!isUnsafeFetchHost(d.url) && (d.isNavigational || urlsToInspect.size < 4)) {
          urlsToInspect.add(d.url);
        }
      }
    }

    const brandKeyword = (curated?.key || q.trim().toLowerCase().split(/\s+/)[0] || "").toLowerCase();

    const batches = await Promise.all(
      Array.from(urlsToInspect).slice(0, 5).map(async (targetUrl, pageIdx) => {
        const local: ImageCandidate[] = [];
        try {
          const res = await fetch(targetUrl, {
            headers: {
              "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36",
              Accept: "text/html,application/xhtml+xml"
            },
            redirect: "follow",
            signal: AbortSignal.timeout(3200)
          });
          if (!res.ok) return local;
          const html = (await res.text()).slice(0, 180_000);
          const dom = new URL(targetUrl).hostname.replace(/^www\./, "");
          const titleMatch = html.match(/<title>([^<]+)<\/title>/i);
          const pageTitle = decodeHtmlEntities(titleMatch?.[1] || curated?.title || q).trim();

          const pushImg = (rawSrc: string, label: string, boost: number) => {
            try {
              const abs = new URL(rawSrc.trim(), targetUrl).toString();
              if (!this.isValidImageUrl(abs)) return;
              if (local.some((x) => x.imageUrl === abs)) return;
              local.push({
                id: `img-official-${crypto.createHash("md5").update(abs).digest("hex").slice(0, 10)}`,
                imageUrl: abs,
                thumbnailUrl: abs,
                sourcePage: targetUrl,
                domain: dom,
                title: label || pageTitle,
                altText: label || pageTitle,
                score: boost - pageIdx * 0.25,
                sourceName: dom,
                originBucket: "official_brand"
              });
            } catch {}
          };

          // 1. High-resolution OG / Twitter preview images
          const metaImgPatterns = [
            /<meta[^>]*property=["']og:image(?::secure_url)?["'][^>]*content=["']([^"']+)["']/gi,
            /<meta[^>]*content=["']([^"']+)["'][^>]*property=["']og:image(?::secure_url)?["']/gi,
            /<meta[^>]*name=["']twitter:image(?::src)?["'][^>]*content=["']([^"']+)["']/gi,
            /<meta[^>]*content=["']([^"']+)["'][^>]*name=["']twitter:image(?::src)?["']/gi
          ];
          for (const pat of metaImgPatterns) {
            let m: RegExpExecArray | null;
            while ((m = pat.exec(html)) !== null) {
              pushImg(m[1], `${pageTitle} — Official Preview`, 18.0);
            }
          }

          // 2. Crisp Apple Touch Icon (180x180 official brand app logo)
          const appleIcon =
            html.match(/<link[^>]*rel=["'][^"']*apple-touch-icon[^"']*["'][^>]*href=["']([^"']+)["']/i)?.[1] ||
            html.match(/<link[^>]*href=["']([^"']+)["'][^>]*rel=["'][^"']*apple-touch-icon[^"']*["']/i)?.[1];
          if (appleIcon) {
            pushImg(appleIcon, `${curated?.title || dom} Official Logo`, 17.6);
          }

          // 3. Prominent product / interface / screenshot <img> tags inside official page
          const imgTagRe = /<img\b[^>]*>/gi;
          let im: RegExpExecArray | null;
          let uiImgCount = 0;
          while ((im = imgTagRe.exec(html)) !== null && uiImgCount < 5) {
            const tag = im[0];
            const src =
              tag.match(/\bsrc=["']([^"']+)["']/i)?.[1] ||
              tag.match(/\bdata-src=["']([^"']+)["']/i)?.[1] ||
              "";
            if (!src || src.startsWith("data:")) continue;
            const alt = decodeHtmlEntities(tag.match(/\balt=["']([^"']*)["']/i)?.[1] || "").trim();
            const widthAttr = parseInt(tag.match(/\bwidth=["']?(\d+)/i)?.[1] || "0", 10);
            const isSmallAvatar = widthAttr > 0 && widthAttr < 110;
            if (isSmallAvatar) continue;
            const looksImportant =
              widthAttr >= 160 ||
              /(hero|screenshot|dashboard|copilot|feature|logo|brand|octocat|product|preview|ui|demo)/i.test(`${src} ${alt}`);
            if (looksImportant || (brandKeyword && `${src} ${alt}`.toLowerCase().includes(brandKeyword))) {
              pushImg(src, alt || `${pageTitle} UI`, 16.4 - uiImgCount * 0.2);
              uiImgCount++;
            }
          }
        } catch {}
        return local;
      })
    );

    for (const b of batches) {
      out.push(...b);
    }
    return out;
  }

  private async fetchFromWikipediaAndWikidata(q: string): Promise<ImageCandidate[]> {
    const out: ImageCandidate[] = [];
    const ua = { "User-Agent": "NEXUS-Search/4.0 (https://nexus.search)" };

    // 1. Wikipedia Action API: search pages -> pageimages (pithumbsize=720) + page images list
    try {
      const searchUrl =
        `https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=${encodeURIComponent(q)}` +
        `&gsrlimit=6&prop=pageimages|info&piprop=thumbnail|original&pithumbsize=720&inprop=url&format=json`;
      const res = await fetch(searchUrl, { headers: ua, signal: AbortSignal.timeout(3800) });
      if (res.ok) {
        const data: any = await res.json();
        const pages = Object.values<any>(data?.query?.pages || {});
        const pageTitles: string[] = [];
        const qLower = q.trim().toLowerCase();

        for (let i = 0; i < pages.length; i++) {
          const p = pages[i];
          const title = String(p.title || q);
          pageTitles.push(title);
          const thumb = String(p.thumbnail?.source || "");
          const orig = String(p.original?.source || thumb);
          const pageUrl = String(p.fullurl || `https://en.wikipedia.org/wiki/${encodeURIComponent(title.replace(/ /g, "_"))}`);
          // Note: Wikipedia pithumbsize=720 always returns a raster PNG/JPG even when original is .svg
          const safeOrig = orig.toLowerCase().endsWith(".svg") ? thumb : orig;
          const exactBoost = title.toLowerCase() === qLower ? 3.2 : title.toLowerCase().startsWith(qLower) ? 1.5 : 0;
          if (this.isValidImageUrl(thumb)) {
            out.push({
              id: `img-wp-${p.pageid || i}`,
              imageUrl: safeOrig,
              thumbnailUrl: thumb,
              sourcePage: pageUrl,
              domain: "en.wikipedia.org",
              title,
              altText: title,
              width: Number(p.thumbnail?.width || 0) || undefined,
              height: Number(p.thumbnail?.height || 0) || undefined,
              license: "Wikimedia / Wikipedia CC BY-SA",
              credit: "Wikipedia",
              score: 12.2 + exactBoost - i * 0.25,
              sourceName: "en.wikipedia.org",
              originBucket: "wikipedia_wikidata"
            });
          }
        }

        // Also pull embedded images on the top 2 Wikipedia pages (allowing rasterized SVG thumburl!)
        for (const pt of pageTitles.slice(0, 2)) {
          try {
            const giUrl =
              `https://en.wikipedia.org/w/api.php?action=query&titles=${encodeURIComponent(pt)}` +
              `&generator=images&gimlimit=12&prop=imageinfo&iiprop=url|size|mime|extmetadata&iiurlwidth=640&format=json`;
            const giRes = await fetch(giUrl, { headers: ua, signal: AbortSignal.timeout(3500) });
            if (giRes.ok) {
              const giData: any = await giRes.json();
              const imgPages = Object.values<any>(giData?.query?.pages || {});
              for (const ip of imgPages) {
                const info = ip.imageinfo?.[0];
                if (!info) continue;
                const mime = String(info.mime || "").toLowerCase();
                if (!mime.startsWith("image/") || mime.includes("tiff")) continue;
                const thumb = String(info.thumburl || "");
                const origRaw = String(info.url || "");
                // If original is SVG, use Wikimedia's raster PNG thumburl!
                const resolvedThumb = thumb || (origRaw.toLowerCase().endsWith(".svg") ? "" : origRaw);
                const resolvedFull = origRaw.toLowerCase().endsWith(".svg") ? resolvedThumb : (origRaw || resolvedThumb);
                if (!this.isValidImageUrl(resolvedThumb)) continue;

                const w = Number(info.thumbwidth || info.width || 0);
                const h = Number(info.thumbheight || info.height || 0);
                if (!mime.includes("svg") && ((w > 0 && w < 90) || (h > 0 && h < 90))) continue;

                const meta = info.extmetadata || {};
                const license = decodeHtmlEntities(String(meta.LicenseShortName?.value || "CC BY-SA").replace(/<[^>]*>/g, ""));
                const credit = decodeHtmlEntities(String(meta.Artist?.value || "Wikimedia").replace(/<[^>]*>/g, "")).slice(0, 80);
                const cleanName = decodeHtmlEntities(String(ip.title || "").replace(/^File:/, "").replace(/\.[^/.]+$/, "").replace(/_/g, " "));
                const isLogoOrScreenshot = /(logo|mark|wordmark|icon|screenshot|interface|homepage)/i.test(cleanName);
                out.push({
                  id: `img-wpgi-${ip.pageid || crypto.randomBytes(4).toString("hex")}`,
                  imageUrl: resolvedFull,
                  thumbnailUrl: resolvedThumb,
                  sourcePage: String(info.descriptionurl || resolvedFull),
                  domain: "commons.wikimedia.org",
                  title: cleanName || pt,
                  altText: cleanName || pt,
                  width: w || undefined,
                  height: h || undefined,
                  license,
                  credit,
                  score: isLogoOrScreenshot ? 14.5 : 11.4,
                  sourceName: "en.wikipedia.org",
                  originBucket: "wikipedia_wikidata"
                });
              }
            }
          } catch {}
        }
      }
    } catch {}

    // 2. Wikidata wbsearchentities + P154 (official logo) + P18 (entity image)
    try {
      const wdSearchUrl =
        `https://www.wikidata.org/w/api.php?action=wbsearchentities&search=${encodeURIComponent(q)}&language=en&limit=4&format=json`;
      const res = await fetch(wdSearchUrl, { headers: ua, signal: AbortSignal.timeout(3000) });
      if (res.ok) {
        const data: any = await res.json();
        const qids = (data?.search || []).map((x: any) => x.id).filter(Boolean);
        if (qids.length > 0) {
          const entUrl =
            `https://www.wikidata.org/w/api.php?action=wbgetentities&ids=${encodeURIComponent(qids.join("|"))}&props=claims|labels&languages=en&format=json`;
          const entRes = await fetch(entUrl, { headers: ua, signal: AbortSignal.timeout(3000) });
          if (entRes.ok) {
            const entJson: any = await entRes.json();
            const entities = entJson?.entities || {};
            for (const qid of qids) {
              const ent = entities[qid];
              const label = String(ent?.labels?.en?.value || q);
              const exactLabel = label.toLowerCase() === q.trim().toLowerCase();

              const fileClaims: Array<{ prop: string; file: string; score: number }> = [];
              const p154 = ent?.claims?.P154?.[0]?.mainsnak?.datavalue?.value;
              if (typeof p154 === "string" && p154.trim()) {
                fileClaims.push({ prop: "P154", file: p154.trim(), score: exactLabel ? 15.8 : 13.4 });
              }
              const p18 = ent?.claims?.P18?.[0]?.mainsnak?.datavalue?.value;
              if (typeof p18 === "string" && p18.trim()) {
                fileClaims.push({ prop: "P18", file: p18.trim(), score: exactLabel ? 14.2 : 12.0 });
              }

              for (const fc of fileClaims) {
                const fileName = fc.file.replace(/ /g, "_");
                const rasterUrl = `https://commons.wikimedia.org/wiki/Special:FilePath/${encodeURIComponent(fileName)}?width=720`;
                const fullUrl = fileName.toLowerCase().endsWith(".svg")
                  ? rasterUrl
                  : `https://commons.wikimedia.org/wiki/Special:FilePath/${encodeURIComponent(fileName)}`;
                out.push({
                  id: `img-wd-${qid}-${fc.prop}`,
                  imageUrl: fullUrl,
                  thumbnailUrl: rasterUrl,
                  sourcePage: `https://www.wikidata.org/wiki/${qid}`,
                  domain: "wikidata.org",
                  title: fc.prop === "P154" ? `${label} Official Logo` : label,
                  altText: label,
                  license: "Wikimedia Commons",
                  credit: "Wikidata / Commons",
                  score: fc.score,
                  sourceName: "wikidata.org",
                  originBucket: "wikipedia_wikidata"
                });
              }
            }
          }
        }
      }
    } catch {}

    return out;
  }

  private async fetchFromWikimediaCommons(q: string, limit: number): Promise<ImageCandidate[]> {
    const out: ImageCandidate[] = [];
    try {
      const wikiUrl =
        `https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=${encodeURIComponent(q)}` +
        `&gsrnamespace=6&gsrlimit=${Math.min(18, Math.max(10, limit))}&prop=imageinfo&iiprop=url|size|mime|extmetadata&iiurlwidth=640&format=json`;
      const res = await fetch(wikiUrl, {
        headers: { "User-Agent": "NEXUS-Search/4.0 (+https://nexus.search)" },
        signal: AbortSignal.timeout(4000)
      });
      if (res.ok) {
        const data: any = await res.json();
        const pages = data.query?.pages || {};
        let idx = 0;
        for (const pageId of Object.keys(pages)) {
          const p = pages[pageId];
          const info = p.imageinfo?.[0];
          if (!info || !info.url) continue;
          const mime = String(info.mime || "").toLowerCase();
          if (!mime.startsWith("image/") || mime.includes("tiff")) continue;
          const thumb = String(info.thumburl || "");
          const origRaw = String(info.url || "");
          const resolvedThumb = thumb || (origRaw.toLowerCase().endsWith(".svg") ? "" : origRaw);
          const full = origRaw.toLowerCase().endsWith(".svg") ? resolvedThumb : origRaw;
          if (!this.isValidImageUrl(resolvedThumb)) continue;
          const w = Number(info.thumbwidth || info.width || 0);
          const h = Number(info.thumbheight || info.height || 0);
          if (!mime.includes("svg") && ((w > 0 && w < 90) || (h > 0 && h < 90))) continue;

          const meta = info.extmetadata || {};
          const license = decodeHtmlEntities(String(meta.LicenseShortName?.value || "Wikimedia Commons").replace(/<[^>]*>/g, ""));
          const credit = decodeHtmlEntities(String(meta.Artist?.value || "Wikimedia").replace(/<[^>]*>/g, "")).slice(0, 80);
          const title = decodeHtmlEntities(
            String(p.title || "").replace(/^File:/, "").replace(/\.[^/.]+$/, "").replace(/_/g, " ")
          );
          const isLogo = /(logo|mark|wordmark|icon|screenshot)/i.test(title);
          out.push({
            id: `img-wc-${pageId}`,
            imageUrl: full,
            thumbnailUrl: resolvedThumb,
            sourcePage: String(info.descriptionurl || full),
            domain: "commons.wikimedia.org",
            title: title || q,
            altText: title || q,
            width: w || undefined,
            height: h || undefined,
            license,
            credit,
            score: (isLogo ? 12.6 : 10.2) - idx * 0.16,
            sourceName: "commons.wikimedia.org",
            originBucket: "wikimedia_commons"
          });
          idx++;
        }
      }
    } catch {}
    return out;
  }

  private async fetchFromOpenverse(q: string, page: number, limit: number): Promise<ImageCandidate[]> {
    const cacheKey = `${q.toLowerCase()}::${page}`;
    const cached = OPENVERSE_CACHE.get(cacheKey);
    if (cached && Date.now() - cached.ts < 15 * 60 * 1000) {
      return cached.items;
    }
    if (Date.now() < openverseCooldownUntil) return [];

    const out: ImageCandidate[] = [];
    try {
      const url = `https://api.openverse.org/v1/images/?q=${encodeURIComponent(q)}&page=${page}&page_size=${Math.min(20, limit)}`;
      const res = await fetch(url, {
        headers: {
          "User-Agent": "NEXUS-Search/4.0 (+https://nexus.search)",
          Accept: "application/json"
        },
        signal: AbortSignal.timeout(4200)
      });
      if (res.status === 429) {
        openverseCooldownUntil = Date.now() + 60_000;
        return [];
      }
      if (res.ok) {
        const data: any = await res.json();
        const items = data.results || [];
        for (let i = 0; i < items.length; i++) {
          const item = items[i];
          const full = String(item.url || "");
          const thumb = String(item.thumbnail || full);
          const landing = String(item.foreign_landing_url || full);
          const w = Number(item.width || 0);
          const h = Number(item.height || 0);
          if ((w > 0 && w < 100) || (h > 0 && h < 100)) continue;
          if (!this.isValidImageUrl(full) || !this.isValidImageUrl(thumb)) continue;
          let host = "openverse.org";
          try {
            host = new URL(landing).hostname.replace(/^www\./, "");
          } catch {}
          const title = decodeHtmlEntities(item.title || q);
          const tagNames = Array.isArray(item.tags)
            ? item.tags.map((t: any) => String(t?.name || "")).join(" ").toLowerCase()
            : "";
          const metaBlob = `${title} ${tagNames} ${landing}`.toLowerCase();
          const qLower = q.trim().toLowerCase();
          const isCuratedBrandQuery = Boolean(matchCuratedBrand(q));
          const hasBrandMatch =
            metaBlob.includes(qLower) ||
            qLower.split(/\s+/).filter((w) => w.length >= 3).some((w) => metaBlob.includes(w));
          // For brand searches like "SpaceX" or "GitHub", reject random off-topic stock portraits/photos
          if (isCuratedBrandQuery && !hasBrandMatch) continue;
          const relevanceBoost = hasBrandMatch ? 2.1 : -2.0;
          out.push({
            id: `img-ov-${item.id || i}`,
            imageUrl: full,
            thumbnailUrl: thumb,
            sourcePage: landing,
            domain: host,
            title,
            altText: title,
            width: w || undefined,
            height: h || undefined,
            license: item.license ? `${String(item.license).toUpperCase()} ${item.license_version || ""}`.trim() : undefined,
            credit: item.creator ? String(item.creator).slice(0, 80) : undefined,
            score: 8.8 + relevanceBoost - i * 0.15,
            sourceName: "openverse.org",
            originBucket: "openverse"
          });
        }
        OPENVERSE_CACHE.set(cacheKey, { ts: Date.now(), items: out });
      }
    } catch {}
    return out;
  }

  async searchWithBreakdown(query: string, page: number = 1, limit: number = 24): Promise<ImageSearchWithBreakdown> {
    const variants = normalizeImageQueries(query);
    if (variants.length === 0) {
      return { documents: [], debugCounts: {} };
    }

    const debugCounts: Record<string, number> = {
      official_brand: 0,
      crawled_fts: 0,
      wikipedia_wikidata: 0,
      wikimedia_commons: 0,
      openverse: 0,
      web_og: 0,
      validated_total: 0
    };

    const allCandidates: ImageCandidate[] = [];
    const seenUrls = new Set<string>();

    const pushBatch = (batch: ImageCandidate[]) => {
      for (const c of batch) {
        const key = c.imageUrl.split("?")[0].toLowerCase();
        if (seenUrls.has(key)) continue;
        seenUrls.add(key);
        allCandidates.push(c);
        debugCounts[c.originBucket] = (debugCounts[c.originBucket] || 0) + 1;
      }
    };

    // Always inspect official brand site & Wikimedia/Wikidata logos on primary query first
    const brandImgs = await this.fetchBrandAndOfficialSiteImages(query);
    pushBatch(brandImgs);

    // Progressive fallback loop across normalized query variants until >= 20 images gathered
    for (let vIdx = 0; vIdx < variants.length; vIdx++) {
      const qVariant = variants[vIdx];

      const crawledDocs = this.sqliteIndex ? this.sqliteIndex.searchCrawledImages(qVariant, 12) : [];
      pushBatch(
        crawledDocs.map((d) => ({
          id: d.id,
          imageUrl: d.imageUrl || "",
          thumbnailUrl: d.thumbnailUrl || d.imageUrl || "",
          sourcePage: d.url,
          domain: d.domain,
          title: d.title,
          altText: d.altText || d.title,
          width: d.width,
          height: d.height,
          license: d.license,
          credit: d.credit,
          score: d.score + (vIdx === 0 ? 1.8 : 0),
          sourceName: d.domain,
          originBucket: "crawled_fts" as const
        }))
      );

      const [wpWd, commons, ov] = await Promise.all([
        this.fetchFromWikipediaAndWikidata(qVariant),
        this.fetchFromWikimediaCommons(qVariant, limit),
        this.fetchFromOpenverse(qVariant, page, limit)
      ]);

      pushBatch(wpWd);
      pushBatch(commons);
      pushBatch(ov);

      if (allCandidates.length >= 20) break;
    }

    const sorted = allCandidates.sort((a, b) => b.score - a.score).slice(0, Math.max(limit * 2, 36));

    // Parallel relaxed validation (HEAD + GET range fallback)
    const checks = await Promise.all(
      sorted.map(async (c) => ({
        candidate: c,
        ok: await this.verifyImageUrl(c.thumbnailUrl || c.imageUrl)
      }))
    );

    const validatedCandidates = checks.filter((x) => x.ok).map((x) => x.candidate);
    // Preserve official brand / Wikimedia / Openverse even if HEAD is rate-limited
    const finalPool =
      validatedCandidates.length >= 6
        ? validatedCandidates
        : Array.from(
            new Map(
              [
                ...validatedCandidates,
                ...sorted.filter((c) =>
                  c.originBucket === "official_brand" ||
                  c.originBucket === "wikipedia_wikidata" ||
                  c.originBucket === "wikimedia_commons" ||
                  c.originBucket === "openverse"
                )
              ].map((c) => [c.imageUrl, c])
            ).values()
          );

    debugCounts.validated_total = finalPool.length;
    console.info(`[ImageSearch] query="${query}" variants=${JSON.stringify(variants)} counts=${JSON.stringify(debugCounts)}`);

    const documents: ProviderDocument[] = finalPool.slice(0, limit).map((c) => ({
      id: c.id,
      url: c.sourcePage,
      canonicalUrl: c.sourcePage,
      title: c.title,
      snippet: c.altText,
      domain: c.domain,
      score: c.score,
      crawledAt: new Date().toISOString().split("T")[0],
      category: "Images",
      language: "en",
      source: c.sourceName,
      isExternallySourced: c.originBucket !== "crawled_fts",
      imageUrl: c.imageUrl,
      thumbnailUrl: c.thumbnailUrl,
      width: c.width,
      height: c.height,
      altText: c.altText,
      license: c.license,
      credit: c.credit
    }));

    return { documents, debugCounts };
  }

  async search(query: string, page: number = 1, limit: number = 24): Promise<ProviderDocument[]> {
    const res = await this.searchWithBreakdown(query, page, limit);
    return res.documents;
  }
}
