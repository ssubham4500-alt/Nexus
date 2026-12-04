import crypto from "crypto";
import dns from "dns/promises";
import { DatabaseSync } from "node:sqlite";
import { SqliteFts5Index } from "../db/sqliteIndex";
import { isUnsafeFetchHost } from "../providers/productProvider";

export class ConsoleService {
  private db: DatabaseSync;

  constructor(private sqliteIndex: SqliteFts5Index) {
    this.db = sqliteIndex.getDatabase();
  }

  private normalizeSiteUrl(rawUrl: string): { siteUrl: string; domain: string } {
    let url = rawUrl.trim();
    if (!url.startsWith("http://") && !url.startsWith("https://")) {
      url = `https://${url}`;
    }
    const parsed = new URL(url);
    if (isUnsafeFetchHost(parsed.toString())) {
      throw new Error("Private, local, or internal hosts are blocked for security (SSRF protection).");
    }
    const domain = parsed.hostname.toLowerCase().replace(/^www\./, "");
    const cleanOrigin = `${parsed.protocol}//${parsed.host}`;
    return { siteUrl: cleanOrigin, domain };
  }

  private rowToSite(row: any) {
    if (!row) return null;
    const dom = String(row.domain || "");
    const countRow = dom
      ? (this.db
          .prepare("SELECT COUNT(*) AS cnt FROM documents WHERE lower(domain) = ? OR lower(domain) LIKE ?")
          .get(dom.toLowerCase(), `%.${dom.toLowerCase()}`) as any)
      : { cnt: 0 };
    return {
      id: String(row.id),
      domain: dom,
      siteUrl: String(row.site_url || `https://${dom}`),
      ownerUserId: String(row.owner_user_id || ""),
      ownerEmail: String(row.owner_email || ""),
      verificationToken: String(row.verification_token || ""),
      verificationMethod: String(row.verification_method || "meta"),
      verified: Number(row.verified) === 1,
      verifiedAt: Number(row.verified) === 1 ? Number(row.updated_at || Date.now()) : null,
      sitemapUrl: String(row.sitemap_url || ""),
      indexedPagesCount: Number(countRow?.cnt || 0),
      crawlErrorsCount: 0,
      lastCrawledAt: new Date(Number(row.updated_at || Date.now())).toISOString().split("T")[0]
    };
  }

  public addSite(ownerUserId: string, ownerEmail: string, rawUrl: string) {
    const { siteUrl, domain } = this.normalizeSiteUrl(rawUrl);
    const uid = (ownerUserId || "guest_user").trim();
    const existing = this.db
      .prepare("SELECT * FROM console_sites WHERE domain = ? AND (owner_user_id = ? OR owner_email = ?)")
      .get(domain, uid, ownerEmail.trim()) as any;
    if (existing) return this.rowToSite(existing);

    const id = `site_${crypto.randomBytes(6).toString("hex")}`;
    const token = `nexus-verify-${crypto.randomBytes(12).toString("hex")}`;
    const now = Date.now();
    this.db
      .prepare(`
        INSERT INTO console_sites (
          id, owner_user_id, owner_email, site_url, domain,
          verification_token, verification_method, verified, sitemap_url, last_audit_json, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, 'meta', 0, '', '{}', ?, ?)
      `)
      .run(id, uid, ownerEmail.trim(), siteUrl, domain, token, now, now);

    return this.rowToSite(this.db.prepare("SELECT * FROM console_sites WHERE id = ?").get(id));
  }

  public listSites(ownerUserId?: string, ownerEmail?: string) {
    const rows =
      !ownerUserId && !ownerEmail
        ? (this.db.prepare("SELECT * FROM console_sites ORDER BY verified DESC, updated_at DESC LIMIT 50").all() as any[])
        : (this.db
            .prepare(`
              SELECT * FROM console_sites
              WHERE owner_user_id = ? OR owner_email = ?
              ORDER BY verified DESC, updated_at DESC
            `)
            .all((ownerUserId || "").trim(), (ownerEmail || "").trim()) as any[]);
    return rows.map((r) => this.rowToSite(r));
  }

