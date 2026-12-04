import fs from "fs";
import path from "path";

export interface IndexedWebDocument {
  id: string;
  url: string;
  canonicalUrl: string;
  title: string;
  metaDescription: string;
  headings: string[];
  extractedText: string;
  domain: string;
  discoveryTimestamp: number;
  lastCrawledTimestamp: number;
  lastModified?: string;
  httpStatus: number;
  contentType: string;
  language: string;
  contentHash: string;
  indexingStatus: "INDEXED" | "UPDATED";
  category?: string;
  thumbnailUrl?: string;
  thumbnailBlob?: string; // <= 20KB compressed representation
  videoUrl?: string;
  videoPlatform?: string;
  videoEmbedHtml?: string;
}

export interface SearchMatch {
  id: string;
  url: string;
  canonicalUrl: string;
  title: string;
  snippet: string;
  domain: string;
  score: number;
  crawledAt: string;
  lastModified?: string;
  category: string;
  language: string;
  source: string;
  isExternallySourced: boolean;
  metadataBadge?: string;
  thumbnailUrl?: string;
  thumbnailBlob?: string;
  videoUrl?: string;
  videoPlatform?: string;
  videoEmbedHtml?: string;
}

export interface SearchResult {
  query: string;
  category: string;
  totalResults: number;
  page: number;
  limit: number;
  executionTimeMs: number;
  sourceLabel: string;
  isExternalFallback: boolean;
  results: SearchMatch[];
  aiSummary: string | null;
  citedSources: SearchMatch[];
}

export class SearchIndexer {
  private indexFile: string;
  private documents: Map<string, IndexedWebDocument> = new Map(); // Keyed by canonicalUrl
  private opensearchUrl: string;

  constructor(dataDir?: string, opensearchUrl = "http://localhost:9200") {
    const dir = dataDir || path.resolve(__dirname, "../../data");
    if (!fs.existsSync(dir)) {
      fs.mkdirSync(dir, { recursive: true });
    }
    this.indexFile = path.join(dir, "search_index.json");
    this.opensearchUrl = opensearchUrl;

    this.loadIndex();
  }

  private loadIndex() {
    try {
      if (fs.existsSync(this.indexFile)) {
        const raw = fs.readFileSync(this.indexFile, "utf-8");
        const list: IndexedWebDocument[] = JSON.parse(raw);
        for (const doc of list) {
          this.documents.set(doc.canonicalUrl || doc.url, doc);
        }
      }
    } catch (e) {
      this.documents.clear();
    }
  }

  public saveIndex() {
    try {
      const list = Array.from(this.documents.values());
      fs.writeFileSync(this.indexFile, JSON.stringify(list, null, 2), "utf-8");
    } catch (e) {
      console.warn("Failed to persist search index:", e);
    }
  }

  public addOrUpdate(doc: IndexedWebDocument): boolean {
    const key = doc.canonicalUrl || doc.url;
    const existing = this.documents.get(key);

    if (existing) {
      // Deduplication check: if hash matches, just update timestamp
      if (existing.contentHash === doc.contentHash && doc.contentHash.length > 0) {
        existing.lastCrawledTimestamp = doc.lastCrawledTimestamp;
        existing.httpStatus = doc.httpStatus;
        return false;
      }
      // Content changed -> update
      this.documents.set(key, { ...doc, indexingStatus: "UPDATED" });
    } else {
      // New document
      this.documents.set(key, doc);
    }

    this.saveIndex();
    this.syncToOpenSearch(doc).catch(() => {});
    return true;
  }

