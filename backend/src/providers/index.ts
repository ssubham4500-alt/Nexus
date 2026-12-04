import { KnowledgePanelPerson, ProductItem, ProviderDocument } from "./types";
import { WebSearchProvider } from "./webProvider";
import { ImageSearchProvider } from "./imageProvider";
import { VideoSearchProvider } from "./videoProvider";
import { NewsSearchProvider } from "./newsProvider";
import { ProductSearchProvider } from "./productProvider";
import { SearchIndexer } from "../crawler/indexer";
import { SqliteFts5Index } from "../db/sqliteIndex";
import { fetchReadableWebpageText, generateServerAiOverview } from "../aiOverview";
import { decodeHtmlEntities, isWikipediaHost, matchCuratedBrand } from "../db/brandRegistry";
import { PersonaService } from "../services/personaService";

export interface UnifiedSearchResponse {
  query: string;
  category: string;
  totalResults: number;
  results: ProviderDocument[];
  products: ProductItem[];
  knowledgePanel: KnowledgePanelPerson | null;
  imageDebugCounts?: Record<string, number>;
  sourceLabel: string;
  isExternalFallback: boolean;
  aiSummary: string | null;
  citedSources: ProviderDocument[];
  relatedQueries: string[];
  page: number;
  hasMore: boolean;
}

export class SearchProviderManager {
  private webProvider = new WebSearchProvider();
  private imageProvider: ImageSearchProvider;
  private videoProvider = new VideoSearchProvider();
  private newsProvider = new NewsSearchProvider();
  private productProvider: ProductSearchProvider;

  constructor(
    private searchIndexer: SearchIndexer,
    private sqliteIndex?: SqliteFts5Index,
    private personaService?: PersonaService
  ) {
    this.imageProvider = new ImageSearchProvider(sqliteIndex);
    this.productProvider = new ProductSearchProvider(sqliteIndex);
  }

  getProviderStatus() {
    return {
      web: {
        name: this.webProvider.name,
        active: true,
        authenticated: !!process.env.BRAVE_SEARCH_API_KEY
      },
      fts5: {
        name: "NEXUS SQLite FTS5 BM25",
        active: !!this.sqliteIndex,
        stats: this.sqliteIndex?.getStats() || null
      },
      images: { name: this.imageProvider.name, active: true },
      videos: { name: this.videoProvider.name, active: true },
      news: { name: this.newsProvider.name, active: true },
      shopping: { name: "NEXUS Schema.org Product Extractor", active: true }
    };
  }

  public async enrichBodyTexts(docs: ProviderDocument[]): Promise<Map<string, string>> {
    const urls = docs.slice(0, 4).map((d) => d.url);
    const map = this.sqliteIndex ? this.sqliteIndex.getBodyTextsForUrls(urls) : new Map<string, string>();
    const missing = docs.slice(0, 3).filter((d) => !map.get(d.url) || (map.get(d.url)?.length || 0) < 120);
    if (missing.length > 0) {
      await Promise.all(
        missing.slice(0, 2).map(async (d) => {
          const live = await fetchReadableWebpageText(d.url, 1500);
          if (live.length > 80) map.set(d.url, live);
        })
      );
    }
    return map;
  }

  async searchWeb(query: string, page: number = 1, limit: number = 10) {
    return this.search(query, "All", page, limit);
  }

  async searchImages(query: string, page: number = 1, limit: number = 24) {
    return this.search(query, "Images", page, limit);
  }

  async searchVideos(query: string, page: number = 1, limit: number = 12) {
    return this.search(query, "Videos", page, limit);
  }

  async searchNews(query: string, page: number = 1, limit: number = 12) {
    return this.search(query, "News", page, limit);
  }

