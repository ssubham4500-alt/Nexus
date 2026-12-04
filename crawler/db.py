#!/usr/bin/env python3
"""
NEXUS Shared SQLite + FTS5 Index & Graph Database Layer.
Shared across Python 24/7 crawler (WAL writer) and Node.js search API (WAL reader/writer).
"""

import html as html_lib
import json
import os
import sqlite3
import time
from typing import Any, Dict, List, Optional

DEFAULT_DB_PATH = os.path.abspath(
    os.path.join(os.path.dirname(__file__), "..", "data", "nexus_index.db")
)

WIKIPEDIA_HOSTS = (
    "wikipedia.org",
    "wiktionary.org",
    "wikimedia.org",
    "wikibooks.org",
    "wikiversity.org",
    "wikiquote.org",
    "wikidata.org",
)


def is_wikipedia_host(domain: str) -> bool:
    clean = (domain or "").lower().removeprefix("www.")
    return any(clean == h or clean.endswith("." + h) for h in WIKIPEDIA_HOSTS)


def root_domain(domain: str) -> str:
    clean = (domain or "").lower().removeprefix("www.")
    parts = [p for p in clean.split(".") if p]
    if len(parts) <= 2:
        return clean
    if parts[-2] in ("co", "com", "org", "net", "gov", "ac", "edu") and len(parts) >= 3:
        return ".".join(parts[-3:])
    return ".".join(parts[-2:])


def get_db_path() -> str:
    path = os.environ.get("NEXUS_DB_PATH") or DEFAULT_DB_PATH
    parent = os.path.dirname(os.path.abspath(path))
    if parent and not os.path.exists(parent):
        os.makedirs(parent, exist_ok=True)
    return path


def connect_sync(db_path: Optional[str] = None) -> sqlite3.Connection:
    path = db_path or get_db_path()
    conn = sqlite3.connect(path, timeout=30.0, isolation_level=None)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA journal_mode=WAL;")
    conn.execute("PRAGMA synchronous=NORMAL;")
    conn.execute("PRAGMA busy_timeout=10000;")
    conn.execute("PRAGMA temp_store=MEMORY;")
    conn.execute("PRAGMA foreign_keys=ON;")
    return conn


SCHEMA_SQL = """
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
    updated_at INTEGER NOT NULL,
    first_seen INTEGER DEFAULT 0,
    last_crawled INTEGER DEFAULT 0,
    recrawl_interval_sec INTEGER DEFAULT 86400,
    next_recrawl_at INTEGER DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_documents_domain ON documents(domain);
CREATE INDEX IF NOT EXISTS idx_documents_tranco ON documents(tranco_rank);
CREATE INDEX IF NOT EXISTS idx_documents_updated ON documents(updated_at);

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

CREATE INDEX IF NOT EXISTS idx_queue_status_prio ON crawl_queue(status, priority DESC, next_retry_at ASC);
CREATE INDEX IF NOT EXISTS idx_queue_domain ON crawl_queue(domain);

CREATE TABLE IF NOT EXISTS links (
    source_domain TEXT NOT NULL,
    target_domain TEXT NOT NULL,
    target_url TEXT DEFAULT '',
    created_at INTEGER NOT NULL,
    PRIMARY KEY (source_domain, target_domain)
);

CREATE INDEX IF NOT EXISTS idx_links_target ON links(target_domain);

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
    title TEXT DEFAULT '',
    caption TEXT DEFAULT '',
    page_title TEXT DEFAULT '',
    license TEXT DEFAULT '',
    credit TEXT DEFAULT '',
    url_hash TEXT DEFAULT '',
    validated_ok INTEGER DEFAULT 1,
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

CREATE TABLE IF NOT EXISTS crawler_discovery_state (
    source TEXT PRIMARY KEY,
    cursor TEXT DEFAULT '',
    discovered_count INTEGER DEFAULT 0,
    updated_at INTEGER NOT NULL
);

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
"""


def _safe_add_column(conn: sqlite3.Connection, table: str, col_def: str) -> None:
    try:
        conn.execute(f"ALTER TABLE {table} ADD COLUMN {col_def};")
    except Exception:
        pass


