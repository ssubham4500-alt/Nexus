FROM python:3.11-slim

WORKDIR /app/crawler

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    NEXUS_DB_PATH=/app/data/nexus_index.db \
    CRAWL_CONCURRENCY=24 \
    PER_DOMAIN_DELAY_SEC=1.5 \
    FETCH_TRANCO_ON_BOOT=true

RUN apt-get update && apt-get install -y --no-install-recommends \
    libxml2 libxslt1.1 sqlite3 ca-certificates \
    && rm -rf /var/lib/apt/lists/*

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY . .
RUN mkdir -p /app/data

CMD ["python3", "supervisor.py"]
