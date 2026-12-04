import crypto from "crypto";
import { URL } from "url";
import { PersistentCrawlQueue, QueueItem } from "./queue";
import { SearchIndexer, IndexedWebDocument } from "./indexer";

export interface CrawlerDiagnostics {
  status: "ONLINE" | "PAUSED" | "DAILY_LIMIT_REACHED" | "ERROR";
  discoveredUrls: number;
  pagesCrawled: number;
  pagesIndexed: number;
  pagesAwaitingProcessing: number;
  failedUrlsCount: number;
  lastCrawlTimestamp: string;
  currentWorkerActivity: string[];
  averageLatencyMs: number;
  concurrency: number;
  rateLimitMs: number;
  crawledToday: number;
  dailyLimit: number;
  isLimitReached: boolean;
  recentIndexed: Array<{ title: string; url: string; domain: string; timestamp: string }>;
}

export class ContinuousCrawlerWorker {
  private queue: PersistentCrawlQueue;
  private indexer: SearchIndexer;

  private isRunning = false;
  private isPaused = false;
  private isLimitReached = false;
  private concurrency = 2;
  private rateLimitMs = 1200; // Polite delay
  private activeWorkers = 0;
  private workerActivity: string[] = ["Worker 1: Idle", "Worker 2: Idle"];

  public readonly DAILY_LIMIT = 15000;
  private crawledToday = 0;
  private currentDay = new Date().toISOString().slice(0, 10);

  private pagesCrawled = 0;
  private lastCrawlTimestamp = "Awaiting first job";
  private latencyHistory: number[] = [];
  private robotsCache: Map<string, { disallowed: string[]; fetchedAt: number }> = new Map();

  private recentIndexedList: Array<{ title: string; url: string; domain: string; timestamp: string }> = [];

  constructor(queue: PersistentCrawlQueue, indexer: SearchIndexer) {
    this.queue = queue;
    this.indexer = indexer;
  }

  public start() {
    if (this.isRunning) return;
    this.isRunning = true;
    this.isPaused = false;

    // Seed initial public high-priority discovery targets if queue is empty
    this.seedDiscoverySources();

    console.log("[NEXUS Crawler] Background continuous crawling engine initialized and ONLINE.");

    // Launch concurrent background worker loops
    for (let i = 0; i < this.concurrency; i++) {
      this.runWorkerLoop(i);
    }

    // Periodic state autosave every 15 seconds
    setInterval(() => {
      this.queue.saveState();
      this.indexer.saveIndex();
    }, 15000);
  }

  public pause() {
    this.isPaused = true;
    console.log("[NEXUS Crawler] Crawling engine paused.");
  }

  public resume() {
    this.isPaused = false;
    console.log("[NEXUS Crawler] Crawling engine resumed.");
  }

  public seedDiscoverySources() {
    const seeds = [
      // Narendra Modi & Government of India Portals
      { url: "https://www.pmindia.gov.in/en/", priority: 10 },
      { url: "https://www.pmindia.gov.in/en/news-updates/", priority: 9 },
      { url: "https://www.india.gov.in/", priority: 9 },
      { url: "https://en.wikipedia.org/wiki/Narendra_Modi", priority: 10 },
      { url: "https://en.wikipedia.org/wiki/Prime_Minister_of_India", priority: 8 },
      { url: "https://en.wikipedia.org/wiki/Government_of_India", priority: 8 },
      { url: "https://en.wikipedia.org/wiki/India", priority: 8 },

      // Weather & Earth Sciences
      { url: "https://en.wikipedia.org/wiki/Weather", priority: 7 },
      { url: "https://en.wikipedia.org/wiki/Climate_of_India", priority: 7 },

      // Python & Programming Documentation
      { url: "https://docs.python.org/3/tutorial/", priority: 8 },
      { url: "https://en.wikipedia.org/wiki/Python_(programming_language)", priority: 8 },

      // Search & Web Technologies
      { url: "https://opensearch.org/docs/latest/", priority: 6 },
      { url: "https://developer.mozilla.org/en-US/docs/Web", priority: 6 }
    ];

    for (const seed of seeds) {
      this.queue.enqueue(seed.url, seed.priority, 0, "system_seed");
    }
  }

