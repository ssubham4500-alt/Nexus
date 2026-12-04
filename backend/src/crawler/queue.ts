import fs from "fs";
import path from "path";
import { URL } from "url";

export interface QueueItem {
  id: string;
  url: string;
  canonicalUrl?: string;
  domain: string;
  depth: number;
  priority: number;
  source: string;
  enqueuedAt: number;
  retryCount: number;
}

export interface VisitedRecord {
  url: string;
  status: "INDEXED" | "FAILED" | "DISCOVERED";
  contentHash?: string;
  crawledAt: number;
  httpStatus?: number;
  error?: string;
}

export interface FailedItem {
  url: string;
  error: string;
  timestamp: number;
}

export class PersistentCrawlQueue {
  private queueFile: string;
  private visitedFile: string;
  private failedFile: string;

  private queue: QueueItem[] = [];
  private visited: Map<string, VisitedRecord> = new Map();
  private failedList: FailedItem[] = [];
  private discoveredCount = 0;

  constructor(dataDir?: string) {
    const dir = dataDir || path.resolve(__dirname, "../../data");
    if (!fs.existsSync(dir)) {
      fs.mkdirSync(dir, { recursive: true });
    }
    this.queueFile = path.join(dir, "crawler_queue.json");
    this.visitedFile = path.join(dir, "visited_urls.json");
    this.failedFile = path.join(dir, "failed_urls.json");

    this.loadState();
  }

  private loadState() {
    try {
      if (fs.existsSync(this.queueFile)) {
        const raw = fs.readFileSync(this.queueFile, "utf-8");
        this.queue = JSON.parse(raw);
      }
    } catch (e) {
      this.queue = [];
    }

    try {
      if (fs.existsSync(this.visitedFile)) {
        const raw = fs.readFileSync(this.visitedFile, "utf-8");
        const arr: VisitedRecord[] = JSON.parse(raw);
        for (const item of arr) {
          this.visited.set(this.normalizeUrl(item.url), item);
        }
      }
    } catch (e) {
      this.visited.clear();
    }

    try {
      if (fs.existsSync(this.failedFile)) {
        const raw = fs.readFileSync(this.failedFile, "utf-8");
        this.failedList = JSON.parse(raw);
      }
    } catch (e) {
      this.failedList = [];
    }

    this.discoveredCount = this.queue.length + this.visited.size;
  }

  public saveState() {
    try {
      fs.writeFileSync(this.queueFile, JSON.stringify(this.queue, null, 2), "utf-8");
      const visitedArr = Array.from(this.visited.values());
      fs.writeFileSync(this.visitedFile, JSON.stringify(visitedArr.slice(-2000), null, 2), "utf-8");
      fs.writeFileSync(this.failedFile, JSON.stringify(this.failedList.slice(-500), null, 2), "utf-8");
    } catch (e) {
      console.warn("Failed to save crawler queue state:", e);
    }
  }

  public normalizeUrl(rawUrl: string): string {
    try {
      const parsed = new URL(rawUrl.trim());
      // Enforce http/https only
      if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
        return "";
      }
      parsed.hash = ""; // Remove fragment

      // Remove tracking query parameters
      const paramsToRemove = ["utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "fbclid", "gclid"];
      for (const p of paramsToRemove) {
        parsed.searchParams.delete(p);
      }

      // Remove trailing slash if path is not root
      if (parsed.pathname.length > 1 && parsed.pathname.endsWith("/")) {
        parsed.pathname = parsed.pathname.slice(0, -1);
      }

      return parsed.toString();
    } catch {
      return "";
    }
  }

  public isSafeUrl(rawUrl: string): boolean {
    try {
      const parsed = new URL(rawUrl);
      const host = parsed.hostname.toLowerCase();
      if (!host) return false;

      // SSRF protection
      if (host === "localhost" || host === "127.0.0.1" || host === "0.0.0.0" || host === "::1") return false;
      if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("169.254.")) return false;
      if (/^172\.(1[6-9]|2[0-9]|3[0-1])\..*/.test(host)) return false;
      if (host.includes("metadata.google.internal") || host.includes("169.254.169.254")) return false;

      // Avoid media binary files in discovery
      const ext = path.extname(parsed.pathname).toLowerCase();
      if ([".pdf", ".zip", ".tar", ".gz", ".png", ".jpg", ".jpeg", ".gif", ".mp4", ".mp3", ".exe", ".iso"].includes(ext)) {
        return false;
      }

      return true;
    } catch {
      return false;
    }
  }

  public enqueue(rawUrl: string, priority = 0, depth = 0, source = "seed"): boolean {
    const normalized = this.normalizeUrl(rawUrl);
    if (!normalized || !this.isSafeUrl(normalized)) {
      return false;
    }

    // Check if already visited or already queued
    if (this.visited.has(normalized)) {
      const record = this.visited.get(normalized)!;
      // Allow recrawl if older than 24 hours
      const oneDayAgo = Date.now() - 24 * 60 * 60 * 1000;
      if (record.crawledAt > oneDayAgo) {
        return false;
      }
    }

    if (this.queue.some(item => item.url === normalized)) {
      return false;
    }

    try {
      const domain = new URL(normalized).hostname;
      const item: QueueItem = {
        id: "q-" + Math.random().toString(36).substring(2, 9),
        url: normalized,
        domain,
        depth,
        priority,
        source,
        enqueuedAt: Date.now(),
        retryCount: 0
      };

      // Priority sort (higher priority at the front)
      if (priority > 0) {
        this.queue.unshift(item);
      } else {
        this.queue.push(item);
      }

      this.discoveredCount++;
      return true;
    } catch {
      return false;
    }
  }

  public dequeue(): QueueItem | null {
    if (this.queue.length === 0) return null;
    return this.queue.shift() || null;
  }

  public retry(item: QueueItem, maxRetries = 2) {
    if (item.retryCount < maxRetries) {
      item.retryCount++;
      this.queue.push(item);
    } else {
      this.markFailed(item.url, "Max retries exceeded");
    }
  }

  public markVisited(url: string, status: "INDEXED" | "FAILED", contentHash?: string, httpStatus?: number) {
    const normalized = this.normalizeUrl(url);
    if (!normalized) return;

    this.visited.set(normalized, {
      url: normalized,
      status,
      contentHash,
      crawledAt: Date.now(),
      httpStatus
    });
  }

  public markFailed(url: string, error: string) {
    const normalized = this.normalizeUrl(url);
    this.failedList.unshift({
      url: normalized || url,
      error,
      timestamp: Date.now()
    });
    if (normalized) {
      this.visited.set(normalized, {
        url: normalized,
        status: "FAILED",
        crawledAt: Date.now(),
        error
      });
    }
  }

  public size(): number {
    return this.queue.length;
  }

  public getDiscoveredCount(): number {
    return this.discoveredCount;
  }

  public getIndexedCount(): number {
    let count = 0;
    for (const v of this.visited.values()) {
      if (v.status === "INDEXED") count++;
    }
    return count;
  }

  public getFailedCount(): number {
    return this.failedList.length;
  }

  public getFailedUrls(): FailedItem[] {
    return this.failedList.slice(0, 50);
  }

  public getPendingQueue(limit = 15): QueueItem[] {
    return this.queue.slice(0, limit);
  }
}