  private async syncToOpenSearch(doc: IndexedWebDocument) {
    try {
      await fetch(`${this.opensearchUrl}/nexus_web_v1/_doc/${encodeURIComponent(doc.id)}`, {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          document_id: doc.id,
          url: doc.url,
          canonical_url: doc.canonicalUrl,
          title: doc.title,
          description: doc.metaDescription,
          body_text: doc.extractedText,
          domain: doc.domain,
          language: doc.language,
          crawled_at: new Date(doc.lastCrawledTimestamp).toISOString(),
          http_status: doc.httpStatus,
          content_hash: doc.contentHash
        }),
        signal: AbortSignal.timeout(1000)
      });
    } catch {
      // Silent fail if OpenSearch is not deployed locally
    }
  }

  public getDocumentCount(): number {
    return this.documents.size;
  }

  public getAll(): IndexedWebDocument[] {
    return Array.from(this.documents.values());
  }

  public search(query: string, category = "All", page = 1, limit = 10): SearchResult {
    const startTime = Date.now();
    const cleanQuery = query.trim().toLowerCase();
    const terms = cleanQuery.split(/\s+/).filter(t => t.length > 0);

    if (terms.length === 0) {
      return {
        query,
        category,
        totalResults: 0,
        page,
        limit,
        executionTimeMs: 0,
        sourceLabel: "NEXUS Inverted Index (BM25)",
        isExternalFallback: false,
        results: [],
        aiSummary: null,
        citedSources: []
      };
    }

    const docs = Array.from(this.documents.values());
    const totalDocs = docs.length;

    // BM25 parameters
    const k1 = 1.2;
    const b = 0.75;
    const avgDocLen = totalDocs > 0
      ? docs.reduce((acc, d) => acc + d.title.length + d.extractedText.length, 0) / totalDocs
      : 500;

    const scored: Array<{ doc: IndexedWebDocument; score: number }> = [];

    for (const doc of docs) {
      const titleLower = doc.title.toLowerCase();
      const descLower = doc.metaDescription.toLowerCase();
      const textLower = doc.extractedText.toLowerCase();
      const domainLower = doc.domain.toLowerCase();
      const headingsLower = doc.headings.join(" ").toLowerCase();

      const docLen = doc.title.length + doc.extractedText.length;
      let docScore = 0;
      let matchedTerms = 0;

      for (const term of terms) {
        const tfTitle = this.countOccurrences(titleLower, term);
        const tfHeadings = this.countOccurrences(headingsLower, term);
        const tfDomain = this.countOccurrences(domainLower, term);
        const tfDesc = this.countOccurrences(descLower, term);
        const tfText = this.countOccurrences(textLower, term);

        const weightedTf = (tfTitle * 4.0) + (tfHeadings * 2.5) + (tfDomain * 2.5) + (tfDesc * 1.5) + (tfText * 0.8);

        if (weightedTf > 0) {
          matchedTerms++;
          // Compute IDF
          const df = docs.filter(d =>
            d.title.toLowerCase().includes(term) || d.extractedText.toLowerCase().includes(term)
          ).length;
          const idf = Math.log(((totalDocs - df + 0.5) / (df + 0.5)) + 1.0);

          // BM25 formula
          const numerator = weightedTf * (k1 + 1);
          const denominator = weightedTf + k1 * (1 - b + b * (docLen / Math.max(10, avgDocLen)));
          docScore += Math.max(0.1, idf) * (numerator / Math.max(0.01, denominator));
        }
      }

      // Exact phrase match bonus
      if (titleLower.includes(cleanQuery)) {
        docScore += 5.0;
      } else if (headingsLower.includes(cleanQuery)) {
        docScore += 3.0;
      } else if (textLower.includes(cleanQuery)) {
        docScore += 2.0;
      }

      // Recency boost (within last 7 days)
      const daysOld = (Date.now() - doc.lastCrawledTimestamp) / (1000 * 60 * 60 * 24);
      if (daysOld < 7) {
        docScore *= 1.1;
      }

      if (matchedTerms > 0 || docScore > 0) {
        scored.push({ doc, score: docScore });
      }
    }

    scored.sort((a, b) => b.score - a.score);

    const totalResults = scored.length;
    const startIndex = (page - 1) * limit;
    const pageItems = scored.slice(startIndex, startIndex + limit);

    const results: SearchMatch[] = pageItems.map(({ doc, score }) => {
      const snippet = this.generateSnippet(doc, terms);
      const crawledDate = new Date(doc.lastCrawledTimestamp).toISOString().split("T")[0];

      return {
        id: doc.id,
        url: doc.url,
        canonicalUrl: doc.canonicalUrl,
        title: doc.title,
        snippet,
        domain: doc.domain,
        score: Math.round(score * 10) / 10,
        crawledAt: crawledDate,
        lastModified: doc.lastModified,
        category: doc.category || "All",
        language: doc.language || "en",
        source: "NEXUS Full-Text Index (BM25)",
        isExternallySourced: false,
        metadataBadge: doc.domain.includes(".gov") ? "Official Portal" : "Indexed Document",
        thumbnailUrl: doc.thumbnailUrl,
        thumbnailBlob: doc.thumbnailBlob,
        videoUrl: doc.videoUrl,
        videoPlatform: doc.videoPlatform,
        videoEmbedHtml: doc.videoEmbedHtml
      };
    });

    const executionTimeMs = Math.max(8, Date.now() - startTime);

    let aiSummary: string | null = null;
    if (results.length > 0) {
      const top3 = results.slice(0, 3);
      const summaryParts = top3.map((d, i) => `[${i + 1}] ${d.title} (${d.domain}): ${d.snippet.slice(0, 160)}`).join("\n\n");
      aiSummary = `NEXUS Synthesized Overview for "${query}":\n\n${summaryParts}\n\nRetrieved from genuine autonomous search index.`;
    }

    return {
      query,
      category,
      totalResults,
      page,
      limit,
      executionTimeMs,
      sourceLabel: "NEXUS Full-Text Index (BM25)",
      isExternalFallback: false,
      results,
      aiSummary,
      citedSources: results.slice(0, 3)
    };
  }

  private countOccurrences(text: string, sub: string): number {
    let count = 0;
    let idx = 0;
    while ((idx = text.indexOf(sub, idx)) !== -1) {
      count++;
      idx += sub.length;
    }
    return count;
  }

  private generateSnippet(doc: IndexedWebDocument, terms: string[]): string {
    if (doc.metaDescription && doc.metaDescription.length > 40) {
      return doc.metaDescription.slice(0, 240);
    }

    const sentences = doc.extractedText.split(/[.!?]\s+/);
    for (const sentence of sentences) {
      const lower = sentence.toLowerCase();
      if (terms.some(t => lower.includes(t))) {
        return sentence.trim().slice(0, 240);
      }
    }

    return doc.extractedText.slice(0, 200);
  }

  public exportBackup(): { documents: IndexedWebDocument[]; exportedAt: number; count: number } {
    const list = Array.from(this.documents.values());
    return {
      documents: list,
      exportedAt: Date.now(),
      count: list.length
    };
  }

  public restoreBackup(data: { documents: IndexedWebDocument[] }): number {
    if (!data || !Array.isArray(data.documents)) {
      throw new Error("Invalid backup data format.");
    }
    let restored = 0;
    for (const doc of data.documents) {
      if (doc && doc.canonicalUrl) {
        this.documents.set(doc.canonicalUrl, doc);
        restored++;
      }
    }
    this.saveIndex();
    return restored;
  }

  public getSuggestions(prefix: string, limit = 6): string[] {
    const clean = prefix.trim().toLowerCase();
    if (!clean) return [];
    const results: string[] = [];
    const seen = new Set<string>();
    for (const doc of this.documents.values()) {
      const candidates = [doc.title, doc.domain];
      for (const candidate of candidates) {
        const val = (candidate || "").trim();
        if (!val) continue;
        const lower = val.toLowerCase();
        if (lower.startsWith(clean) || lower.includes(clean)) {
          if (!seen.has(lower)) {
            seen.add(lower);
            results.push(val);
            if (results.length >= limit) return results;
          }
        }
      }
    }
    return results;
  }
}
