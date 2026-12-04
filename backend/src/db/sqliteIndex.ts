import crypto from "crypto";
import fs from "fs";
import path from "path";
import { DatabaseSync } from "node:sqlite";
import { ProductItem, ProviderDocument, Sitelink } from "../providers/types";
import {
  CURATED_BRAND_MAP,
  buildRelatedQueries,
  decodeHtmlEntities,
  getAllCuratedBrands,
  isWikipediaHost,
  matchCuratedBrand
} from "./brandRegistry";

const DEFAULT_DB_PATH = path.resolve(__dirname, "../../../data/nexus_index.db");

export class SqliteFts5Index {
  private dbPath: string;
  private db: DatabaseSync;

  constructor(customPath?: string) {
    this.dbPath = customPath || process.env.NEXUS_DB_PATH || DEFAULT_DB_PATH;
    const dir = path.dirname(this.dbPath);
    if (!fs.existsSync(dir)) {
      fs.mkdirSync(dir, { recursive: true });
    }
    this.db = new DatabaseSync(this.dbPath);
    this.initSchema();
    this.ensureStandaloneSeed();
  }

  public getDatabase(): DatabaseSync {
    return this.db;
  }

  private safeAddColumn(table: string, colDef: string) {
    try {
      this.db.exec(`ALTER TABLE ${table} ADD COLUMN ${colDef};`);
    } catch {
      // Column already exists
    }
  }