def init_db(db_path: Optional[str] = None) -> str:
    path = db_path or get_db_path()
    conn = connect_sync(path)
    try:
        conn.executescript(SCHEMA_SQL)
        _safe_add_column(conn, "documents", "og_image TEXT DEFAULT ''")
        _safe_add_column(conn, "documents", "site_name TEXT DEFAULT ''")
        _safe_add_column(conn, "documents", "published_at TEXT DEFAULT ''")
        _safe_add_column(conn, "documents", "first_seen INTEGER DEFAULT 0")
        _safe_add_column(conn, "documents", "last_crawled INTEGER DEFAULT 0")
        _safe_add_column(conn, "documents", "recrawl_interval_sec INTEGER DEFAULT 86400")
        _safe_add_column(conn, "documents", "next_recrawl_at INTEGER DEFAULT 0")
        _safe_add_column(conn, "media_images", "title TEXT DEFAULT ''")
        _safe_add_column(conn, "media_images", "caption TEXT DEFAULT ''")
        _safe_add_column(conn, "media_images", "page_title TEXT DEFAULT ''")
        _safe_add_column(conn, "media_images", "license TEXT DEFAULT ''")
        _safe_add_column(conn, "media_images", "credit TEXT DEFAULT ''")
        _safe_add_column(conn, "media_images", "url_hash TEXT DEFAULT ''")
        _safe_add_column(conn, "media_images", "validated_ok INTEGER DEFAULT 1")
        conn.executescript(
            """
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
            """
        )
        conn.execute("CREATE INDEX IF NOT EXISTS idx_documents_recrawl ON documents(next_recrawl_at);")
        conn.execute(
            """
            UPDATE documents
            SET first_seen = COALESCE(NULLIF(first_seen, 0), updated_at),
                last_crawled = COALESCE(NULLIF(last_crawled, 0), updated_at)
            WHERE first_seen = 0 OR first_seen IS NULL OR last_crawled = 0 OR last_crawled IS NULL
            """
        )
    finally:
        conn.close()
    return path


def _compute_recrawl_interval(domain: str, tranco_rank: int, changed: bool, current_interval: int) -> int:
    news_hints = ("news", "bbc", "reuters", "theverge", "techcrunch", "arstechnica", "ycombinator", "github", "reddit", "guardian", "nytimes")
    dom_l = (domain or "").lower()
    if any(h in dom_l for h in news_hints):
        base = 900 if changed else 1800  # 15–30 min for breaking/news portals
    elif tranco_rank < 500:
        base = 3600 if changed else 7200  # 1–2h for top popular portals
    elif tranco_rank < 10000:
        base = 21600 if changed else 43200  # 6–12h
    else:
        base = 86400 if changed else min(604800, max(86400, int(current_interval * 1.5)))
    return max(600, min(604800, base))