  public async verifySite(siteId: string, method: "meta" | "file" | "dns" = "meta") {
    const site = this.db.prepare("SELECT * FROM console_sites WHERE id = ?").get(siteId) as any;
    if (!site) throw new Error("Site not found.");
    const token = String(site.verification_token);
    const siteUrl = String(site.site_url);
    const domain = String(site.domain);
    if (isUnsafeFetchHost(siteUrl)) {
      return { verified: false, method, message: "Restricted host.", site: this.rowToSite(site) };
    }

    let ok = false;
    let detail = "";

    if (method === "meta") {
      try {
        const res = await fetch(siteUrl, {
          headers: { "User-Agent": "NEXUS-SiteVerifier/4.0" },
          signal: AbortSignal.timeout(5000)
        });
        const html = await res.text();
        if (html.includes(`nexus-site-verification`) && html.includes(token)) {
          ok = true;
          detail = "Verified via <meta name=\"nexus-site-verification\"> tag.";
        } else {
          detail = `Meta tag with content="${token}" not found on ${siteUrl}.`;
        }
      } catch (e: any) {
        detail = `Failed fetching ${siteUrl}: ${e.message}`;
      }
    } else if (method === "file") {
      try {
        const fileUrl = `${siteUrl.replace(/\/$/, "")}/.well-known/nexus-verification.txt`;
        const res = await fetch(fileUrl, {
          headers: { "User-Agent": "NEXUS-SiteVerifier/4.0" },
          signal: AbortSignal.timeout(5000)
        });
        const txt = res.ok ? await res.text() : "";
        if (txt.includes(token)) {
          ok = true;
          detail = `Verified via ${fileUrl}.`;
        } else {
          detail = `Token not found at ${fileUrl}.`;
        }
      } catch (e: any) {
        detail = `Failed fetching verification file: ${e.message}`;
      }
    } else if (method === "dns") {
      try {
        const txtRecords = await dns.resolveTxt(domain);
        const flat = txtRecords.map((chunks) => chunks.join("")).join("\n");
        if (flat.includes(token)) {
          ok = true;
          detail = `Verified via DNS TXT record on ${domain}.`;
        } else {
          detail = `DNS TXT record containing '${token}' not found for ${domain}.`;
        }
      } catch (e: any) {
        detail = `DNS TXT lookup error for ${domain}: ${e.message}`;
      }
    }

    if (ok) {
      this.db
        .prepare("UPDATE console_sites SET verified = 1, verification_method = ?, updated_at = ? WHERE id = ?")
        .run(method, Date.now(), siteId);
    }

    const updatedSite = this.rowToSite(this.db.prepare("SELECT * FROM console_sites WHERE id = ?").get(siteId));
    return { verified: ok, method, message: detail, token, site: updatedSite };
  }