  private initSchema() {
    this.db.exec(`
      PRAGMA journal_mode=WAL;
      PRAGMA synchronous=NORMAL;
      PRAGMA busy_timeout=10000;
      PRAGMA temp_store=MEMORY;

      CREATE TABLE IF NOT EXISTS documents (
        id TEXT PRIMARY KEY,
        url TEXT UNIQUE NOT NULL,
        canonical_url TEXT,
        domain TEXT NOT NULL,
        title TEXT NOT NULL,
        description TEXT DEFAULT '',
        headings TEXT DEFAULT '',
        body_text TEXT DEFAULT '',
        favicon_url TEXT DEFAULT '',
        og_image TEXT DEFAULT '',
        site_name TEXT DEFAULT '',
        published_at TEXT DEFAULT '',
        language TEXT DEFAULT 'en',
        content_hash TEXT DEFAULT '',
        category TEXT DEFAULT 'All',
        http_status INTEGER DEFAULT 200,
        tranco_rank INTEGER DEFAULT 999999,
        pagerank REAL DEFAULT 0.1,
        inbound_links INTEGER DEFAULT 0,
        is_spam INTEGER DEFAULT 0,
        sitelinks_json TEXT DEFAULT '[]',
        crawled_at TEXT NOT NULL,
        updated_at INTEGER NOT NULL
      );

      CREATE INDEX IF NOT EXISTS idx_documents_domain ON documents(domain);
      CREATE INDEX IF NOT EXISTS idx_documents_tranco ON documents(tranco_rank);

      CREATE VIRTUAL TABLE IF NOT EXISTS documents_fts USING fts5(
        doc_id UNINDEXED,
        title,
        description,
        headings,
        body_text,
        domain,
        tokenize='porter unicode61'
      );

      CREATE TRIGGER IF NOT EXISTS trg_documents_ai AFTER INSERT ON documents
      BEGIN
        INSERT INTO documents_fts(doc_id, title, description, headings, body_text, domain)
        VALUES (new.id, new.title, new.description, new.headings, new.body_text, new.domain);
      END;

      CREATE TRIGGER IF NOT EXISTS trg_documents_au AFTER UPDATE ON documents
      BEGIN
        DELETE FROM documents_fts WHERE doc_id = old.id;
        INSERT INTO documents_fts(doc_id, title, description, headings, body_text, domain)
        VALUES (new.id, new.title, new.description, new.headings, new.body_text, new.domain);
      END;

      CREATE TRIGGER IF NOT EXISTS trg_documents_ad AFTER DELETE ON documents
      BEGIN
        DELETE FROM documents_fts WHERE doc_id = old.id;
      END;

      CREATE TABLE IF NOT EXISTS crawl_queue (
        url TEXT PRIMARY KEY,
        domain TEXT NOT NULL,
        priority REAL DEFAULT 1.0,
        depth INTEGER DEFAULT 0,
        status TEXT DEFAULT 'PENDING',
        retries INTEGER DEFAULT 0,
        next_retry_at INTEGER DEFAULT 0,
        source TEXT DEFAULT 'seed',
        error_message TEXT DEFAULT '',
        discovered_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS crawler_stats (
        key TEXT PRIMARY KEY,
        value TEXT NOT NULL,
        updated_at INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS api_keys (
        api_key TEXT PRIMARY KEY,
        label TEXT DEFAULT 'NEXUS API Client',
        created_at INTEGER NOT NULL,
        requests_today INTEGER DEFAULT 0,
        last_reset_day TEXT DEFAULT '',
        active INTEGER DEFAULT 1
      );

      CREATE TABLE IF NOT EXISTS click_feedback (
        url TEXT PRIMARY KEY,
        clicks INTEGER DEFAULT 0,
        last_clicked_at INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS media_images (
        image_url TEXT PRIMARY KEY,
        thumbnail_url TEXT DEFAULT '',
        source_page TEXT DEFAULT '',
        domain TEXT NOT NULL,
        alt_text TEXT DEFAULT '',
        width INTEGER DEFAULT 0,
        height INTEGER DEFAULT 0,
        discovered_at INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS media_videos (
        video_url TEXT PRIMARY KEY,
        title TEXT NOT NULL,
        thumbnail_url TEXT DEFAULT '',
        channel TEXT DEFAULT '',
        duration TEXT DEFAULT '',
        views TEXT DEFAULT '',
        platform TEXT DEFAULT 'Web',
        discovered_at INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS ai_chat_sessions (
        id TEXT PRIMARY KEY,
        user_id TEXT NOT NULL,
        title TEXT NOT NULL,
        created_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL,
        pinned INTEGER DEFAULT 0
      );

      CREATE INDEX IF NOT EXISTS idx_ai_chat_sessions_user ON ai_chat_sessions(user_id, updated_at DESC);

      CREATE TABLE IF NOT EXISTS ai_chat_messages (
        id TEXT PRIMARY KEY,
        session_id TEXT NOT NULL,
        role TEXT NOT NULL,
        content TEXT NOT NULL,
        citations_json TEXT DEFAULT '[]',
        follow_ups_json TEXT DEFAULT '[]',
        created_at INTEGER NOT NULL,
        FOREIGN KEY(session_id) REFERENCES ai_chat_sessions(id) ON DELETE CASCADE
      );

      CREATE INDEX IF NOT EXISTS idx_ai_chat_messages_session ON ai_chat_messages(session_id, created_at ASC);

      -- PRODUCTS & SHOPPING INDEX (Schema.org Product / Offer + OG metadata)
      CREATE TABLE IF NOT EXISTS products (
        id TEXT PRIMARY KEY,
        title TEXT NOT NULL,
        price_text TEXT DEFAULT '',
        price_amount REAL DEFAULT 0,
        currency TEXT DEFAULT 'INR',
        image_url TEXT NOT NULL,
        product_url TEXT UNIQUE NOT NULL,
        store_name TEXT DEFAULT '',
        store_domain TEXT NOT NULL,
        store_logo_url TEXT DEFAULT '',
        rating REAL DEFAULT 0,
        review_count INTEGER DEFAULT 0,
        delivery_info TEXT DEFAULT '',
        in_stock INTEGER DEFAULT 1,
        updated_at INTEGER NOT NULL
      );

      CREATE INDEX IF NOT EXISTS idx_products_domain ON products(store_domain);
      CREATE VIRTUAL TABLE IF NOT EXISTS products_fts USING fts5(
        prod_id UNINDEXED,
        title,
        store_name,
        store_domain,
        tokenize='porter unicode61'
      );

      CREATE TRIGGER IF NOT EXISTS trg_products_ai AFTER INSERT ON products
      BEGIN
        INSERT INTO products_fts(prod_id, title, store_name, store_domain)
        VALUES (new.id, new.title, new.store_name, new.store_domain);
      END;

      CREATE TRIGGER IF NOT EXISTS trg_products_au AFTER UPDATE ON products
      BEGIN
        DELETE FROM products_fts WHERE prod_id = old.id;
        INSERT INTO products_fts(prod_id, title, store_name, store_domain)
        VALUES (new.id, new.title, new.store_name, new.store_domain);
      END;

      CREATE TRIGGER IF NOT EXISTS trg_products_ad AFTER DELETE ON products
      BEGIN
        DELETE FROM products_fts WHERE prod_id = old.id;
      END;

      -- NEXUS PERSONA DIRECTORY (personality.shivonex.com)
      CREATE TABLE IF NOT EXISTS persons (
        id TEXT PRIMARY KEY,
        slug TEXT UNIQUE NOT NULL,
        full_name TEXT NOT NULL,
        subtitle TEXT DEFAULT '',
        category TEXT DEFAULT 'Public Figure',
        owner_email TEXT DEFAULT '',
        owner_user_id TEXT DEFAULT '',
        email_verified INTEGER DEFAULT 0,
        verified INTEGER DEFAULT 0,
        claimed INTEGER DEFAULT 0,
        verification_source TEXT DEFAULT '',
        verification_token TEXT DEFAULT '',
        wikidata_qid TEXT DEFAULT '',
        photos_json TEXT DEFAULT '[]',
        dob TEXT DEFAULT '',
        is_deceased INTEGER DEFAULT 0,
        dod TEXT DEFAULT '',
        city TEXT DEFAULT '',
        nationality TEXT DEFAULT '',
        spouse_or_family TEXT DEFAULT '',
        height TEXT DEFAULT '',
        known_for TEXT DEFAULT '',
        bio TEXT DEFAULT '',
        website TEXT DEFAULT '',
        source_label TEXT DEFAULT '',
        source_url TEXT DEFAULT '',
        social_links_json TEXT DEFAULT '{}',
        consent_accepted INTEGER DEFAULT 1,
        created_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL
      );

      CREATE INDEX IF NOT EXISTS idx_persons_verified ON persons(verified DESC, updated_at DESC);
      CREATE VIRTUAL TABLE IF NOT EXISTS persons_fts USING fts5(
        person_id UNINDEXED,
        full_name,
        subtitle,
        known_for,
        category,
        nationality,
        city,
        tokenize='porter unicode61'
      );

      CREATE TRIGGER IF NOT EXISTS trg_persons_ai AFTER INSERT ON persons
      BEGIN
        INSERT INTO persons_fts(person_id, full_name, subtitle, known_for, category, nationality, city)
        VALUES (new.id, new.full_name, new.subtitle, new.known_for, new.category, new.nationality, new.city);
      END;

      CREATE TRIGGER IF NOT EXISTS trg_persons_au AFTER UPDATE ON persons
      BEGIN
        DELETE FROM persons_fts WHERE person_id = old.id;
        INSERT INTO persons_fts(person_id, full_name, subtitle, known_for, category, nationality, city)
        VALUES (new.id, new.full_name, new.subtitle, new.known_for, new.category, new.nationality, new.city);
      END;

      CREATE TRIGGER IF NOT EXISTS trg_persons_ad AFTER DELETE ON persons
      BEGIN
        DELETE FROM persons_fts WHERE person_id = old.id;
      END;

      CREATE TABLE IF NOT EXISTS persona_reports (
        id TEXT PRIMARY KEY,
        person_id TEXT NOT NULL,
        report_type TEXT NOT NULL,
        reporter_email TEXT DEFAULT '',
        reason TEXT NOT NULL,
        details TEXT DEFAULT '',
        proof_url TEXT DEFAULT '',
        status TEXT DEFAULT 'PENDING',
        admin_note TEXT DEFAULT '',
        created_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL
      );

      -- NEXUS CONSOLE SITES & SEARCH TELEMETRY (console.shivonex.com)
      CREATE TABLE IF NOT EXISTS console_sites (
        id TEXT PRIMARY KEY,
        owner_user_id TEXT NOT NULL,
        owner_email TEXT NOT NULL,
        site_url TEXT NOT NULL,
        domain TEXT NOT NULL,
        verification_token TEXT NOT NULL,
        verification_method TEXT DEFAULT 'meta',
        verified INTEGER DEFAULT 0,
        sitemap_url TEXT DEFAULT '',
        last_audit_json TEXT DEFAULT '{}',
        created_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL
      );

      CREATE INDEX IF NOT EXISTS idx_console_sites_domain ON console_sites(domain);
      CREATE INDEX IF NOT EXISTS idx_console_sites_owner ON console_sites(owner_user_id, owner_email);

      CREATE TABLE IF NOT EXISTS search_analytics (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        query TEXT NOT NULL,
        category TEXT DEFAULT 'All',
        domain TEXT DEFAULT '',
        page_url TEXT DEFAULT '',
        country TEXT DEFAULT 'IN',
        device TEXT DEFAULT 'android',
        impressions INTEGER DEFAULT 1,
        clicks INTEGER DEFAULT 0,
        position REAL DEFAULT 1.0,
        day_key TEXT NOT NULL,
        created_at INTEGER NOT NULL
      );

      CREATE INDEX IF NOT EXISTS idx_search_analytics_day ON search_analytics(day_key, domain);
      CREATE INDEX IF NOT EXISTS idx_search_analytics_query ON search_analytics(query);

      CREATE TABLE IF NOT EXISTS site_crawl_requests (
        id TEXT PRIMARY KEY,
        domain TEXT NOT NULL,
        target_url TEXT NOT NULL,
        request_type TEXT DEFAULT 'indexing',
        status TEXT DEFAULT 'QUEUED',
        created_at INTEGER NOT NULL
      );
    `);

    // Migrate pre-existing tables safely
    this.safeAddColumn("documents", "og_image TEXT DEFAULT ''");
    this.safeAddColumn("documents", "site_name TEXT DEFAULT ''");
    this.safeAddColumn("documents", "published_at TEXT DEFAULT ''");
    this.safeAddColumn("documents", "first_seen INTEGER DEFAULT 0");
    this.safeAddColumn("documents", "last_crawled INTEGER DEFAULT 0");
    this.safeAddColumn("documents", "recrawl_interval_sec INTEGER DEFAULT 86400");
    this.safeAddColumn("documents", "next_recrawl_at INTEGER DEFAULT 0");

    // Migrate media_images and create images_fts BM25 full-text index
    this.safeAddColumn("media_images", "title TEXT DEFAULT ''");
    this.safeAddColumn("media_images", "caption TEXT DEFAULT ''");
    this.safeAddColumn("media_images", "page_title TEXT DEFAULT ''");
    this.safeAddColumn("media_images", "license TEXT DEFAULT ''");
    this.safeAddColumn("media_images", "credit TEXT DEFAULT ''");
    this.safeAddColumn("media_images", "url_hash TEXT DEFAULT ''");
    this.safeAddColumn("media_images", "validated_ok INTEGER DEFAULT 1");

    try {
      this.db.exec(`
        CREATE VIRTUAL TABLE IF NOT EXISTS images_fts USING fts5(
          img_url UNINDEXED,
          title,
          alt_text,
          caption,
          page_title,
          domain,
          tokenize='porter unicode61'
        );

        CREATE TRIGGER IF NOT EXISTS trg_media_images_ai AFTER INSERT ON media_images
        BEGIN
          INSERT INTO images_fts(img_url, title, alt_text, caption, page_title, domain)
          VALUES (new.image_url, COALESCE(new.title,''), COALESCE(new.alt_text,''), COALESCE(new.caption,''), COALESCE(new.page_title,''), COALESCE(new.domain,''));
        END;

        CREATE TRIGGER IF NOT EXISTS trg_media_images_au AFTER UPDATE ON media_images
        BEGIN
          DELETE FROM images_fts WHERE img_url = old.image_url;
          INSERT INTO images_fts(img_url, title, alt_text, caption, page_title, domain)
          VALUES (new.image_url, COALESCE(new.title,''), COALESCE(new.alt_text,''), COALESCE(new.caption,''), COALESCE(new.page_title,''), COALESCE(new.domain,''));
        END;

        CREATE TRIGGER IF NOT EXISTS trg_media_images_ad AFTER DELETE ON media_images
        BEGIN
          DELETE FROM images_fts WHERE img_url = old.image_url;
        END;

        INSERT INTO images_fts(img_url, title, alt_text, caption, page_title, domain)
        SELECT m.image_url, COALESCE(m.title,''), COALESCE(m.alt_text,''), COALESCE(m.caption,''), COALESCE(m.page_title,''), COALESCE(m.domain,'')
        FROM media_images m
        WHERE NOT EXISTS (SELECT 1 FROM images_fts f WHERE f.img_url = m.image_url);
      `);
    } catch {}

    try {
      this.db.exec(`
        UPDATE documents
        SET first_seen = COALESCE(NULLIF(first_seen, 0), updated_at),
            last_crawled = COALESCE(NULLIF(last_crawled, 0), updated_at)
        WHERE first_seen = 0 OR first_seen IS NULL OR last_crawled = 0 OR last_crawled IS NULL;
      `);
    } catch {}
  }