def upsert_document(conn: sqlite3.Connection, doc: Dict[str, Any]) -> str:
    now_ms = int(time.time() * 1000)
    sitelinks = doc.get("sitelinks") or []
    sitelinks_json = json.dumps(sitelinks) if isinstance(sitelinks, list) else str(sitelinks)

    existing = conn.execute(
        "SELECT id, content_hash, tranco_rank, sitelinks_json, first_seen, recrawl_interval_sec FROM documents WHERE url = ?",
        (doc["url"],),
    ).fetchone()

    doc_id = doc.get("id") or (existing["id"] if existing else f"doc_{abs(hash(doc['url']))}")
    tranco_rank = doc.get("tranco_rank")
    if tranco_rank is None:
        tranco_rank = existing["tranco_rank"] if existing else 999999
    if (not sitelinks) and existing and existing["sitelinks_json"]:
        sitelinks_json = existing["sitelinks_json"]

    first_seen = (existing["first_seen"] if existing and existing["first_seen"] else now_ms)
    prev_interval = (existing["recrawl_interval_sec"] if existing and existing["recrawl_interval_sec"] else 86400)

    if existing and existing["content_hash"] == doc.get("content_hash", "") and doc.get("content_hash"):
        interval_sec = _compute_recrawl_interval(doc["domain"], int(tranco_rank), changed=False, current_interval=int(prev_interval))
        next_recrawl = now_ms + (interval_sec * 1000)
        conn.execute(
            """
            UPDATE documents
            SET crawled_at = ?, updated_at = ?, last_crawled = ?,
                recrawl_interval_sec = ?, next_recrawl_at = ?, http_status = ?,
                og_image = CASE WHEN ? != '' THEN ? ELSE og_image END,
                site_name = CASE WHEN ? != '' THEN ? ELSE site_name END,
                published_at = CASE WHEN ? != '' THEN ? ELSE published_at END
            WHERE id = ?
            """,
            (
                doc["crawled_at"],
                now_ms,
                now_ms,
                interval_sec,
                next_recrawl,
                int(doc.get("http_status", 200)),
                doc.get("og_image", ""),
                doc.get("og_image", ""),
                doc.get("site_name", ""),
                doc.get("site_name", ""),
                doc.get("published_at", ""),
                doc.get("published_at", ""),
                existing["id"],
            ),
        )
        return "UNCHANGED"

    interval_sec = _compute_recrawl_interval(doc["domain"], int(tranco_rank), changed=True, current_interval=int(prev_interval))
    next_recrawl = now_ms + (interval_sec * 1000)

    conn.execute(
        """
        INSERT INTO documents (
            id, url, canonical_url, domain, title, description, headings,
            body_text, favicon_url, og_image, site_name, published_at,
            language, content_hash, category,
            http_status, tranco_rank, pagerank, inbound_links, is_spam,
            sitelinks_json, crawled_at, updated_at, first_seen, last_crawled,
            recrawl_interval_sec, next_recrawl_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(url) DO UPDATE SET
            canonical_url = excluded.canonical_url,
            domain = excluded.domain,
            title = excluded.title,
            description = excluded.description,
            headings = excluded.headings,
            body_text = excluded.body_text,
            favicon_url = CASE WHEN excluded.favicon_url != '' THEN excluded.favicon_url ELSE documents.favicon_url END,
            og_image = CASE WHEN excluded.og_image != '' THEN excluded.og_image ELSE documents.og_image END,
            site_name = CASE WHEN excluded.site_name != '' THEN excluded.site_name ELSE documents.site_name END,
            published_at = CASE WHEN excluded.published_at != '' THEN excluded.published_at ELSE documents.published_at END,
            language = excluded.language,
            content_hash = excluded.content_hash,
            http_status = excluded.http_status,
            tranco_rank = MIN(documents.tranco_rank, excluded.tranco_rank),
            is_spam = excluded.is_spam,
            sitelinks_json = CASE WHEN excluded.sitelinks_json != '[]' THEN excluded.sitelinks_json ELSE documents.sitelinks_json END,
            crawled_at = excluded.crawled_at,
            updated_at = excluded.updated_at,
            first_seen = CASE WHEN documents.first_seen > 0 THEN documents.first_seen ELSE excluded.first_seen END,
            last_crawled = excluded.last_crawled,
            recrawl_interval_sec = excluded.recrawl_interval_sec,
            next_recrawl_at = excluded.next_recrawl_at
        """,
        (
            doc_id,
            doc["url"],
            doc.get("canonical_url") or doc["url"],
            doc["domain"],
            doc["title"],
            doc.get("description", ""),
            doc.get("headings", ""),
            doc.get("body_text", ""),
            doc.get("favicon_url", ""),
            doc.get("og_image", ""),
            doc.get("site_name", ""),
            doc.get("published_at", ""),
            doc.get("language", "en"),
            doc.get("content_hash", ""),
            doc.get("category", "All"),
            int(doc.get("http_status", 200)),
            int(tranco_rank),
            float(doc.get("pagerank", 0.15)),
            int(doc.get("inbound_links", 0)),
            int(doc.get("is_spam", 0)),
            sitelinks_json,
            doc["crawled_at"],
            now_ms,
            first_seen,
            now_ms,
            interval_sec,
            next_recrawl,
        ),
    )
    return "INDEXED" if not existing else "UPDATED"


def save_media_images(conn: sqlite3.Connection, images: List[Dict[str, Any]]) -> int:
    if not images:
        return 0
    now_ms = int(time.time() * 1000)
    saved = 0
    for img in images[:18]:
        image_url = (img.get("image_url") or "").strip()
        if not image_url:
            continue
        conn.execute(
            """
            INSERT INTO media_images (
                image_url, thumbnail_url, source_page, domain, alt_text,
                title, caption, page_title, license, credit, url_hash, validated_ok,
                width, height, discovered_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?, ?)
            ON CONFLICT(image_url) DO UPDATE SET
                alt_text = CASE WHEN excluded.alt_text != '' THEN excluded.alt_text ELSE media_images.alt_text END,
                title = CASE WHEN excluded.title != '' THEN excluded.title ELSE media_images.title END,
                caption = CASE WHEN excluded.caption != '' THEN excluded.caption ELSE media_images.caption END,
                page_title = CASE WHEN excluded.page_title != '' THEN excluded.page_title ELSE media_images.page_title END
            """,
            (
                image_url,
                img.get("thumbnail_url") or image_url,
                img.get("source_page", ""),
                img.get("domain", ""),
                (img.get("alt_text") or "")[:240],
                (img.get("title") or img.get("alt_text") or "")[:240],
                (img.get("caption") or "")[:300],
                (img.get("page_title") or "")[:200],
                (img.get("license") or "")[:100],
                (img.get("credit") or "")[:120],
                (img.get("url_hash") or "")[:64],
                int(img.get("width") or 0),
                int(img.get("height") or 0),
                now_ms,
            ),
        )
        saved += 1
    return saved


