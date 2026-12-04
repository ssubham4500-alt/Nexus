import { ProviderDocument, SearchProvider } from "./types";
import { decodeHtmlEntities, isWikipediaHost } from "../db/brandRegistry";

export class VideoSearchProvider implements SearchProvider {
  name = "NEXUS Video Search Provider";
  category: "Videos" = "Videos";

  isConfigured(): boolean {
    return true;
  }

  private formatDurationSeconds(sec: number): string {
    if (!Number.isFinite(sec) || sec <= 0) return "";
    const h = Math.floor(sec / 3600);
    const m = Math.floor((sec % 3600) / 60);
    const s = Math.floor(sec % 60);
    if (h > 0) return `${h}:${m.toString().padStart(2, "0")}:${s.toString().padStart(2, "0")}`;
    return `${m}:${s.toString().padStart(2, "0")}`;
  }

  private async fetchYouTubeRssFallback(query: string): Promise<ProviderDocument[]> {
    // Public keyless YouTube channel RSS feeds across major tech, news, sports, science channels
    const feedChannelIds = [
      "UCXuqSBlHAE6Xw-yeJA0Tunw", // Linus Tech Tips
      "UCBJycsmduvYEL83R_U4JriQ", // MKBHD
      "UC_x5XG1OV2P6uZZ5FSM9Ttw", // Google for Developers
      "UC16niRr50-MSBwiO3YDb3RA", // BBC News
      "UCupvZG-5ko_eiXAupbDfxWw"  // CNN / global
    ];
    const qTokens = query.toLowerCase().split(/\s+/).filter((t) => t.length > 1);
    if (qTokens.length === 0) return [];
    const results: ProviderDocument[] = [];
    await Promise.all(
      feedChannelIds.map(async (cid) => {
        try {
          const res = await fetch(`https://www.youtube.com/feeds/videos.xml?channel_id=${cid}`, {
            headers: { "User-Agent": "NEXUS-Video/4.0" },
            signal: AbortSignal.timeout(2500)
          });
          if (!res.ok) return;
          const xml = await res.text();
          const author = decodeHtmlEntities(xml.match(/<name>([^<]+)<\/name>/)?.[1] || "YouTube");
          const entries = xml.match(/<entry>[\s\S]*?<\/entry>/g) || [];
          for (const e of entries) {
            const vidId = e.match(/<yt:videoId>([^<]+)<\/yt:videoId>/)?.[1];
            const title = decodeHtmlEntities(e.match(/<title>([^<]+)<\/title>/)?.[1] || "");
            const published = e.match(/<published>([^<]+)<\/published>/)?.[1]?.slice(0, 10) || "";
            if (!vidId || !title) continue;
            const hay = `${title} ${author}`.toLowerCase();
            if (qTokens.some((t) => hay.includes(t))) {
              const url = `https://www.youtube.com/watch?v=${vidId}`;
              results.push({
                id: `vid-ytrss-${vidId}`,
                url,
                canonicalUrl: url,
                title,
                snippet: `${author} • YouTube`,
                domain: "youtube.com",
                score: 14.0,
                crawledAt: new Date().toISOString().split("T")[0],
                category: "Videos",
                language: "en",
                source: "YouTube",
                faviconUrl: "https://www.google.com/s2/favicons?domain=youtube.com&sz=64",
                isExternallySourced: true,
                imageUrl: `https://i.ytimg.com/vi/${vidId}/hqdefault.jpg`,
                thumbnailUrl: `https://i.ytimg.com/vi/${vidId}/hqdefault.jpg`,
                channel: author,
                publishedAt: published
              });
            }
          }
        } catch {}
      })
    );
    return results;
  }

  private async enrichMissingWithOembed(docs: ProviderDocument[]): Promise<void> {
    const needOembed = docs
      .filter((d) => d.domain.includes("youtube") && (!d.title || d.title === "YouTube Video" || !d.channel))
      .slice(0, 5);
    await Promise.all(
      needOembed.map(async (doc) => {
        try {
          const res = await fetch(
            `https://www.youtube.com/oembed?url=${encodeURIComponent(doc.url)}&format=json`,
            { signal: AbortSignal.timeout(2200) }
          );
          if (res.ok) {
            const data: any = await res.json();
            if (data.title) doc.title = decodeHtmlEntities(String(data.title));
            if (data.author_name) doc.channel = decodeHtmlEntities(String(data.author_name));
            if (data.thumbnail_url) {
              doc.thumbnailUrl = String(data.thumbnail_url);
              doc.imageUrl = String(data.thumbnail_url);
            }
          }
        } catch {}
      })
    );
  }