  private ensureStandaloneSeed() {
    try {
      const brands = getAllCuratedBrands();
      const nowIso = new Date().toISOString();
      const nowMs = Date.now();

      const stmt = this.db.prepare(`
        INSERT OR IGNORE INTO documents (
          id, url, canonical_url, domain, title, description, headings,
          body_text, favicon_url, og_image, site_name, published_at,
          language, content_hash, category,
          http_status, tranco_rank, pagerank, inbound_links, is_spam,
          sitelinks_json, crawled_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, '', ?, '', 'en', ?, 'All', 200, ?, ?, ?, 0, ?, ?, ?)
      `);

      const updateSitelinksStmt = this.db.prepare(`
        UPDATE documents SET sitelinks_json = ? WHERE url = ? AND (sitelinks_json IS NULL OR sitelinks_json = '[]')
      `);

      this.db.exec("BEGIN;");
      try {
        for (const s of brands) {
          const body = `${s.key} ${s.title} ${s.description} ${s.domain}`;
          const hash = crypto.createHash("sha256").update(body).digest("hex");
          const sitelinksJson = JSON.stringify(s.sitelinks || []);
          stmt.run(
            `brand_${s.trancoRank}_${s.domain.replace(/[^a-z0-9]/g, "_")}`,
            s.url,
            s.url,
            s.domain,
            s.title,
            s.description,
            `${s.key} ${s.title}`,
            body,
            `https://www.google.com/s2/favicons?sz=64&domain=${s.domain}`,
            s.title,
            hash,
            s.trancoRank,
            isWikipediaHost(s.domain) ? 0.5 : Math.max(1.5, 9.5 - s.trancoRank * 0.015),
            isWikipediaHost(s.domain) ? 5 : Math.max(12, 140 - Math.min(120, s.trancoRank)),
            sitelinksJson,
            nowIso,
            nowMs
          );
          if (s.sitelinks && s.sitelinks.length > 0) {
            updateSitelinksStmt.run(sitelinksJson, s.url);
          }
        }
        this.db.exec("COMMIT;");
      } catch (innerErr) {
        this.db.exec("ROLLBACK;");
        throw innerErr;
      }
    } catch (err) {
      console.warn("[SqliteFts5Index] Brand seed skipped:", err);
    }
  }

  public recordClick(url: string, query?: string) {
    if (!url) return;
    const now = Date.now();
    try {
      this.db
        .prepare(`
          INSERT INTO click_feedback(url, clicks, last_clicked_at)
          VALUES (?, 1, ?)
          ON CONFLICT(url) DO UPDATE SET clicks = clicks + 1, last_clicked_at = excluded.last_clicked_at
        `)
        .run(url.trim(), now);
      let dom = "";
      try {
        dom = new URL(url.trim()).hostname.replace(/^www\./, "");
      } catch {}
      const dayKey = new Date().toISOString().slice(0, 10);
      this.db
        .prepare(`
          INSERT INTO search_analytics (query, category, domain, page_url, country, device, impressions, clicks, position, day_key, created_at)
          VALUES (?, 'All', ?, ?, 'IN', 'android', 0, 1, 1.0, ?, ?)
        `)
        .run((query || dom || "direct").slice(0, 120), dom, url.trim(), dayKey, now);
    } catch {}
  }