def save_products(conn: sqlite3.Connection, products: List[Dict[str, Any]]) -> int:
    if not products:
        return 0
    now_ms = int(time.time() * 1000)
    saved = 0
    for prod in products[:10]:
        prod_url = (prod.get("product_url") or "").strip()
        title = (prod.get("title") or "").strip()
        img = (prod.get("image_url") or "").strip()
        if not prod_url or not title or not img:
            continue
        conn.execute(
            """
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
            """,
            (
                prod.get("id") or f"prod_{abs(hash(prod_url))}",
                title[:160],
                (prod.get("price_text") or "")[:40],
                float(prod.get("price_amount") or 0.0),
                (prod.get("currency") or "INR")[:8],
                img,
                prod_url,
                (prod.get("store_name") or prod.get("store_domain") or "Store")[:80],
                (prod.get("store_domain") or "shop")[:100],
                prod.get("store_logo_url") or "",
                float(prod.get("rating") or 0.0),
                int(prod.get("review_count") or 0),
                (prod.get("delivery_info") or "")[:80],
                int(prod.get("in_stock", 1)),
                now_ms,
            ),
        )
        saved += 1
    return saved


def save_media_videos(conn: sqlite3.Connection, videos: List[Dict[str, Any]]) -> int:
    if not videos:
        return 0
    now_ms = int(time.time() * 1000)
    saved = 0
    for vid in videos[:10]:
        video_url = (vid.get("video_url") or "").strip()
        if not video_url:
            continue
        conn.execute(
            """
            INSERT OR IGNORE INTO media_videos (
                video_url, title, thumbnail_url, channel, duration, views, platform, discovered_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                video_url,
                (vid.get("title") or "Video")[:200],
                vid.get("thumbnail_url") or "",
                (vid.get("channel") or "Web")[:100],
                (vid.get("duration") or "")[:20],
                (vid.get("views") or "")[:40],
                (vid.get("platform") or "Web")[:40],
                now_ms,
            ),
        )
        saved += 1
    return saved


def recompute_pagerank(conn: sqlite3.Connection, iterations: int = 8, damping: float = 0.85) -> int:
    """Computes domain-level PageRank from discovered outbound links and updates documents."""
    edges = conn.execute("SELECT source_domain, target_domain FROM links").fetchall()
    domain_rows = conn.execute("SELECT DISTINCT domain FROM documents").fetchall()
    domains = {r["domain"] for r in domain_rows}
    for e in edges:
        domains.add(e["source_domain"])
        domains.add(e["target_domain"])

    n = len(domains)
    if n == 0:
        return 0

    inbound_counts: Dict[str, int] = {d: 0 for d in domains}
    outbound: Dict[str, List[str]] = {d: [] for d in domains}
    inbound_map: Dict[str, List[str]] = {d: [] for d in domains}

    for e in edges:
        src, dst = e["source_domain"], e["target_domain"]
        if src != dst:
            outbound[src].append(dst)
            inbound_map[dst].append(src)
            inbound_counts[dst] = inbound_counts.get(dst, 0) + 1

    ranks: Dict[str, float] = {d: 1.0 / n for d in domains}
    base = (1.0 - damping) / n

    for _ in range(iterations):
        next_ranks: Dict[str, float] = {}
        for d in domains:
            score = base
            for src in inbound_map[d]:
                out_len = max(1, len(outbound[src]))
                score += damping * (ranks[src] / out_len)
            next_ranks[d] = score
        ranks = next_ranks

    conn.execute("BEGIN")
    try:
        for d, pr in ranks.items():
            # Normalize nicely around 0.1 .. 10.0 combined with inbound count; never over-rank Wikipedia
            raw_scaled = min(10.0, max(0.1, round(pr * n * 0.5, 4)))
            scaled = min(1.0, raw_scaled) if is_wikipedia_host(d) else raw_scaled
            conn.execute(
                "UPDATE documents SET pagerank = ?, inbound_links = ? WHERE domain = ?",
                (scaled, inbound_counts.get(d, 0), d),
            )
        conn.execute("COMMIT")
    except Exception:
        conn.execute("ROLLBACK")
        raise

    return n


def set_stat(conn: sqlite3.Connection, key: str, value: Any) -> None:
    conn.execute(
        """
        INSERT INTO crawler_stats(key, value, updated_at)
        VALUES (?, ?, ?)
        ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at
        """,
        (key, str(value), int(time.time() * 1000)),
    )


def recover_stuck_queue(conn: sqlite3.Connection) -> int:
    res = conn.execute(
        "UPDATE crawl_queue SET status = 'PENDING' WHERE status = 'CRAWLING'"
    )
    return res.rowcount or 0


def search_fts5(conn: sqlite3.Connection, query: str, limit: int = 10) -> List[Dict[str, Any]]:
    clean = " ".join(w for w in query.strip().lower().split() if w.isalnum())
    if not clean:
        return []

    fts_expr = " OR ".join(f'"{tok}"*' for tok in clean.split())
    rows = conn.execute(
        """
        SELECT
            d.id, d.url, d.domain, d.title, d.description, d.og_image, d.site_name,
            d.favicon_url, d.tranco_rank, d.pagerank, d.sitelinks_json,
            d.first_seen, d.last_crawled, d.updated_at,
            -bm25(documents_fts, 10.0, 4.0, 5.0, 1.0, 8.0) AS bm25_score
        FROM documents_fts
        JOIN documents d ON d.id = documents_fts.doc_id
        WHERE documents_fts MATCH ? AND d.is_spam = 0
        ORDER BY bm25_score DESC
        LIMIT 120
        """,
        (fts_expr,),
    ).fetchall()

    now_ms = int(time.time() * 1000)
    tokens_set = set(clean.split())
    is_time_sensitive = bool(
        tokens_set & {"latest", "today", "tonight", "now", "breaking", "news", "current", "update", "recent", "live", "2025", "2026", "2027"}
    )

    q_compact = clean.replace(" ", "")
    scored = []
    for r in rows:
        domain_clean = r["domain"].lower().removeprefix("www.")
        host_base = domain_clean.split(".")[0]
        wiki = is_wikipedia_host(domain_clean)
        raw_bm25 = float(r["bm25_score"] or 0.0)

        if wiki:
            score = raw_bm25 * 0.48 - 18.0
        else:
            score = raw_bm25
            if host_base == q_compact or domain_clean == clean:
                score += 120.0
            elif host_base.startswith(q_compact):
                score += 40.0
            if r["tranco_rank"] and r["tranco_rank"] < 10000:
                score += max(0.0, 25.0 - (r["tranco_rank"] / 400.0))
            score += float(r["pagerank"] or 0.0) * 3.0
            if r["url"].startswith("https://"):
                score += 4.0
            crawled_ms = int(r["last_crawled"] or r["updated_at"] or now_ms)
            age_hours = max(0.0, (now_ms - crawled_ms) / 3600000.0)
            if is_time_sensitive:
                if age_hours < 2:
                    score += 24.0
                elif age_hours < 12:
                    score += 16.0
                elif age_hours < 24:
                    score += 10.0
            elif age_hours < 24:
                score += 4.0

        scored.append(
            {
                "id": r["id"],
                "url": r["url"],
                "domain": r["domain"],
                "title": html_lib.unescape(r["title"] or ""),
                "description": html_lib.unescape(r["description"] or ""),
                "og_image": r["og_image"] or "",
                "site_name": html_lib.unescape(r["site_name"] or ""),
                "favicon_url": r["favicon_url"] or f"https://www.google.com/s2/favicons?sz=64&domain={r['domain']}",
                "tranco_rank": r["tranco_rank"],
                "score": round(score, 2),
                "sitelinks": json.loads(r["sitelinks_json"] or "[]"),
            }
        )

    scored.sort(key=lambda x: x["score"], reverse=True)

    # Cap results at max 2 per root domain per page
    domain_counts: Dict[str, int] = {}
    diversified: List[Dict[str, Any]] = []
    for item in scored:
        rdom = root_domain(item["domain"])
        cnt = domain_counts.get(rdom, 0)
        if cnt < 2:
            domain_counts[rdom] = cnt + 1
            diversified.append(item)
            if len(diversified) >= limit:
                break

    return diversified