  async search(
    query: string,
    category: string = "All",
    page: number = 1,
    limit: number = 10
  ): Promise<UnifiedSearchResponse> {
    const trimmed = query.trim();
    if (!trimmed) {
      return {
        query: "",
        category,
        totalResults: 0,
        results: [],
        products: [],
        knowledgePanel: null,
        sourceLabel: "NEXUS",
        isExternalFallback: false,
        aiSummary: null,
        citedSources: [],
        relatedQueries: [],
        page,
        hasMore: false
      };
    }

    let results: ProviderDocument[] = [];
    let products: ProductItem[] = [];
    let knowledgePanel: KnowledgePanelPerson | null = null;
    let imageDebugCounts: Record<string, number> | undefined;
    let sourceLabel = "NEXUS";
    let hasMore = false;

    if (category === "Images") {
      const imgResp = await this.imageProvider.searchWithBreakdown(trimmed, page, limit);
      results = imgResp.documents;
      imageDebugCounts = imgResp.debugCounts;
      sourceLabel = "Images";
      hasMore = results.length >= Math.min(limit, 8);
    } else if (category === "Videos") {
      const crawledVids = this.sqliteIndex ? this.sqliteIndex.searchCrawledVideos(trimmed, 6) : [];
      const liveVids = await this.videoProvider.search(trimmed, page, limit);
      const seen = new Set<string>();
      results = [...liveVids, ...crawledVids]
        .filter((r) => {
          if (isWikipediaHost(r.url) || isWikipediaHost(r.domain)) return false;
          if (seen.has(r.url)) return false;
          seen.add(r.url);
          return true;
        })
        .sort((a, b) => {
          const aYt = a.domain.includes("youtube") ? 1 : 0;
          const bYt = b.domain.includes("youtube") ? 1 : 0;
          if (aYt !== bYt) return bYt - aYt;
          return b.score - a.score;
        })
        .slice(0, limit);
      sourceLabel = "Videos";
      hasMore = results.length >= Math.min(limit, 6);
    } else if (category === "News") {
      results = await this.newsProvider.search(trimmed, page, limit);
      sourceLabel = "News";
      hasMore = results.length >= Math.min(limit, 6);
    } else {
      const ftsDocs = this.sqliteIndex ? this.sqliteIndex.search(trimmed, 1, 30) : [];
      const localResult = this.searchIndexer.search(trimmed, category, 1, 12);
      const localDocs: ProviderDocument[] = localResult.results.map((d: any) => ({
        id: d.id,
        url: d.url,
        canonicalUrl: d.canonicalUrl || d.url,
        title: decodeHtmlEntities(d.title || ""),
        snippet: decodeHtmlEntities(d.snippet || ""),
        domain: d.domain,
        score: d.score,
        crawledAt: d.crawledAt || new Date().toISOString().split("T")[0],
        category: "All",
        language: d.language || "en",
        source: d.domain,
        faviconUrl: `https://www.google.com/s2/favicons?domain=${d.domain}&sz=64`,
        isExternallySourced: false
      }));

      const [liveWebDocs, personaMatch] = await Promise.all([
        this.webProvider.search(trimmed, page, limit + 5),
        page === 1 && this.personaService ? this.personaService.matchKnowledgePanel(trimmed) : Promise.resolve(null)
      ]);
      knowledgePanel = personaMatch;

      const seen = new Set<string>();
      const merged: ProviderDocument[] = [];
      const cleanQ = trimmed.toLowerCase();
      const compactQ = cleanQ.replace(/\s+/g, "").replace(/\.(com|org|net|io|ai|dev|gov|in)$/, "");
      const curatedBrand = matchCuratedBrand(trimmed);

      for (const doc of [...ftsDocs, ...liveWebDocs, ...localDocs]) {
        const normUrl = doc.url.toLowerCase().replace(/^https?:\/\/(www\.)?/, "").replace(/\/$/, "");
        if (seen.has(normUrl)) continue;
        seen.add(normUrl);

        let finalScore = doc.score;
        const hostLower = (doc.domain || "").toLowerCase().replace(/^www\./, "");
        const hostBase = hostLower.split(".")[0];
        const decodedTitle = decodeHtmlEntities(doc.title || "");
        const decodedSnippet = decodeHtmlEntities(doc.snippet || "");
        const titleLower = decodedTitle.toLowerCase();
        const wiki = isWikipediaHost(hostLower) || isWikipediaHost(doc.url);

        let isHomepage = false;
        try {
          const p = new URL(doc.url).pathname;
          isHomepage = p === "/" || p === "/en/" || p === "";
        } catch {}

        let isNavigational = Boolean(doc.isNavigational) && !wiki;
        const matchesBrandDomain =
          curatedBrand !== null && (hostLower === curatedBrand.domain || hostLower.endsWith(`.${curatedBrand.domain}`));

        if (!wiki && (matchesBrandDomain || hostBase === compactQ || hostLower === cleanQ || hostLower === `${compactQ}.com`) && isHomepage) {
          finalScore = Math.max(finalScore + 160, 260);
          isNavigational = true;
        } else if (!wiki && (matchesBrandDomain || hostBase === compactQ || hostLower === cleanQ)) {
          finalScore += 65;
        } else if (!wiki && hostLower.startsWith(`${compactQ}.`)) {
          finalScore += 28;
        }

        if (wiki) {
          finalScore = Math.max(0.5, finalScore * 0.4 - 20);
          isNavigational = false;
        } else {
          if (titleLower === cleanQ) finalScore += 20;
          else if (titleLower.startsWith(cleanQ)) finalScore += 12;
        }

        merged.push({
          ...doc,
          title: decodedTitle,
          snippet: decodedSnippet,
          faviconUrl: doc.faviconUrl || `https://www.google.com/s2/favicons?domain=${hostLower}&sz=64`,
          source: decodeHtmlEntities(doc.source || hostLower),
          isNavigational,
          sitelinks:
            doc.sitelinks && doc.sitelinks.length > 0
              ? doc.sitelinks
              : isNavigational && curatedBrand?.sitelinks?.length
              ? curatedBrand.sitelinks
              : undefined,
          score: Math.round(finalScore * 10) / 10
        });
      }

      merged.sort((a, b) => b.score - a.score);

      const domainCounts = new Map<string, number>();
      const capped: ProviderDocument[] = [];
      for (const item of merged) {
        const rootDomain = item.domain.split(".").slice(-2).join(".");
        const cnt = domainCounts.get(rootDomain) || 0;
        if (cnt >= 2) continue;
        domainCounts.set(rootDomain, cnt + 1);
        capped.push(item);
      }

      const startIndex = (Math.max(1, page) - 1) * limit;
      results = capped.slice(startIndex, startIndex + limit);
      hasMore = capped.length > startIndex + limit;
      sourceLabel = "Search";

      if (page === 1 && knowledgePanel && results.length < 4) {
        const kpDocs: ProviderDocument[] = [];
        const candidates: Array<{ url: string; title: string; snippet: string }> = [];
        if (knowledgePanel.website?.startsWith("http")) {
          candidates.push({
            url: knowledgePanel.website,
            title: `${knowledgePanel.fullName} — Official Website`,
            snippet: knowledgePanel.bio?.slice(0, 180) || knowledgePanel.subtitle
          });
        }
        if (knowledgePanel.sourceUrl?.startsWith("http")) {
          candidates.push({
            url: knowledgePanel.sourceUrl,
            title: `${knowledgePanel.fullName} — ${knowledgePanel.sourceLabel || "Profile"}`,
            snippet: knowledgePanel.bio?.slice(0, 200) || knowledgePanel.subtitle
          });
        }
        for (const n of (knowledgePanel.latestNews || []).slice(0, 3)) {
          if (n.url?.startsWith("http")) {
            candidates.push({
              url: n.url,
              title: n.title,
              snippet: `${n.source}${n.publishedAt ? ` • ${n.publishedAt}` : ""}`
            });
          }
        }
        for (const c of candidates) {
          if (results.some((r) => r.url === c.url)) continue;
          let host = "nexus.search";
          try {
            host = new URL(c.url).hostname.replace(/^www\./, "");
          } catch {}
          kpDocs.push({
            id: `kp-web-${kpDocs.length}-${Date.now()}`,
            url: c.url,
            canonicalUrl: c.url,
            title: c.title,
            snippet: c.snippet,
            domain: host,
            score: 3.5 - kpDocs.length * 0.2,
            crawledAt: new Date().toISOString().split("T")[0],
            category: "All",
            language: "en",
            source: host,
            faviconUrl: `https://www.google.com/s2/favicons?domain=${encodeURIComponent(host)}&sz=64`,
            isExternallySourced: true
          });
        }
        results = [...results, ...kpDocs].slice(0, limit);
      }

      if (page === 1 && category === "All") {
        products = await this.productProvider.searchProducts(trimmed, results, 10);
      }
    }

    if (this.sqliteIndex && page === 1) {
      this.sqliteIndex.recordSearchEvent(
        trimmed,
        category,
        results.slice(0, 5).map((r) => ({ domain: r.domain, url: r.url }))
      );
    }

    const bodyTexts =
      category === "All" && results.length > 0
        ? await this.enrichBodyTexts(results)
        : new Map<string, string>();

    const aiSummary =
      (results.length > 0 || knowledgePanel !== null || products.length > 0) && category !== "Images"
        ? await generateServerAiOverview(trimmed, results, knowledgePanel, { bodyTexts, products })
        : null;

    const relatedQueries = this.sqliteIndex
      ? this.sqliteIndex.getRelatedQueries(trimmed, results.map((r) => r.title))
      : [];

    return {
      query: trimmed,
      category,
      totalResults: results.length,
      results,
      products,
      knowledgePanel,
      imageDebugCounts,
      sourceLabel,
      isExternalFallback: results.some((r) => r.isExternallySourced),
      aiSummary,
      citedSources: results.slice(0, 3),
      relatedQueries,
      page,
      hasMore
    };
  }
}

export * from "./types";