  private getClickCountMap(urls: string[]): Map<string, number> {
    const map = new Map<string, number>();
    if (urls.length === 0) return map;
    try {
      const stmt = this.db.prepare("SELECT url, clicks FROM click_feedback WHERE url = ?");
      for (const u of urls) {
        const row = stmt.get(u) as { url: string; clicks: number } | undefined;
        if (row && row.clicks > 0) map.set(row.url, Number(row.clicks));
      }
    } catch {}
    return map;
  }

  public search(query: string, page: number = 1, limit: number = 10): ProviderDocument[] {
    const tokens = query
      .trim()
      .toLowerCase()
      .replace(/[^a-z0-9.\s]/g, " ")
      .split(/\s+/)
      .filter((t) => t.length > 0);

    if (tokens.length === 0) return [];

    const ftsMatch = tokens
      .map((t) => `"${t.replace(/"/g, "")}"*`)
      .join(" OR ");

    const rawRows = this.db
      .prepare(`
        SELECT
          d.id, d.url, d.canonical_url, d.domain, d.title, d.description,
          d.headings, d.body_text, d.favicon_url, d.og_image, d.site_name,
          d.published_at, d.language, d.tranco_rank,
          d.pagerank, d.inbound_links, d.sitelinks_json, d.crawled_at, d.updated_at,
          d.first_seen, d.last_crawled,
          -bm25(documents_fts, 10.0, 4.0, 5.0, 1.0, 8.0) AS bm25_score
        FROM documents_fts
        JOIN documents d ON d.id = documents_fts.doc_id
        WHERE documents_fts MATCH ? AND d.is_spam = 0
        ORDER BY bm25_score DESC
        LIMIT 150
      `)
      .all(ftsMatch) as any[];

    const cleanQ = query.trim().toLowerCase();
    const compactQ = cleanQ.replace(/\s+/g, "").replace(/\.(com|org|net|io|ai|dev|gov|in)$/, "");
    const curatedBrand = matchCuratedBrand(query);
    const nowMs = Date.now();
    const clickMap = this.getClickCountMap(rawRows.map((r) => String(r.url)));
    const isTimeSensitive = /\b(latest|today|tonight|now|breaking|news|current|update|updates|recent|recently|live|score|price|release|2025|2026|2027|trending)\b/i.test(cleanQ);

    const scored: ProviderDocument[] = rawRows.map((r) => {
      const domainLower = String(r.domain || "").toLowerCase().replace(/^www\./, "");
      const domainBase = domainLower.split(".")[0];
      const decodedTitle = decodeHtmlEntities(String(r.title || ""));
      const titleLower = decodedTitle.toLowerCase();
      const wiki = isWikipediaHost(domainLower) || isWikipediaHost(String(r.url));

      let parsedUrlPath = "/";
      try {
        parsedUrlPath = new URL(String(r.url)).pathname || "/";
      } catch {}

      let score = Math.max(0.5, Number(r.bm25_score || 0));

      // Navigational Detection (Curated Brand Map + Exact Domain/Homepage Match)
      let isNavigational = false;
      const matchesCurated =
        curatedBrand !== null &&
        (domainLower === curatedBrand.domain || domainLower.endsWith(`.${curatedBrand.domain}`)) &&
        !wiki;

      if (
        (matchesCurated || domainBase === compactQ || domainLower === cleanQ || domainLower === `${compactQ}.com`) &&
        (parsedUrlPath === "/" || parsedUrlPath === "/en/") &&
        !wiki
      ) {
        score += 180.0;
        isNavigational = true;
      } else if ((matchesCurated || domainBase === compactQ || domainLower === cleanQ) && !wiki) {
        score += 75.0;
      } else if (domainBase.startsWith(compactQ) && compactQ.length >= 3 && !wiki) {
        score += 30.0;
      } else if (domainLower.includes(compactQ) && compactQ.length >= 3 && !wiki) {
        score += 12.0;
      }

      // Wikipedia Policy: NO dominance boost — dampen below official/primary portals
      if (wiki) {
        score = Math.max(0.5, score * 0.48 - 18.0);
        isNavigational = false;
      } else {
        // Tranco Global Popularity Boost (non-Wikipedia)
        const rank = Number(r.tranco_rank || 999999);
        if (rank < 10000) {
          score += Math.max(0, 32.0 - rank / 350.0);
        }
        // PageRank Inbound Link Authority
        score += Math.min(28.0, Number(r.pagerank || 0.1) * 3.2);
      }

      // Exact Title Match Boost (capped for Wikipedia)
      if (!wiki) {
        if (titleLower === cleanQ) score += 26.0;
        else if (titleLower.startsWith(cleanQ)) score += 14.0;
        else if (titleLower.includes(cleanQ)) score += 6.0;
      }

      // HTTPS & Freshness Signals (strong boost for time-sensitive queries)
      if (String(r.url).startsWith("https://")) score += 3.0;
      const crawledMs = Number(r.last_crawled || r.updated_at || nowMs);
      const ageHours = Math.max(0, (nowMs - crawledMs) / (1000 * 60 * 60));
      if (isTimeSensitive) {
        if (ageHours < 2) score += 26.0;
        else if (ageHours < 12) score += 18.0;
        else if (ageHours < 24) score += 12.0;
        else if (ageHours < 72) score += 7.0;
      } else {
        if (ageHours < 24) score += 5.0;
        else if (ageHours < 168) score += 3.5;
      }
      if (r.published_at) {
        const pubTs = Date.parse(String(r.published_at));
        if (!Number.isNaN(pubTs)) {
          const pubAgeHours = Math.max(0, (nowMs - pubTs) / (1000 * 60 * 60));
          if (isTimeSensitive && pubAgeHours < 48) {
            score += Math.max(4.0, 18.0 - pubAgeHours * 0.25);
          }
        }
      }

      // User Click Feedback signal
      const clicks = clickMap.get(String(r.url)) || 0;
      if (clicks > 0) {
        score += Math.min(20.0, Math.log1p(clicks) * 5.0);
      }

      let sitelinks: Sitelink[] = [];
      try {
        const parsed = JSON.parse(String(r.sitelinks_json || "[]"));
        if (Array.isArray(parsed)) sitelinks = parsed;
      } catch {}
      if (sitelinks.length === 0 && isNavigational && curatedBrand?.sitelinks?.length) {
        sitelinks = curatedBrand.sitelinks;
      }

      const rawDesc = decodeHtmlEntities(String(r.description || "").trim());
      const rawBody = decodeHtmlEntities(String(r.body_text || "").trim());
      const snippetText = rawDesc || rawBody.slice(0, 220);

      const favicon =
        String(r.favicon_url || "").trim() ||
        `https://www.google.com/s2/favicons?domain=${domainLower}&sz=64`;

      const ogImg = String(r.og_image || "").trim() || undefined;
      const siteName =
        decodeHtmlEntities(String(r.site_name || "").trim()) ||
        (isNavigational && curatedBrand ? curatedBrand.title.split(/[–\-·:]/)[0].trim() : domainLower);

      return {
        id: String(r.id),
        url: String(r.url),
        canonicalUrl: String(r.canonical_url || r.url),
        title: decodedTitle || domainLower,
        snippet: snippetText,
        domain: domainLower,
        score: Math.round(score * 10) / 10,
        crawledAt: String(r.crawled_at || "").split("T")[0] || new Date().toISOString().split("T")[0],
        category: "All",
        language: String(r.language || "en"),
        source: siteName,
        isExternallySourced: false,
        metadataBadge: isNavigational ? "Official Website" : undefined,
        faviconUrl: favicon,
        imageUrl: ogImg,
        thumbnailUrl: ogImg,
        publishedAt: String(r.published_at || "").trim() || undefined,
        isNavigational,
        sitelinks
      };
    });

    // Inject curated brand entry at top if FTS didn't already include its URL
    if (curatedBrand && page === 1 && !scored.some((d) => d.domain === curatedBrand.domain && d.isNavigational)) {
      scored.unshift({
        id: `curated-${curatedBrand.key}`,
        url: curatedBrand.url,
        canonicalUrl: curatedBrand.url,
        title: curatedBrand.title,
        snippet: curatedBrand.description,
        domain: curatedBrand.domain,
        score: 260.0,
        crawledAt: new Date().toISOString().split("T")[0],
        category: "All",
        language: "en",
        source: curatedBrand.title.split(/[–\-·:]/)[0].trim(),
        isExternallySourced: false,
        metadataBadge: "Official Website",
        faviconUrl: `https://www.google.com/s2/favicons?domain=${curatedBrand.domain}&sz=64`,
        isNavigational: true,
        sitelinks: curatedBrand.sitelinks
      });
    }

    scored.sort((a, b) => b.score - a.score);

    // Cap each domain at 2 results per page so no single site dominates
    const domainCounts = new Map<string, number>();
    const capped: ProviderDocument[] = [];
    for (const item of scored) {
      const rootDomain = item.domain.split(".").slice(-2).join(".");
      const count = domainCounts.get(rootDomain) || 0;
      if (count >= 2) continue;
      domainCounts.set(rootDomain, count + 1);
      capped.push(item);
    }

    const startIdx = (Math.max(1, page) - 1) * limit;
    return capped.slice(startIdx, startIdx + limit);
  }

