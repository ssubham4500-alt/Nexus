# NEXUS 24/7 Autonomous Crawler & SQLite FTS5 Index

High-throughput asynchronous Python crawler sharing a WAL-mode SQLite FTS5 BM25 database (`data/nexus_index.db`) with the Node.js search API.

## Architecture
- `db.py` — Shared SQLite WAL schema (`documents`, `documents_fts` FTS5 BM25 table, `crawl_queue`, `links`, `crawler_stats`, `api_keys`) and PageRank computation.
- `tranco_seed.py` — Curated flagship domain registry (with official sitelinks) + Tranco Top 10,000 downloader/seeder (`seeds_tranco_10k.csv`).
- `crawler.py` — Async `aiohttp` + `aiosqlite` spider (with stdlib fallback), URL normalization, SSRF blocklist, SHA-256 content dedup, `robots.txt` compliance, `sitemap.xml` ingestion, per-domain politeness, exponential backoff retries, and live throughput telemetry (15,000+ pages/day target).
- `supervisor.py` — 24/7 watchdog process that recovers interrupted jobs on boot and auto-restarts `crawler.py` on failure.

## Quick Local Run
```bash
cd crawler
pip install -r requirements.txt
python3 crawler.py --bootstrap --fetch-tranco
python3 supervisor.py
```

## Deployment Options

### 1. VPS (Ubuntu/Debian + Docker Compose or systemd)
With Docker Compose (runs both `nexus-crawler` and `nexus-backend` sharing `./data`):
```bash
export OPENROUTER_API_KEY="sk-or-v1-..."
docker compose -f crawler/docker-compose.yml up -d --build
docker logs -f nexus-crawler-24x7
```

Or with `systemd` directly on a Linux VPS:
```ini
[Unit]
Description=NEXUS 24/7 Python Crawler Supervisor
After=network.target

[Service]
Type=simple
WorkingDirectory=/opt/nexus/crawler
Environment=NEXUS_DB_PATH=/opt/nexus/data/nexus_index.db
Environment=CRAWL_CONCURRENCY=24
Environment=FETCH_TRANCO_ON_BOOT=true
ExecStart=/usr/bin/python3 /opt/nexus/crawler/supervisor.py
Restart=always
RestartSec=5

[Install]
WantedBy=multi-user.target
```

### 2. Railway
1. Connect this Git repository to Railway.
2. Add two services sharing a mounted Persistent Volume at `/app/data`:
   - **Backend Service**: Root directory `/backend`, start command `npm run build && npm start`, env `NEXUS_DB_PATH=/app/data/nexus_index.db`, `OPENROUTER_API_KEY=...`.
   - **Crawler Service**: Root directory `/crawler` (auto-detects `Dockerfile`), env `NEXUS_DB_PATH=/app/data/nexus_index.db`, `CRAWL_CONCURRENCY=24`, `FETCH_TRANCO_ON_BOOT=true`.

### 3. Render
1. Deploy **Web Service** from `/backend` with a Persistent Disk mounted at `/app/data`.
2. Deploy **Background Worker** from `/crawler/Dockerfile` attached to the same disk or syncing `/app/data/nexus_index.db`.

### 4. Fly.io
1. Provision a persistent Fly Volume (`fly volumes create nexus_data --size 10`).
2. Deploy using `crawler/Dockerfile` for the worker process group and `/backend` for the `app` process group mounting `/app/data`.
