import { ProviderDocument, SearchProvider } from "./types";
import { decodeHtmlEntities } from "../db/brandRegistry";

interface NewsFeedDef {
  name: string;
  domain: string;
  rssUrl: string;
}

const MAJOR_NEWS_FEEDS: NewsFeedDef[] = [
  { name: "BBC News", domain: "bbc.com", rssUrl: "https://feeds.bbci.co.uk/news/rss.xml" },
  { name: "BBC Technology", domain: "bbc.com", rssUrl: "https://feeds.bbci.co.uk/news/technology/rss.xml" },
  { name: "The Hindu", domain: "thehindu.com", rssUrl: "https://www.thehindu.com/news/feeder/default.rss" },
  { name: "Times of India", domain: "timesofindia.indiatimes.com", rssUrl: "https://timesofindia.indiatimes.com/rssfeedstopstories.cms" },
  { name: "NDTV", domain: "ndtv.com", rssUrl: "https://feeds.feedburner.com/ndtvnews-top-stories" },
  { name: "Hindustan Times", domain: "hindustantimes.com", rssUrl: "https://www.hindustantimes.com/feeds/rss/top-news/rssfeed.xml" },
  { name: "TechCrunch", domain: "techcrunch.com", rssUrl: "https://techcrunch.com/feed/" },
  { name: "The Verge", domain: "theverge.com", rssUrl: "https://www.theverge.com/rss/index.xml" }
];

function formatTimeAgo(dateInput: string): { label: string; timestampMs: number } {
  if (!dateInput) return { label: "Recent", timestampMs: Date.now() - 86400000 };
  const ms = Date.parse(dateInput);
  if (!Number.isFinite(ms)) return { label: dateInput.slice(0, 20), timestampMs: Date.now() - 86400000 };
  const diffSec = Math.max(1, Math.floor((Date.now() - ms) / 1000));
  if (diffSec < 60) return { label: `${diffSec}s ago`, timestampMs: ms };
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 60) return { label: `${diffMin}m ago`, timestampMs: ms };
  const diffHr = Math.floor(diffMin / 60);
  if (diffHr < 24) return { label: `${diffHr}h ago`, timestampMs: ms };
  const diffDay = Math.floor(diffHr / 24);
  if (diffDay < 7) return { label: `${diffDay}d ago`, timestampMs: ms };
  return {
    label: new Date(ms).toLocaleDateString("en-US", { month: "short", day: "numeric" }),
    timestampMs: ms
  };
}

function stripCdataAndTags(raw: string): string {
  return decodeHtmlEntities(
    raw
      .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
      .replace(/<[^>]+>/g, " ")
      .trim()
  );
}

function extractTag(xml: string, tag: string): string {
  const m = xml.match(new RegExp(`<${tag}(?:\\s[^>]*)?>([\\s\\S]*?)<\\/${tag}>`, "i"));
  return m ? m[1].trim() : "";
}