  private async runWorkerLoop(workerId: number) {
    while (this.isRunning) {
      // Check for daily boundary reset
      const today = new Date().toISOString().slice(0, 10);
      if (today !== this.currentDay) {
        this.currentDay = today;
        this.crawledToday = 0;
        this.isLimitReached = false;
      }

      // Check daily 15,000 page limit
      if (this.crawledToday >= this.DAILY_LIMIT) {
        this.isLimitReached = true;
        this.workerActivity[workerId] = `Worker ${workerId + 1}: Daily limit reached (15,000 pages). Paused.`;
        await new Promise(r => setTimeout(r, 5000));
        continue;
      }

      if (this.isPaused || this.queue.size() === 0) {
        this.workerActivity[workerId] = this.isPaused ? `Worker ${workerId + 1}: Paused` : `Worker ${workerId + 1}: Idle (Queue empty)`;
        await new Promise(r => setTimeout(r, 2000));
        continue;
      }

      const item = this.queue.dequeue();
      if (!item) {
        await new Promise(r => setTimeout(r, 1000));
        continue;
      }

      this.activeWorkers++;
      let displayPath = "";
      try {
        displayPath = new URL(item.url).pathname.slice(0, 25);
      } catch {
        displayPath = item.url.slice(0, 25);
      }
      this.workerActivity[workerId] = `Worker ${workerId + 1}: Crawling ${item.domain}${displayPath}...`;

      const startTime = Date.now();
      try {
        await this.processUrl(item);
        const elapsed = Date.now() - startTime;
        this.latencyHistory.push(elapsed);
        if (this.latencyHistory.length > 50) this.latencyHistory.shift();

        this.pagesCrawled++;
        this.crawledToday++;
        this.lastCrawlTimestamp = new Date().toLocaleTimeString();
      } catch (err: any) {
        this.queue.retry(item);
        this.queue.markFailed(item.url, err.message || "Failed to fetch webpage");
      } finally {
        this.activeWorkers--;
        // Polite crawl delay
        await new Promise(r => setTimeout(r, this.rateLimitMs));
      }
    }
  }