  public getSiteAnalytics(domain: string, days: number = 28) {
    const cleanDomain = domain.toLowerCase().replace(/^www\./, "").trim();
    const safeDays = [7, 28, 90].includes(days) ? days : 28;
    const cutoffMs = Date.now() - safeDays * 86_400_000;

    const filterClause = cleanDomain ? "AND (lower(domain) = ? OR lower(domain) LIKE ?)" : "";
    const baseArgs: any[] = cleanDomain ? [cutoffMs, cleanDomain, `%.${cleanDomain}`] : [cutoffMs];

    const summary = this.db
      .prepare(`
        SELECT
          COALESCE(SUM(impressions), 0) AS impressions,
          COALESCE(SUM(clicks), 0) AS clicks,
          COALESCE(AVG(position), 0) AS avg_position
        FROM search_analytics
        WHERE created_at >= ? ${filterClause}
      `)
      .get(...baseArgs) as any;

    const totalImp = Number(summary?.impressions || 0);
    const totalClk = Number(summary?.clicks || 0);
    const ctr = totalImp > 0 ? Math.round((totalClk / totalImp) * 1000) / 10 : 0;
    const avgPos = Math.round(Number(summary?.avg_position || 0) * 10) / 10;

    const timeseriesRaw = this.db
      .prepare(`
        SELECT day_key AS date, SUM(impressions) AS impressions, SUM(clicks) AS clicks, ROUND(AVG(position), 1) AS position
        FROM search_analytics
        WHERE created_at >= ? ${filterClause}
        GROUP BY day_key
        ORDER BY day_key ASC
      `)
      .all(...baseArgs) as any[];
    const timeseries = timeseriesRaw.map((t) => ({
      day: String(t.date || ""),
      date: String(t.date || ""),
      impressions: Number(t.impressions || 0),
      clicks: Number(t.clicks || 0),
      position: Number(t.position || 0)
    }));

    const mapNamed = (rows: any[], keyName: string) =>
      rows.map((r) => {
        const imp = Number(r.impressions || 0);
        const clk = Number(r.clicks || 0);
        return {
          label: String(r[keyName] || ""),
          [keyName]: String(r[keyName] || ""),
          impressions: imp,
          clicks: clk,
          ctr: imp > 0 ? Math.round((clk / imp) * 1000) / 10 : 0,
          position: Number(r.position || 0)
        };
      });

    const topQueries = mapNamed(
      this.db
        .prepare(`
          SELECT query, SUM(impressions) AS impressions, SUM(clicks) AS clicks, ROUND(AVG(position), 1) AS position
          FROM search_analytics
          WHERE created_at >= ? ${filterClause}
          GROUP BY query
          ORDER BY impressions DESC, clicks DESC
          LIMIT 12
        `)
        .all(...baseArgs) as any[],
      "query"
    );

    const topPages = mapNamed(
      this.db
        .prepare(`
          SELECT page_url AS url, SUM(impressions) AS impressions, SUM(clicks) AS clicks, ROUND(AVG(position), 1) AS position
          FROM search_analytics
          WHERE created_at >= ? AND page_url != '' ${filterClause}
          GROUP BY page_url
          ORDER BY impressions DESC, clicks DESC
          LIMIT 10
        `)
        .all(...baseArgs) as any[],
      "url"
    );

    const countries = mapNamed(
      this.db
        .prepare(`
          SELECT country, SUM(impressions) AS impressions, SUM(clicks) AS clicks
          FROM search_analytics
          WHERE created_at >= ? ${filterClause}
          GROUP BY country
          ORDER BY impressions DESC
          LIMIT 8
        `)
        .all(...baseArgs) as any[],
      "country"
    );

    const devices = mapNamed(
      this.db
        .prepare(`
          SELECT device, SUM(impressions) AS impressions, SUM(clicks) AS clicks
          FROM search_analytics
          WHERE created_at >= ? ${filterClause}
          GROUP BY device
          ORDER BY impressions DESC
        `)
        .all(...baseArgs) as any[],
      "device"
    );

    // Index Coverage & Crawl Stats for domain
    const coverageRows = cleanDomain
      ? (this.db
          .prepare(`
            SELECT http_status, is_spam, COUNT(*) AS cnt
            FROM documents
            WHERE lower(domain) = ? OR lower(domain) LIKE ?
            GROUP BY http_status, is_spam
          `)
          .all(cleanDomain, `%.${cleanDomain}`) as any[])
      : (this.db
          .prepare("SELECT http_status, is_spam, COUNT(*) AS cnt FROM documents GROUP BY http_status, is_spam")
          .all() as any[]);

    let indexedPages = 0;
    let excludedSpam = 0;
    let errorPages = 0;
    for (const r of coverageRows) {
      const cnt = Number(r.cnt || 0);
      if (Number(r.is_spam) === 1) excludedSpam += cnt;
      else if (Number(r.http_status) >= 400) errorPages += cnt;
      else indexedPages += cnt;
    }

    const queueStats = cleanDomain
      ? (this.db
          .prepare(`
            SELECT status, COUNT(*) AS cnt
            FROM crawl_queue
            WHERE lower(domain) = ? OR lower(domain) LIKE ?
            GROUP BY status
          `)
          .all(cleanDomain, `%.${cleanDomain}`) as any[])
      : [];

    const pendingQueueCount = queueStats
      .filter((q) => String(q.status).toUpperCase() === "PENDING")
      .reduce((acc, q) => acc + Number(q.cnt || 0), 0);

    return {
      domain: cleanDomain || "all-nexus-index",
      days: safeDays,
      totalImpressions: totalImp,
      totalClicks: totalClk,
      avgCtr: ctr,
      avgPosition: avgPos,
      summary: {
        impressions: totalImp,
        clicks: totalClk,
        ctrPercent: ctr,
        avgPosition: avgPos
      },
      timeseries,
      topQueries,
      topPages,
      countries,
      devices,
      indexedPages,
      pendingQueueCount,
      failedPagesCount: errorPages + excludedSpam,
      lastCrawledAt: "Live sync",
      indexCoverage: {
        indexedPages,
        excludedSpam,
        errorPages,
        queueBreakdown: queueStats
      }
    };
  }