function extractImageFromRssItem(itemXml: string, rawDesc: string): string {
  const mediaThumb = itemXml.match(/<media:thumbnail[^>]*url=["']([^"']+)["']/i)?.[1];
  if (mediaThumb?.startsWith("http")) return mediaThumb;

  const mediaContent = itemXml.match(/<media:content[^>]*url=["']([^"']+)["']/i)?.[1];
  if (mediaContent?.startsWith("http") && !mediaContent.endsWith(".mp4")) return mediaContent;

  const enclosure = itemXml.match(/<enclosure[^>]*url=["']([^"']+)["'][^>]*type=["']image/i)?.[1];
  if (enclosure?.startsWith("http")) return enclosure;

  const imgInDesc = rawDesc.match(/<img[^>]*src=["']([^"']+)["']/i)?.[1];
  if (imgInDesc?.startsWith("http")) return imgInDesc;

  return "";
}

export class NewsSearchProvider implements SearchProvider {
  name = "NEXUS Live News Aggregator";
  category: "News" = "News";

  isConfigured(): boolean {
    return true;
  }

  private async fetchOgImageQuick(url: string): Promise<string> {
    try {
      const res = await fetch(url, {
        headers: { "User-Agent": "Mozilla/5.0 NEXUS-NewsBot/3.0" },
        signal: AbortSignal.timeout(1800)
      });
      if (!res.ok) return "";
      const html = (await res.text()).slice(0, 32000);
      const og =
        html.match(/<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']/i)?.[1] ||
        html.match(/<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:image["']/i)?.[1] ||
        html.match(/<meta[^>]+name=["']twitter:image["'][^>]+content=["']([^"']+)["']/i)?.[1];
      return og && og.startsWith("http") ? og : "";
    } catch {
      return "";
    }
  }

  async search(query: string, page: number = 1, limit: number = 15): Promise<ProviderDocument[]> {
    const trimmed = query.trim();
    if (!trimmed) return [];

    const queryTokens = trimmed
      .toLowerCase()
      .split(/\s+/)
      .filter((t) => t.length > 1);

    const collected: Array<{ doc: ProviderDocument; ts: number }> = [];

    await Promise.all([
      // 1. Direct Major News RSS/Atom Feeds (BBC, The Hindu, TOI, NDTV, HT, TechCrunch, The Verge)
      ...MAJOR_NEWS_FEEDS.map(async (feed) => {
        try {
          const res = await fetch(feed.rssUrl, {
            headers: {
              "User-Agent": "NEXUS-NewsReader/3.0 (+https://nexus.search)",
              Accept: "application/rss+xml, application/atom+xml, application/xml, text/xml"
            },
            signal: AbortSignal.timeout(3200)
          });
          if (!res.ok) return;
          const xml = await res.text();
          const entries = xml.match(/<(?:item|entry)[\s>][\s\S]*?<\/(?:item|entry)>/gi) || [];
          for (let i = 0; i < Math.min(entries.length, 25); i++) {
            const entry = entries[i];
            const headline = stripCdataAndTags(extractTag(entry, "title"));
            let link = stripCdataAndTags(extractTag(entry, "link"));
            if (!link) {
              link = entry.match(/<link[^>]*href=["']([^"']+)["']/i)?.[1] || "";
            }
            const rawDesc = extractTag(entry, "description") || extractTag(entry, "summary") || extractTag(entry, "content");
            const snippet = stripCdataAndTags(rawDesc).slice(0, 220);
            const pubDateRaw = stripCdataAndTags(
              extractTag(entry, "pubDate") || extractTag(entry, "published") || extractTag(entry, "updated")
            );
            const img = extractImageFromRssItem(entry, rawDesc);

            if (!headline || !link.startsWith("http")) continue;

            const hay = `${headline} ${snippet}`.toLowerCase();
            const matchCount = queryTokens.filter((t) => hay.includes(t)).length;
            if (matchCount === 0) continue;

            const { label: timeAgo, timestampMs } = formatTimeAgo(pubDateRaw);
            const recencyHours = Math.max(0.5, (Date.now() - timestampMs) / (1000 * 60 * 60));
            const score = matchCount * 10 + Math.max(0, 12 - Math.log2(recencyHours));

            collected.push({
              ts: timestampMs,
              doc: {
                id: `news-${feed.domain}-${i}-${Buffer.from(link).toString("hex").slice(0, 6)}`,
                url: link,
                canonicalUrl: link,
                title: headline,
                snippet: snippet || headline,
                domain: feed.domain,
                score,
                crawledAt: new Date(timestampMs).toISOString().split("T")[0],
                category: "News",
                language: "en",
                source: feed.name,
                faviconUrl: `https://www.google.com/s2/favicons?domain=${feed.domain}&sz=64`,
                imageUrl: img || undefined,
                thumbnailUrl: img || undefined,
                isExternallySourced: true,
                publisher: feed.name,
                publishedAt: timeAgo
              }
            });
          }
        } catch {}
      }),

      // 2. Google News RSS query-targeted search (ensures deep topical coverage even for niche queries)
      (async () => {
        try {
          const rssUrl = `https://news.google.com/rss/search?q=${encodeURIComponent(trimmed)}&hl=en-US&gl=US&ceid=US:en`;
          const res = await fetch(rssUrl, {
            headers: {
              "User-Agent": "Mozilla/5.0 NEXUS-News/3.0",
              Accept: "application/rss+xml, application/xml, text/xml"
            },
            signal: AbortSignal.timeout(4000)
          });
          if (!res.ok) return;
          const xml = await res.text();
          const itemMatches = xml.match(/<item>[\s\S]*?<\/item>/g) || [];
          for (let i = 0; i < Math.min(itemMatches.length, limit); i++) {
            const itemXml = itemMatches[i];
            const rawTitle = stripCdataAndTags(extractTag(itemXml, "title"));
            const link = stripCdataAndTags(extractTag(itemXml, "link"));
            const pubDateRaw = stripCdataAndTags(extractTag(itemXml, "pubDate"));
            const sourceUrlAttr = itemXml.match(/<source[^>]*url=["']([^"']+)["']/i)?.[1] || "";
            const sourceName = stripCdataAndTags(extractTag(itemXml, "source"));
            const rawDesc = extractTag(itemXml, "description");
            const img = extractImageFromRssItem(itemXml, rawDesc);

            let publisher = sourceName;
            let headline = rawTitle;
            if (rawTitle.includes(" - ")) {
              const parts = rawTitle.split(" - ");
              if (!publisher) publisher = parts.pop() || "News";
              else parts.pop();
              headline = parts.join(" - ");
            }
            if (!headline || !link.startsWith("http")) continue;

            let sourceDomain = "news.google.com";
            try {
              if (sourceUrlAttr) sourceDomain = new URL(sourceUrlAttr).hostname.replace(/^www\./, "");
              else if (publisher) sourceDomain = `${publisher.toLowerCase().replace(/[^a-z0-9]/g, "")}.com`;
            } catch {}

            const { label: timeAgo, timestampMs } = formatTimeAgo(pubDateRaw);
            const cleanSnippet = stripCdataAndTags(rawDesc);

            collected.push({
              ts: timestampMs,
              doc: {
                id: `news-gn-${i}`,
                url: link,
                canonicalUrl: link,
                title: headline,
                snippet: cleanSnippet && cleanSnippet !== rawTitle ? cleanSnippet.slice(0, 200) : `${publisher} • ${timeAgo}`,
                domain: sourceDomain,
                score: 9.0 - i * 0.2,
                crawledAt: new Date(timestampMs).toISOString().split("T")[0],
                category: "News",
                language: "en",
                source: publisher || sourceDomain,
                faviconUrl: `https://www.google.com/s2/favicons?domain=${sourceDomain}&sz=64`,
                imageUrl: img || undefined,
                thumbnailUrl: img || undefined,
                isExternallySourced: true,
                publisher: publisher || sourceDomain,
                publishedAt: timeAgo
              }
            });
          }
        } catch {}
      })()
    ]);

    // Deduplicate normalized headlines & sort by relevance + recency
    const seen = new Set<string>();
    const deduped = collected
      .sort((a, b) => b.doc.score - a.doc.score || b.ts - a.ts)
      .filter(({ doc }) => {
        const key = doc.title.toLowerCase().replace(/[^a-z0-9]/g, "");
        if (!key || seen.has(key)) return false;
        seen.add(key);
        return true;
      })
      .map((x) => x.doc);

    const startIdx = (Math.max(1, page) - 1) * limit;
    const paged = deduped.slice(startIdx, startIdx + limit);

    // Enrich missing thumbnails for top direct articles with quick og:image lookup
    await Promise.all(
      paged.slice(0, 5).map(async (item) => {
        if (!item.imageUrl && !item.url.includes("news.google.com/rss/articles")) {
          const og = await this.fetchOgImageQuick(item.url);
          if (og) {
            item.imageUrl = og;
            item.thumbnailUrl = og;
          }
        }
      })
    );

    return paged;
  }
}