  async search(query: string, page: number = 1, limit: number = 15): Promise<ProviderDocument[]> {
    const trimmed = query.trim();
    if (!trimmed) return [];

    const ytDocs: ProviderDocument[] = [];
    const otherDocs: ProviderDocument[] = [];

    await Promise.all([
      // 1. Primary YouTube HTML ytInitialData extractor (youtube.com/watch?v=VIDEO_ID FIRST)
      (async () => {
        try {
          const ytUrl = `https://www.youtube.com/results?search_query=${encodeURIComponent(trimmed)}`;
          const res = await fetch(ytUrl, {
            headers: {
              "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
              "Accept-Language": "en-US,en;q=0.9"
            },
            signal: AbortSignal.timeout(4500)
          });

          if (res.ok) {
            const html = await res.text();
            const jsonMatch = html.match(/ytInitialData\s*=\s*({.+?});<\/script>/);
            if (jsonMatch) {
              const data = JSON.parse(jsonMatch[1]);
              const sections =
                data.contents?.twoColumnSearchResultsRenderer?.primaryContents?.sectionListRenderer?.contents || [];

              let idx = 0;
              for (const sec of sections) {
                const items = sec.itemSectionRenderer?.contents || [];
                for (const item of items) {
                  const v = item.videoRenderer;
                  if (!v || !v.videoId) continue;
                  const videoId = String(v.videoId);
                  const title = decodeHtmlEntities(v.title?.runs?.map((r: any) => r.text).join("") || "YouTube Video");
                  const videoUrl = `https://www.youtube.com/watch?v=${videoId}`;
                  const thumb = `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`;
                  const channel = decodeHtmlEntities(
                    v.ownerText?.runs?.[0]?.text || v.shortBylineText?.runs?.[0]?.text || "YouTube Creator"
                  );
                  const duration = String(v.lengthText?.simpleText || "");
                  const views = String(v.shortViewCountText?.simpleText || v.viewCountText?.simpleText || "");
                  const published = String(v.publishedTimeText?.simpleText || "");

                  ytDocs.push({
                    id: `vid-yt-${videoId}`,
                    url: videoUrl,
                    canonicalUrl: videoUrl,
                    title,
                    snippet: [channel, views, published].filter(Boolean).join(" • "),
                    domain: "youtube.com",
                    score: Math.max(12.0, 24.0 - idx * 0.4),
                    crawledAt: new Date().toISOString().split("T")[0],
                    category: "Videos",
                    language: "en",
                    source: "YouTube",
                    faviconUrl: "https://www.google.com/s2/favicons?domain=youtube.com&sz=64",
                    isExternallySourced: true,
                    imageUrl: thumb,
                    thumbnailUrl: thumb,
                    duration,
                    channel,
                    views,
                    publishedAt: published
                  });
                  idx++;
                  if (ytDocs.length >= limit) break;
                }
                if (ytDocs.length >= limit) break;
              }
            }
          }
        } catch (err: any) {
          console.warn("YouTube scrape fallback triggered:", err.message);
        }

        // Secondary Invidious YouTube index if direct YouTube was blocked
        if (ytDocs.length === 0) {
          const mirrors = ["https://inv.tux.pizza", "https://invidious.fdn.fr"];
          for (const mirror of mirrors) {
            try {
              const res = await fetch(
                `${mirror}/api/v1/search?q=${encodeURIComponent(trimmed)}&type=video&page=${page}`,
                {
                  headers: { "User-Agent": "NEXUS-Search/3.0" },
                  signal: AbortSignal.timeout(3000)
                }
              );
              if (res.ok) {
                const vids: any = await res.json();
                if (Array.isArray(vids) && vids.length > 0) {
                  for (let i = 0; i < Math.min(vids.length, limit); i++) {
                    const v = vids[i];
                    if (!v.videoId) continue;
                    const videoUrl = `https://www.youtube.com/watch?v=${v.videoId}`;
                    const thumb = `https://i.ytimg.com/vi/${v.videoId}/hqdefault.jpg`;
                    ytDocs.push({
                      id: `vid-yt-inv-${v.videoId}`,
                      url: videoUrl,
                      canonicalUrl: videoUrl,
                      title: decodeHtmlEntities(v.title || "YouTube Video"),
                      snippet: decodeHtmlEntities(v.description || `${v.author || "YouTube"}`),
                      domain: "youtube.com",
                      score: Math.max(11.0, 22.0 - i * 0.4),
                      crawledAt: new Date().toISOString().split("T")[0],
                      category: "Videos",
                      language: "en",
                      source: "YouTube",
                      faviconUrl: "https://www.google.com/s2/favicons?domain=youtube.com&sz=64",
                      isExternallySourced: true,
                      imageUrl: thumb,
                      thumbnailUrl: thumb,
                      duration: this.formatDurationSeconds(Number(v.lengthSeconds || 0)),
                      channel: decodeHtmlEntities(v.author || "YouTube"),
                      views: v.viewCount ? `${v.viewCount} views` : undefined,
                      publishedAt: v.publishedText
                    });
                  }
                  break;
                }
              }
            } catch {}
          }
        }
      })(),

      // 2. Dailymotion Public Video API (authentic non-Wikipedia video source)
      (async () => {
        try {
          const dmUrl = `https://api.dailymotion.com/videos?search=${encodeURIComponent(trimmed)}&page=${page}&limit=8&fields=id,title,url,thumbnail_480_url,duration,owner.screenname,views_total,created_time`;
          const res = await fetch(dmUrl, {
            headers: { Accept: "application/json" },
            signal: AbortSignal.timeout(3500)
          });
          if (res.ok) {
            const data: any = await res.json();
            const list = data.list || [];
            for (let i = 0; i < list.length; i++) {
              const v = list[i];
              if (!v.url || !v.thumbnail_480_url) continue;
              const channel = decodeHtmlEntities(v["owner.screenname"] || "Dailymotion");
              const duration = this.formatDurationSeconds(Number(v.duration || 0));
              otherDocs.push({
                id: `vid-dm-${v.id}`,
                url: v.url,
                canonicalUrl: v.url,
                title: decodeHtmlEntities(v.title || "Video"),
                snippet: `${channel} • Dailymotion`,
                domain: "dailymotion.com",
                score: Math.max(3.0, 8.0 - i * 0.3),
                crawledAt: new Date().toISOString().split("T")[0],
                category: "Videos",
                language: "en",
                source: "Dailymotion",
                faviconUrl: "https://www.google.com/s2/favicons?domain=dailymotion.com&sz=64",
                isExternallySourced: true,
                imageUrl: v.thumbnail_480_url,
                thumbnailUrl: v.thumbnail_480_url,
                duration,
                channel,
                views: v.views_total ? `${v.views_total} views` : undefined,
                publishedAt: v.created_time
                  ? new Date(Number(v.created_time) * 1000).toISOString().split("T")[0]
                  : undefined
              });
            }
          }
        } catch {}
      })(),

      // 3. Vimeo public channels / search API fallback
      (async () => {
        try {
          const vimeoUrl = `https://vimeo.com/api/v2/channel/staffpicks/videos.json`;
          const res = await fetch(vimeoUrl, { signal: AbortSignal.timeout(2500) });
          if (res.ok) {
            const arr: any = await res.json();
            if (Array.isArray(arr)) {
              const lowQ = trimmed.toLowerCase();
              const matching = arr.filter(
                (v: any) =>
                  String(v.title || "").toLowerCase().includes(lowQ) ||
                  String(v.description || "").toLowerCase().includes(lowQ)
              );
              for (let i = 0; i < Math.min(matching.length, 4); i++) {
                const v = matching[i];
                if (!v.url || !v.thumbnail_large) continue;
                otherDocs.push({
                  id: `vid-vm-${v.id}`,
                  url: v.url,
                  canonicalUrl: v.url,
                  title: decodeHtmlEntities(v.title || "Vimeo Video"),
                  snippet: decodeHtmlEntities(v.description || v.user_name || "Vimeo"),
                  domain: "vimeo.com",
                  score: 7.2 - i * 0.3,
                  crawledAt: new Date().toISOString().split("T")[0],
                  category: "Videos",
                  language: "en",
                  source: "Vimeo",
                  faviconUrl: "https://www.google.com/s2/favicons?domain=vimeo.com&sz=64",
                  isExternallySourced: true,
                  imageUrl: v.thumbnail_large,
                  thumbnailUrl: v.thumbnail_large,
                  duration: this.formatDurationSeconds(Number(v.duration || 0)),
                  channel: decodeHtmlEntities(v.user_name || "Vimeo Creator"),
                  views: v.stats_number_of_plays ? `${v.stats_number_of_plays} views` : undefined
                });
              }
            }
          }
        } catch {}
      })()
    ]);

    if (ytDocs.length === 0) {
      const rssMatches = await this.fetchYouTubeRssFallback(trimmed);
      ytDocs.push(...rssMatches);
    }

    await this.enrichMissingWithOembed(ytDocs);

    // Strictly guarantee YouTube first, then other real video platforms, NEVER Wikipedia
    const combined = [...ytDocs, ...otherDocs].filter(
      (d) => !isWikipediaHost(d.url) && !isWikipediaHost(d.domain) && Boolean(d.thumbnailUrl || d.imageUrl)
    );
    return combined.slice(0, limit);
  }
}