  public submitSitemapOrCrawlRequest(domain: string, targetUrl: string, requestType: "indexing" | "crawl" | "sitemap") {
    const cleanUrl = targetUrl.trim();
    if (!cleanUrl || isUnsafeFetchHost(cleanUrl)) {
      throw new Error("Restricted or invalid URL.");
    }
    const id = `req_${crypto.randomBytes(6).toString("hex")}`;
    const now = Date.now();
    this.sqliteIndex.enqueueUrl(cleanUrl, requestType === "sitemap" ? 40 : 60, `console_${requestType}`);
    this.db
      .prepare("INSERT INTO site_crawl_requests (id, domain, target_url, request_type, status, created_at) VALUES (?, ?, ?, ?, 'QUEUED', ?)")
      .run(id, domain.replace(/^www\./, ""), cleanUrl, requestType, now);
    if (requestType === "sitemap") {
      this.db
        .prepare("UPDATE console_sites SET sitemap_url = ?, updated_at = ? WHERE domain = ?")
        .run(cleanUrl, now, domain.replace(/^www\./, ""));
    }
    return { id, status: "QUEUED", targetUrl: cleanUrl, requestType, message: `Queued ${requestType} request for ${cleanUrl}` };
  }

  public async auditPage(rawUrl: string) {
    const targetUrl = rawUrl.trim().startsWith("http") ? rawUrl.trim() : `https://${rawUrl.trim()}`;
    if (isUnsafeFetchHost(targetUrl)) {
      throw new Error("SSRF blocked: private or internal hosts cannot be audited.");
    }
    const started = Date.now();
    const res = await fetch(targetUrl, {
      headers: { "User-Agent": "NEXUS-PageAudit/4.0" },
      signal: AbortSignal.timeout(6500)
    });
    const ttfbMs = Date.now() - started;
    const html = (await res.text()).slice(0, 450_000);

    const hasViewportMeta = /<meta[^>]*name=["']viewport["']/i.test(html);
    const titleMatch = /<title[^>]*>([\s\S]{1,180}?)<\/title>/i.exec(html);
    const title = titleMatch ? titleMatch[1].replace(/\s+/g, " ").trim() : "";
    const hasTitle = title.length >= 3;
    const descMatch =
      /<meta[^>]*name=["']description["'][^>]*content=["']([^"']{1,320})["']/i.exec(html) ||
      /<meta[^>]*content=["']([^"']{1,320})["'][^>]*name=["']description["']/i.exec(html);
    const description = descMatch ? descMatch[1].trim() : "";
    const hasMetaDescription = description.length >= 10;
    const hasCanonical = /<link[^>]*rel=["']canonical["']/i.test(html);
    const hasHttps = targetUrl.startsWith("https://");

    const schemaTypes: string[] = [];
    const ldMatches = html.match(/<script[^>]*type=["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/gi) || [];
    for (const block of ldMatches) {
      const inner = block.replace(/<script[^>]*>|<\/script>/gi, "").trim();
      try {
        const parsed = JSON.parse(inner);
        const arr = Array.isArray(parsed) ? parsed : [parsed];
        for (const item of arr) {
          if (item?.["@type"]) schemaTypes.push(String(item["@type"]));
        }
      } catch {}
    }

    const mobileFriendly = hasViewportMeta;
    const speedScore = ttfbMs < 500 ? "Fast" : ttfbMs < 1400 ? "Moderate" : "Slow";
    const uniqueSchemas = Array.from(new Set(schemaTypes));
    const issues: string[] = [];
    if (!hasHttps) issues.push("Site does not use HTTPS encryption.");
    if (!hasTitle) issues.push("Missing or too-short <title> tag.");
    if (!hasMetaDescription) issues.push("Missing or short meta description (< 10 chars).");
    if (!hasViewportMeta) issues.push("Missing responsive viewport meta tag for mobile.");
    if (!hasCanonical) issues.push("Missing <link rel=\"canonical\"> tag.");
    if (uniqueSchemas.length === 0) issues.push("No Schema.org JSON-LD structured data detected.");
    if (ttfbMs >= 1400) issues.push(`High server response latency (${ttfbMs} ms).`);

    return {
      url: targetUrl,
      httpStatus: res.status,
      ttfbMs,
      title,
      description,
      htmlSizeKb: Math.round(Buffer.byteLength(html, "utf8") / 1024),
      speedRating: speedScore,
      mobileFriendly,
      hasViewport: hasViewportMeta,
      structuredDataTypes: uniqueSchemas,
      issues,
      checks: {
        https: hasHttps,
        viewportMeta: hasViewportMeta,
        titleTag: hasTitle,
        metaDescription: hasMetaDescription,
        canonicalLink: hasCanonical,
        structuredDataCount: ldMatches.length
      },
      schemaTypes: uniqueSchemas
    };
  }

  public getPublicTrends() {
    const summary = this.sqliteIndex.getIndexSummary();
    const dbStats = this.sqliteIndex.getStats();
    const since24h = Date.now() - 86_400_000;

    const searchesTodayRow = this.db
      .prepare("SELECT COALESCE(SUM(impressions), 0) AS cnt FROM search_analytics WHERE created_at >= ?")
      .get(since24h) as any;

    const totalSearchesRow = this.db
      .prepare("SELECT COALESCE(SUM(impressions), 0) AS cnt FROM search_analytics")
      .get() as any;

    const risingQueriesRaw = this.db
      .prepare(`
        SELECT query, SUM(impressions) AS searches, SUM(clicks) AS clicks
        FROM search_analytics
        WHERE query != ''
        GROUP BY lower(query)
        ORDER BY searches DESC
        LIMIT 12
      `)
      .all() as any[];

    const topCountriesRaw = this.db
      .prepare(`
        SELECT country, SUM(impressions) AS searches
        FROM search_analytics
        GROUP BY country
        ORDER BY searches DESC
        LIMIT 8
      `)
      .all() as any[];

    const catRows = this.db
      .prepare("SELECT category, COUNT(*) AS cnt FROM documents GROUP BY category ORDER BY cnt DESC LIMIT 8")
      .all() as any[];

    const trendingQueries = risingQueriesRaw.map((r) => ({
      query: String(r.query || ""),
      count: Number(r.searches || 0)
    }));
    const worldwideCountries = topCountriesRaw.map((r) => ({
      country: String(r.country || "Global"),
      count: Number(r.searches || 0)
    }));
    const topCategories = catRows.map((r) => ({
      category: String(r.category || "All"),
      count: Number(r.cnt || 0)
    }));

    return {
      indexedDocsTotal: summary.documentsCount,
      productsCount: summary.productsCount,
      personasCount: summary.personasCount,
      verifiedSitesCount: summary.verifiedSitesCount,
      trendingQueries,
      topCategories,
      worldwideCountries,
      pagesIndexed: summary.documentsCount,
      personasIndexed: summary.personasCount,
      productsIndexed: summary.productsCount,
      searchesToday: Number(searchesTodayRow?.cnt || 0),
      totalSearchesLogged: Number(totalSearchesRow?.cnt || 0),
      freshLast24h: dbStats.freshLast24hCount,
      risingQueries: risingQueriesRaw,
      topCountries: topCountriesRaw
    };
  }

  public getDeveloperDocs() {
    return {
      title: "NEXUS Developer & Webmaster Documentation",
      apiReference: [
        {
          method: "GET",
          path: "/api/search?q={query}&page=1&limit=10",
          auth: "Header: X-API-Key: <key> (mint via POST /api/keys)",
          description: "Returns BM25 FTS5 + live web search results, Dino AI Overview, Shopping Products, and Personality Knowledge Panels."
        },
        {
          method: "GET",
          path: "/api/search/images?q={query}&page=1&limit=24",
          auth: "X-API-Key",
          description: "Keyless normalized multi-source image search with Wikimedia/Openverse/crawled FTS5 deduplication."
        },
        {
          method: "POST",
          path: "/api/ai/chat/stream",
          auth: "X-API-Key",
          description: "Streaming SSE endpoint for Dino AI Mode with automatic English/Hindi/Hinglish detection and citations."
        }
      ],
      seoGuides: [
        {
          heading: "Site Ownership Verification",
          body: "Verify domain ownership in NEXUS Console using a <meta name=\"nexus-site-verification\"> tag, /.well-known/nexus-verification.txt, or a DNS TXT record."
        },
        {
          heading: "Rich Product Cards",
          body: "Include Schema.org Product & Offer JSON-LD (price, priceCurrency, image, aggregateRating) and og:price:amount meta tags for Shopping carousel inclusion."
        },
        {
          heading: "Sitemaps & Crawl Budget",
          body: "Submit XML sitemaps in Console Coverage & Tools and keep canonical URLs and robots.txt clean."
        }
      ]
    };
  }
}