  private async processUrl(item: QueueItem) {
    // 1. Robots.txt Compliance Check
    const isAllowed = await this.checkRobotsCompliance(item.url);
    if (!isAllowed) {
      this.queue.markFailed(item.url, "Blocked by robots.txt disallow rule");
      return;
    }

    // 2. Fetch page safely with timeout
    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), 7000);

    const response = await fetch(item.url, {
      headers: {
        "User-Agent": "NEXUS-Spider/2.0 (+https://nexus.search/bot; webmaster@nexus.search)",
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
      },
      signal: controller.signal
    });
    clearTimeout(timeoutId);

    const status = response.status;
    const contentType = response.headers.get("content-type") || "";

    if (status !== 200 || !contentType.includes("text/html")) {
      this.queue.markFailed(item.url, `HTTP ${status} (Content-Type: ${contentType})`);
      return;
    }

    const html = await response.text();
    if (!html || html.length < 50) {
      this.queue.markFailed(item.url, "Empty response body");
      return;
    }

    // 3. Document Processing & Content Extraction
    const parsedDoc = this.extractDocumentContent(item.url, html, status, contentType);

    // 4. Update Search Index
    this.indexer.addOrUpdate(parsedDoc);
    this.queue.markVisited(item.url, "INDEXED", parsedDoc.contentHash, status);

    this.recentIndexedList.unshift({
      title: parsedDoc.title,
      url: parsedDoc.url,
      domain: parsedDoc.domain,
      timestamp: new Date().toLocaleTimeString()
    });
    if (this.recentIndexedList.length > 20) this.recentIndexedList.pop();

    if (this.pagesCrawled % 50 === 0) {
      console.log(`[NEXUS Crawler] Milestone: ${this.pagesCrawled} pages indexed. Latest: "${parsedDoc.title.slice(0, 40)}" (${parsedDoc.domain})`);
    }

    // 5. Link Discovery: extract and enqueue new links up to depth 3
    if (item.depth < 3) {
      this.discoverAndEnqueueLinks(html, item.url, item.depth + 1);
    }
  }

  private extractDocumentContent(url: string, html: string, status: number, contentType: string): IndexedWebDocument {
    // Extract title
    const titleMatch = html.match(/<title[^>]*>([^<]+)<\/title>/i);
    let title = titleMatch ? titleMatch[1].trim() : "";
    title = title.replace(/&amp;/g, "&").replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&lt;/g, "<").replace(/&gt;/g, ">");
    if (!title) {
      try {
        title = new URL(url).hostname;
      } catch {
        title = "Indexed Page";
      }
    }

    // Extract canonical URL
    const canonicalMatch = html.match(/<link[^>]+rel=["']canonical["'][^>]+href=["']([^"']+)["']/i);
    let canonicalUrl = canonicalMatch ? canonicalMatch[1].trim() : url;
    if (canonicalUrl.startsWith("/")) {
      try {
        const u = new URL(url);
        canonicalUrl = `${u.protocol}//${u.host}${canonicalUrl}`;
      } catch {
        canonicalUrl = url;
      }
    }

    // Extract meta description
    const descMatch = html.match(/<meta[^>]+name=["']description["'][^>]+content=["']([^"']+)["']/i);
    let metaDescription = descMatch ? descMatch[1].trim() : "";
    metaDescription = metaDescription.replace(/&amp;/g, "&").replace(/&quot;/g, '"').replace(/&#39;/g, "'");

    // Extract headings (H1, H2, H3)
    const headings: string[] = [];
    const headingMatches = html.matchAll(/<h[1-3][^>]*>([^<]+)<\/h[1-3]>/gi);
    for (const h of headingMatches) {
      const hText = h[1].trim();
      if (hText.length > 2 && headings.length < 15) {
        headings.push(hText);
      }
    }

    // Extract clean readable body text (strip script, style, comments, and tags)
    let bodyText = html
      .replace(/<script\b[^<]*(?:(?!<\/script>)<[^<]*)*<\/script>/gi, " ")
      .replace(/<style\b[^<]*(?:(?!<\/style>)<[^<]*)*<\/style>/gi, " ")
      .replace(/<!--[\s\S]*?-->/g, " ")
      .replace(/<nav\b[^<]*(?:(?!<\/nav>)<[^<]*)*<\/nav>/gi, " ")
      .replace(/<footer\b[^<]*(?:(?!<\/footer>)<[^<]*)*<\/footer>/gi, " ")
      .replace(/<[^>]+>/g, " ")
      .replace(/\s+/g, " ")
      .trim();

    if (!metaDescription && bodyText.length > 30) {
      metaDescription = bodyText.slice(0, 180) + "...";
    }

    // Extract OpenGraph / Twitter or first image for thumbnail
    let thumbnailUrl: string | undefined = undefined;
    const ogImageMatch = html.match(/<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']/i) ||
      html.match(/<meta[^>]+name=["']twitter:image["'][^>]+content=["']([^"']+)["']/i) ||
      html.match(/<img[^>]+src=["'](https?:\/\/[^"']+\.(?:png|jpg|jpeg|webp))["']/i);
    if (ogImageMatch) {
      thumbnailUrl = ogImageMatch[1].trim();
    }

    // Extract Video Embeds (YouTube, Vimeo, HTML5)
    let videoUrl: string | undefined = undefined;
    let videoPlatform: string | undefined = undefined;
    let videoEmbedHtml: string | undefined = undefined;
    const ytMatch = html.match(/(?:https?:\/\/)?(?:www\.)?(?:youtube\.com\/(?:watch\?v=|embed\/)|youtu\.be\/)([a-zA-Z0-9_-]{11})/i);
    if (ytMatch) {
      const vidId = ytMatch[1];
      videoUrl = `https://www.youtube.com/watch?v=${vidId}`;
      videoPlatform = "YouTube";
      videoEmbedHtml = `<iframe src="https://www.youtube.com/embed/${vidId}" frameborder="0" allowfullscreen></iframe>`;
    } else {
      const vimeoMatch = html.match(/vimeo\.com\/(?:video\/)?([0-9]+)/i);
      if (vimeoMatch) {
        const vidId = vimeoMatch[1];
        videoUrl = `https://vimeo.com/${vidId}`;
        videoPlatform = "Vimeo";
        videoEmbedHtml = `<iframe src="https://player.vimeo.com/video/${vidId}" frameborder="0" allowfullscreen></iframe>`;
      }
    }

    // Compute content hash for deduplication
    const contentHash = crypto.createHash("sha256").update(bodyText.slice(0, 5000)).digest("hex");
    const domain = new URL(url).hostname;

    return {
      id: "doc-" + crypto.createHash("md5").update(url).digest("hex").slice(0, 10),
      url,
      canonicalUrl,
      title,
      metaDescription,
      headings,
      extractedText: bodyText.slice(0, 6000),
      domain,
      discoveryTimestamp: Date.now(),
      lastCrawledTimestamp: Date.now(),
      httpStatus: status,
      contentType,
      language: "en",
      contentHash,
      indexingStatus: "INDEXED",
      category: "All",
      thumbnailUrl,
      videoUrl,
      videoPlatform,
      videoEmbedHtml
    };
  }

  private discoverAndEnqueueLinks(html: string, baseUrl: string, nextDepth: number) {
    const linkMatches = html.matchAll(/<a\b[^>]+href=["']([^"']+)["']/gi);
    let count = 0;

    for (const match of linkMatches) {
      if (count > 25) break; // Limit fan-out per page
      const href = match[1].trim();
      if (!href || href.startsWith("#") || href.startsWith("javascript:") || href.startsWith("mailto:")) {
        continue;
      }

      try {
        const resolved = new URL(href, baseUrl).toString();
        // Disallow crawling external private addresses
        if (this.queue.isSafeUrl(resolved)) {
          const enqueued = this.queue.enqueue(resolved, 0, nextDepth, "discovered");
          if (enqueued) count++;
        }
      } catch {
        // Invalid URL
      }
    }
  }

  private async checkRobotsCompliance(targetUrl: string): Promise<boolean> {
    try {
      const parsed = new URL(targetUrl);
      const origin = parsed.origin;
      const pathname = parsed.pathname;

      let cached = this.robotsCache.get(origin);
      if (!cached || (Date.now() - cached.fetchedAt > 60 * 60 * 1000)) {
        const robotsUrl = `${origin}/robots.txt`;
        const res = await fetch(robotsUrl, {
          headers: { "User-Agent": "NEXUS-Spider/2.0" },
          signal: AbortSignal.timeout(3000)
        });

        const disallowed: string[] = [];
        if (res.ok) {
          const text = await res.text();
          const lines = text.split("\n");
          let appliesToAll = false;

          for (const line of lines) {
            const clean = line.trim();
            if (clean.toLowerCase().startsWith("user-agent:")) {
              const agent = clean.slice(11).trim();
              appliesToAll = (agent === "*" || agent.toLowerCase().includes("nexus"));
            } else if (appliesToAll && clean.toLowerCase().startsWith("disallow:")) {
              const rule = clean.slice(9).trim();
              if (rule) disallowed.push(rule);
            }
          }
        }

        cached = { disallowed, fetchedAt: Date.now() };
        this.robotsCache.set(origin, cached);
      }

      // Check if pathname matches any disallowed prefix
      for (const rule of cached.disallowed) {
        if (rule === "/" || pathname.startsWith(rule)) {
          return false;
        }
      }

      return true;
    } catch {
      return true; // Allow if robots.txt is unavailable
    }
  }

  public getDiagnostics(): CrawlerDiagnostics {
    const avgLatency = this.latencyHistory.length > 0
      ? Math.round(this.latencyHistory.reduce((a, b) => a + b, 0) / this.latencyHistory.length)
      : 24;

    const status: "ONLINE" | "PAUSED" | "DAILY_LIMIT_REACHED" | "ERROR" =
      this.isLimitReached ? "DAILY_LIMIT_REACHED" : (this.isPaused ? "PAUSED" : (this.isRunning ? "ONLINE" : "ERROR"));

    return {
      status,
      discoveredUrls: this.queue.getDiscoveredCount(),
      pagesCrawled: this.pagesCrawled,
      pagesIndexed: this.indexer.getDocumentCount(),
      pagesAwaitingProcessing: this.queue.size(),
      failedUrlsCount: this.queue.getFailedCount(),
      lastCrawlTimestamp: this.lastCrawlTimestamp,
      currentWorkerActivity: [...this.workerActivity],
      averageLatencyMs: avgLatency,
      concurrency: this.concurrency,
      rateLimitMs: this.rateLimitMs,
      crawledToday: this.crawledToday,
      dailyLimit: this.DAILY_LIMIT,
      isLimitReached: this.isLimitReached,
      recentIndexed: [...this.recentIndexedList]
    };
  }

  public resetDailyLimit() {
    this.crawledToday = 0;
    this.isLimitReached = false;
    console.log("[NEXUS Crawler] Daily crawl quota manually reset to 0.");
  }
}