  public searchCrawledImages(query: string, limit: number = 12): ProviderDocument[] {
    const clean = query
      .trim()
      .toLowerCase()
      .replace(/[()[\]{}"'?!:;,.]+/g, " ")
      .replace(/\s+/g, " ")
      .trim();
    if (!clean) return [];
    const tokens = clean.split(/\s+/).filter((t) => t.length > 1);
    if (tokens.length === 0) return [];
    try {
      const ftsMatch = tokens.map((t) => `"${t.replace(/"/g, "")}"*`).join(" OR ");
      let rows = this.db
        .prepare(`
          SELECT m.image_url, m.thumbnail_url, m.source_page, m.domain, m.alt_text,
                 m.title, m.caption, m.page_title, m.license, m.credit, m.width, m.height,
                 -bm25(images_fts, 8.0, 6.0, 5.0, 4.0, 2.0) AS score
          FROM images_fts
          JOIN media_images m ON m.image_url = images_fts.img_url
          WHERE images_fts MATCH ? AND COALESCE(m.validated_ok, 1) = 1
          ORDER BY score DESC, m.discovered_at DESC
          LIMIT ?
        `)
        .all(ftsMatch, limit) as any[];

      if (rows.length === 0) {
        const pattern = `%${tokens[0]}%`;
        rows = this.db
          .prepare(`
            SELECT image_url, thumbnail_url, source_page, domain, alt_text,
                   title, caption, page_title, license, credit, width, height, 6.0 AS score
            FROM media_images
            WHERE (lower(alt_text) LIKE ? OR lower(title) LIKE ? OR lower(page_title) LIKE ? OR lower(domain) LIKE ?)
              AND COALESCE(validated_ok, 1) = 1
            ORDER BY discovered_at DESC
            LIMIT ?
          `)
          .all(pattern, pattern, pattern, pattern, limit) as any[];
      }

      return rows
        .filter((r) => String(r.image_url || "").startsWith("http"))
        .map((r, i) => ({
          id: `crawl-img-${i}-${Buffer.from(String(r.image_url)).toString("hex").slice(0, 8)}`,
          url: String(r.source_page || r.image_url),
          canonicalUrl: String(r.source_page || r.image_url),
          title: decodeHtmlEntities(String(r.title || r.alt_text || r.page_title || clean)),
          snippet: decodeHtmlEntities(String(r.caption || r.alt_text || clean)),
          domain: String(r.domain || "web").replace(/^www\./, ""),
          score: Number(r.score || 8.5 - i * 0.1),
          crawledAt: new Date().toISOString().split("T")[0],
          category: "Images" as const,
          language: "en",
          source: String(r.domain || "web"),
          isExternallySourced: false,
          imageUrl: String(r.image_url),
          thumbnailUrl: String(r.thumbnail_url || r.image_url),
          width: Number(r.width || 0) || undefined,
          height: Number(r.height || 0) || undefined,
          altText: decodeHtmlEntities(String(r.alt_text || r.title || clean)),
          license: String(r.license || "") || undefined,
          credit: String(r.credit || "") || undefined
        }));
    } catch {
      return [];
    }
  }

  public upsertProducts(products: ProductItem[]): void {
    if (!products || products.length === 0) return;
    const now = Date.now();
    try {
      const stmt = this.db.prepare(`
        INSERT INTO products (
          id, title, price_text, price_amount, currency, image_url, product_url,
          store_name, store_domain, store_logo_url, rating, review_count, delivery_info, in_stock, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(product_url) DO UPDATE SET
          title = excluded.title,
          price_text = excluded.price_text,
          price_amount = excluded.price_amount,
          image_url = excluded.image_url,
          store_name = excluded.store_name,
          rating = excluded.rating,
          review_count = excluded.review_count,
          delivery_info = excluded.delivery_info,
          in_stock = excluded.in_stock,
          updated_at = excluded.updated_at
      `);
      for (const p of products) {
        if (!p.title || !p.imageUrl || !p.productUrl) continue;
        stmt.run(
          p.id,
          p.title.slice(0, 160),
          p.priceText || "",
          Number(p.priceAmount || 0),
          p.currency || "INR",
          p.imageUrl,
          p.productUrl,
          p.storeName || p.storeDomain,
          p.storeDomain,
          p.storeLogoUrl || "",
          Number(p.rating || 0),
          Number(p.reviewCount || 0),
          p.deliveryInfo || "",
          p.inStock === false ? 0 : 1,
          now
        );
      }
    } catch {}
  }

  public searchProducts(query: string, limit: number = 10): ProductItem[] {
    const tokens = query
      .trim()
      .toLowerCase()
      .replace(/[^a-z0-9\s]/g, " ")
      .split(/\s+/)
      .filter((t) => t.length > 1 && !["best", "under", "buy", "price", "cheap", "top", "good", "for", "with", "in", "on"].includes(t));
    if (tokens.length === 0) return [];
    const maxPriceMatch = query.match(/(?:under|below|<)\s*(?:₹|\$|rs\.?\s*)?(\d{2,7})/i);
    const maxPrice = maxPriceMatch ? parseFloat(maxPriceMatch[1]) : null;
    const ftsExpr = tokens.map((t) => `"${t}"*`).join(" OR ");
    try {
      let rows = this.db
        .prepare(`
          SELECT p.*, -bm25(products_fts, 6.0, 2.0, 1.0) AS score
          FROM products_fts
          JOIN products p ON p.id = products_fts.prod_id
          WHERE products_fts MATCH ?
          ORDER BY score DESC, p.updated_at DESC
          LIMIT ?
        `)
        .all(ftsExpr, limit * 2) as any[];

      if (rows.length === 0 && tokens[0]) {
        const pat = `%${tokens[0]}%`;
        rows = this.db
          .prepare(`
            SELECT *, 1.0 AS score FROM products
            WHERE lower(title) LIKE ? OR lower(store_name) LIKE ? OR lower(store_domain) LIKE ?
            ORDER BY updated_at DESC
            LIMIT ?
          `)
          .all(pat, pat, pat, limit * 2) as any[];
      }

      return rows
        .filter((r) => (maxPrice && Number(r.price_amount) > 0 ? Number(r.price_amount) <= maxPrice * 1.15 : true))
        .slice(0, limit)
        .map((r) => ({
          id: String(r.id),
          title: decodeHtmlEntities(String(r.title)),
          priceText: String(r.price_text || ""),
          priceAmount: Number(r.price_amount || 0) || undefined,
          currency: String(r.currency || "INR"),
          imageUrl: String(r.image_url),
          productUrl: String(r.product_url),
          storeName: decodeHtmlEntities(String(r.store_name || r.store_domain)),
          storeDomain: String(r.store_domain),
          storeLogoUrl: String(r.store_logo_url || `https://www.google.com/s2/favicons?domain=${r.store_domain}&sz=64`),
          rating: Number(r.rating || 0) || undefined,
          reviewCount: Number(r.review_count || 0) || undefined,
          deliveryInfo: String(r.delivery_info || "") || undefined,
          inStock: Number(r.in_stock) !== 0
        }));
    } catch {
      return [];
    }
  }

  public getBodyTextsForUrls(urls: string[]): Map<string, string> {
    const out = new Map<string, string>();
    if (!urls || urls.length === 0) return out;
    try {
      const stmt = this.db.prepare(
        "SELECT url, headings, description, body_text FROM documents WHERE url = ? LIMIT 1"
      );
      for (const u of urls.slice(0, 8)) {
        const row = stmt.get(u) as any;
        if (row) {
          const combined = [
            decodeHtmlEntities(String(row.headings || "")),
            decodeHtmlEntities(String(row.description || "")),
            decodeHtmlEntities(String(row.body_text || ""))
          ]
            .filter(Boolean)
            .join(" — ")
            .replace(/\s+/g, " ")
            .trim();
          if (combined) {
            out.set(u, combined.slice(0, 1800));
          }
        }
      }
    } catch {}
    return out;
  }

  public getIndexSummary() {
    try {
      const docsCount = Number((this.db.prepare("SELECT COUNT(*) as c FROM documents WHERE is_spam = 0").get() as any)?.c || 0);
      const domainsCount = Number((this.db.prepare("SELECT COUNT(DISTINCT domain) as c FROM documents WHERE is_spam = 0").get() as any)?.c || 0);
      const qTotal = Number((this.db.prepare("SELECT COUNT(*) as c FROM crawl_queue").get() as any)?.c || 0);
      const qPending = Number((this.db.prepare("SELECT COUNT(*) as c FROM crawl_queue WHERE status = 'PENDING'").get() as any)?.c || 0);
      const qDone = Number((this.db.prepare("SELECT COUNT(*) as c FROM crawl_queue WHERE status = 'DONE'").get() as any)?.c || 0);
      const qFailed = Number((this.db.prepare("SELECT COUNT(*) as c FROM crawl_queue WHERE status = 'FAILED'").get() as any)?.c || 0);
      const qDomains = Number((this.db.prepare("SELECT COUNT(DISTINCT domain) as c FROM crawl_queue").get() as any)?.c || 0);
      const imgCount = Number((this.db.prepare("SELECT COUNT(*) as c FROM media_images").get() as any)?.c || 0);
      const vidCount = Number((this.db.prepare("SELECT COUNT(*) as c FROM media_videos").get() as any)?.c || 0);
      const prodCount = Number((this.db.prepare("SELECT COUNT(*) as c FROM products").get() as any)?.c || 0);
      const persCount = Number((this.db.prepare("SELECT COUNT(*) as c FROM persons").get() as any)?.c || 0);
      const sitesCount = Number((this.db.prepare("SELECT COUNT(*) as c FROM console_sites WHERE verified = 1").get() as any)?.c || 0);
      const topDomains = (this.db
        .prepare("SELECT domain, COUNT(*) as count FROM documents WHERE is_spam = 0 GROUP BY domain ORDER BY count DESC LIMIT 12")
        .all() as any[]).map((r) => ({ domain: String(r.domain), count: Number(r.count) }));
      return {
        documentsCount: docsCount,
        uniqueDomainsCount: domainsCount,
        curatedBrandsCount: CURATED_BRAND_MAP.size > 0 ? getAllCuratedBrands().length : 0,
        queueTotal: qTotal,
        queuePending: qPending,
        queueDone: qDone,
        queueFailed: qFailed,
        queueUniqueDomainsCount: qDomains,
        mediaImagesCount: imgCount,
        mediaVideosCount: vidCount,
        productsCount: prodCount,
        personasCount: persCount,
        verifiedSitesCount: sitesCount,
        topDomains
      };
    } catch {
      return {
        documentsCount: 0,
        uniqueDomainsCount: 0,
        curatedBrandsCount: 0,
        queueTotal: 0,
        queuePending: 0,
        queueDone: 0,
        queueFailed: 0,
        queueUniqueDomainsCount: 0,
        mediaImagesCount: 0,
        mediaVideosCount: 0,
        productsCount: 0,
        personasCount: 0,
        verifiedSitesCount: 0,
        topDomains: []
      };
    }
  }

  public recordSearchEvent(
    query: string,
    category: string,
    topDocs: Array<{ domain: string; url: string }>,
    country: string = "IN",
    device: string = "android"
  ) {
    if (!query) return;
    const now = Date.now();
    const dayKey = new Date().toISOString().slice(0, 10);
    try {
      const stmt = this.db.prepare(`
        INSERT INTO search_analytics (query, category, domain, page_url, country, device, impressions, clicks, position, day_key, created_at)
        VALUES (?, ?, ?, ?, ?, ?, 1, 0, ?, ?, ?)
      `);
      if (topDocs.length === 0) {
        stmt.run(query.slice(0, 120), category, "", "", country, device, 1.0, dayKey, now);
      } else {
        topDocs.slice(0, 5).forEach((d, idx) => {
          stmt.run(query.slice(0, 120), category, d.domain || "", d.url || "", country, device, idx + 1, dayKey, now);
        });
      }
    } catch {}
  }

  public searchCrawledVideos(query: string, limit: number = 8): ProviderDocument[] {
    const clean = query.trim().toLowerCase();
    if (!clean) return [];
    const tokens = clean.split(/\s+/).filter((t) => t.length > 1);
    if (tokens.length === 0) return [];
    try {
      const pattern = `%${tokens[0]}%`;
      const rows = this.db
        .prepare(`
          SELECT video_url, title, thumbnail_url, channel, duration, views, platform
          FROM media_videos
          WHERE (lower(title) LIKE ? OR lower(channel) LIKE ?)
            AND lower(video_url) NOT LIKE '%wikipedia.org%'
          ORDER BY discovered_at DESC
          LIMIT ?
        `)
        .all(pattern, pattern, limit) as any[];

      return rows.map((r, i) => {
        let domain = "youtube.com";
        try {
          domain = new URL(String(r.video_url)).hostname.replace(/^www\./, "");
        } catch {}
        return {
          id: `crawl-vid-${i}-${Buffer.from(String(r.video_url)).toString("hex").slice(0, 8)}`,
          url: String(r.video_url),
          canonicalUrl: String(r.video_url),
          title: decodeHtmlEntities(String(r.title || "Video")),
          snippet: `${String(r.channel || domain)} • ${String(r.platform || "Video")}`,
          domain,
          score: domain.includes("youtube") ? 9.5 - i * 0.1 : 6.5 - i * 0.1,
          crawledAt: new Date().toISOString().split("T")[0],
          category: "Videos" as const,
          language: "en",
          source: String(r.platform || domain),
          isExternallySourced: false,
          imageUrl: String(r.thumbnail_url || ""),
          thumbnailUrl: String(r.thumbnail_url || ""),
          channel: decodeHtmlEntities(String(r.channel || domain)),
          duration: String(r.duration || ""),
          views: String(r.views || "")
        };
      });
    } catch {
      return [];
    }
  }

  public getSuggestions(prefix: string, limit: number = 6): string[] {
    const clean = prefix.trim().toLowerCase();
    if (!clean) return [];

    const out: string[] = [];
    const seen = new Set<string>();

    try {
      // Check Curated Brands first for fast navigational autocomplete
      for (const [k, brand] of CURATED_BRAND_MAP.entries()) {
        if (k.startsWith(clean) && !isWikipediaHost(brand.domain)) {
          const label = brand.title.split(/[·|\-–:]/)[0].trim();
          const low = label.toLowerCase();
          if (label && !seen.has(low)) {
            seen.add(low);
            out.push(label);
            if (out.length >= limit) return out;
          }
        }
      }

      const rows = this.db
        .prepare(`
          SELECT title, domain, tranco_rank
          FROM documents
          WHERE is_spam = 0
            AND lower(domain) NOT LIKE '%wikipedia.org%'
            AND (lower(title) LIKE ? OR lower(domain) LIKE ?)
          ORDER BY tranco_rank ASC, pagerank DESC
          LIMIT ?
        `)
        .all(`${clean}%`, `${clean}%`, limit * 2) as any[];

      for (const r of rows) {
        const title = decodeHtmlEntities(String(r.title || "")).split(/[·|\-–]/)[0].trim();
        const key = title.toLowerCase();
        if (title && !seen.has(key)) {
          seen.add(key);
          out.push(title);
        }
        if (out.length >= limit) break;
      }

      if (out.length < limit) {
        const qRows = this.db
          .prepare(`
            SELECT domain FROM crawl_queue
            WHERE lower(domain) LIKE ?
            ORDER BY priority DESC
            LIMIT ?
          `)
          .all(`${clean}%`, limit * 2) as any[];
        for (const r of qRows) {
          const base = String(r.domain || "").replace(/^www\./, "").split(".")[0];
          if (base && !seen.has(base)) {
            seen.add(base);
            out.push(base);
          }
          if (out.length >= limit) break;
        }
      }
    } catch {}

    return out.slice(0, limit);
  }

  public getRelatedQueries(query: string, topTitles: string[] = []): string[] {
    return buildRelatedQueries(query, topTitles);
  }

  public enqueueUrl(url: string, priority: number = 25, source: string = "user_submission") {
    try {
      const domain = new URL(url).hostname.replace(/^www\./, "");
      const now = Date.now();
      this.db
        .prepare(`
          INSERT OR REPLACE INTO crawl_queue
          (url, domain, priority, depth, status, retries, next_retry_at, source, discovered_at, updated_at)
          VALUES (?, ?, ?, 0, 'PENDING', 0, 0, ?, ?, ?)
        `)
        .run(url, domain, priority, source, now, now);
    } catch {}
  }

  public mintApiKey(label: string = "NEXUS Search API Client"): { apiKey: string; createdAt: number; dailyLimit: number } {
    const apiKey = `nx_live_${crypto.randomBytes(18).toString("hex")}`;
    const now = Date.now();
    const today = new Date().toISOString().slice(0, 10);
    this.db
      .prepare(`
        INSERT INTO api_keys (api_key, label, created_at, requests_today, last_reset_day, active)
        VALUES (?, ?, ?, 0, ?, 1)
      `)
      .run(apiKey, label.slice(0, 80), now, today);
    return { apiKey, createdAt: now, dailyLimit: 2500 };
  }

  public validateAndConsumeApiKey(apiKey: string): { valid: boolean; remaining: number; error?: string } {
    const dailyLimit = 2500;
    try {
      const row = this.db
        .prepare("SELECT api_key, requests_today, last_reset_day, active FROM api_keys WHERE api_key = ?")
        .get(apiKey) as any;

      if (!row || Number(row.active) !== 1) {
        return { valid: false, remaining: 0, error: "Invalid or inactive API key." };
      }

      const today = new Date().toISOString().slice(0, 10);
      const countToday = row.last_reset_day === today ? Number(row.requests_today || 0) : 0;

      if (countToday >= dailyLimit) {
        return { valid: false, remaining: 0, error: "Daily API key quota reached (2,500 requests/day)." };
      }

      this.db
        .prepare("UPDATE api_keys SET requests_today = ?, last_reset_day = ? WHERE api_key = ?")
        .run(countToday + 1, today, apiKey);

      return { valid: true, remaining: Math.max(0, dailyLimit - (countToday + 1)) };
    } catch {
      return { valid: false, remaining: 0, error: "API key verification error." };
    }
  }

  public getStats() {
    try {
      const docsRow = this.db.prepare("SELECT COUNT(*) as cnt FROM documents WHERE is_spam = 0").get() as any;
      const cutoff24h = Date.now() - 24 * 60 * 60 * 1000;
      const freshRow = this.db
        .prepare("SELECT COUNT(*) as cnt FROM documents WHERE is_spam = 0 AND COALESCE(NULLIF(last_crawled, 0), updated_at) >= ?")
        .get(cutoff24h) as any;
      const queueRow = this.db
        .prepare("SELECT COUNT(*) as cnt FROM crawl_queue WHERE status = 'PENDING'")
        .get() as any;
      const ppmRow = this.db
        .prepare("SELECT value FROM crawler_stats WHERE key = 'pages_per_minute'")
        .get() as any;
      const projRow = this.db
        .prepare("SELECT value FROM crawler_stats WHERE key = 'projected_pages_per_day'")
        .get() as any;
      const discRow = this.db
        .prepare("SELECT value FROM crawler_stats WHERE key = 'discovered_sites_today'")
        .get() as any;

      return {
        documentsCount: Number(docsRow?.cnt || 0),
        freshLast24hCount: Number(freshRow?.cnt || 0),
        queuePending: Number(queueRow?.cnt || 0),
        pagesPerMinute: Number(ppmRow?.value || 0),
        projectedPagesPerDay: Number(projRow?.value || 0),
        discoveredSitesToday: Number(discRow?.value || 0)
      };
    } catch {
      return {
        documentsCount: 0,
        freshLast24hCount: 0,
        queuePending: 0,
        pagesPerMinute: 0,
        projectedPagesPerDay: 0,
        discoveredSitesToday: 0
      };
    }
  }

  // ==========================================
  // AI MODE CHAT PERSISTENCE & ACCOUNT SYNC
  // ==========================================

  public listAiChatSessions(userId: string, searchQuery: string = "") {
    try {
      const uid = (userId || "guest_user").trim();
      const q = searchQuery.trim().toLowerCase();
      const rows = (q
        ? this.db
            .prepare(`
              SELECT DISTINCT s.id, s.user_id, s.title, s.created_at, s.updated_at, s.pinned
              FROM ai_chat_sessions s
              LEFT JOIN ai_chat_messages m ON m.session_id = s.id
              WHERE s.user_id = ? AND (lower(s.title) LIKE ? OR lower(m.content) LIKE ?)
              ORDER BY s.updated_at DESC
              LIMIT 100
            `)
            .all(uid, `%${q}%`, `%${q}%`)
        : this.db
            .prepare(`
              SELECT id, user_id, title, created_at, updated_at, pinned
              FROM ai_chat_sessions
              WHERE user_id = ?
              ORDER BY updated_at DESC
              LIMIT 100
            `)
            .all(uid)) as any[];

      return rows.map((r) => ({
        id: String(r.id),
        userId: String(r.user_id),
        title: String(r.title),
        createdAt: Number(r.created_at),
        updatedAt: Number(r.updated_at),
        pinned: Boolean(r.pinned),
        messages: this.getAiChatMessages(String(r.id))
      }));
    } catch {
      return [];
    }
  }

  public getAiChatMessages(sessionId: string) {
    try {
      const rows = this.db
        .prepare(`
          SELECT id, session_id, role, content, citations_json, follow_ups_json, created_at
          FROM ai_chat_messages
          WHERE session_id = ?
          ORDER BY created_at ASC
        `)
        .all(sessionId) as any[];

      return rows.map((r) => ({
        id: String(r.id),
        sessionId: String(r.session_id),
        role: String(r.role),
        content: String(r.content),
        citations: JSON.parse(String(r.citations_json || "[]")),
        followUpQuestions: JSON.parse(String(r.follow_ups_json || "[]")),
        createdAt: Number(r.created_at)
      }));
    } catch {
      return [];
    }
  }

  public upsertAiChatSessionWithMessages(
    userId: string,
    session: {
      id: string;
      title: string;
      createdAt?: number;
      updatedAt?: number;
      pinned?: boolean;
      messages?: Array<{
        id: string;
        role: string;
        content: string;
        citations?: any[];
        followUpQuestions?: string[];
        createdAt?: number;
      }>;
    }
  ) {
    const now = Date.now();
    const uid = (userId || "guest_user").trim();
    const createdAt = Number(session.createdAt || now);
    const updatedAt = Number(session.updatedAt || now);
    const title = String(session.title || "New NEXUS AI Chat").slice(0, 120);

    this.db.exec("BEGIN;");
    try {
      this.db
        .prepare(`
          INSERT INTO ai_chat_sessions(id, user_id, title, created_at, updated_at, pinned)
          VALUES (?, ?, ?, ?, ?, ?)
          ON CONFLICT(id) DO UPDATE SET
            title = excluded.title,
            updated_at = MAX(ai_chat_sessions.updated_at, excluded.updated_at),
            pinned = excluded.pinned
        `)
        .run(session.id, uid, title, createdAt, updatedAt, session.pinned ? 1 : 0);

      if (Array.isArray(session.messages)) {
        const msgStmt = this.db.prepare(`
          INSERT OR REPLACE INTO ai_chat_messages
          (id, session_id, role, content, citations_json, follow_ups_json, created_at)
          VALUES (?, ?, ?, ?, ?, ?, ?)
        `);
        for (const m of session.messages) {
          msgStmt.run(
            m.id,
            session.id,
            m.role,
            m.content,
            JSON.stringify(m.citations || []),
            JSON.stringify(m.followUpQuestions || []),
            Number(m.createdAt || now)
          );
        }
      }
      this.db.exec("COMMIT;");
    } catch (e) {
      this.db.exec("ROLLBACK;");
      throw e;
    }
  }

  public renameAiChatSession(userId: string, sessionId: string, newTitle: string): boolean {
    const res = this.db
      .prepare("UPDATE ai_chat_sessions SET title = ?, updated_at = ? WHERE id = ? AND user_id = ?")
      .run(newTitle.trim().slice(0, 120), Date.now(), sessionId, userId);
    return Number(res.changes || 0) > 0;
  }

  public deleteAiChatSession(userId: string, sessionId: string): boolean {
    const res = this.db
      .prepare("DELETE FROM ai_chat_sessions WHERE id = ? AND user_id = ?")
      .run(sessionId, userId);
    return Number(res.changes || 0) > 0;
  }
}
