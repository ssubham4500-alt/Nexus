# Deploying NEXUS Backend & 24/7 Crawler to a Permanent Public URL

Because the AI Studio preview host is temporary, deploy `backend/` to **Cloud Run**, **Railway**, or **Render** for a permanent HTTPS domain (e.g. `https://search.yourdomain.com`).

## Required Server Environment Variables
- `OPENROUTER_API_KEY`: Your OpenRouter API key for AI Overview & Deep Research (server-side only).
- `PUBLIC_BASE_URL`: Your permanent public HTTPS origin without trailing slash (e.g. `https://nexus-search.onrender.com`), used in `/opensearch.xml` and `/search`.
- `NEXUS_DB_PATH`: `/app/data/nexus_index.db`

---

## Option 1: Google Cloud Run
From the repository root:
```bash
gcloud builds submit --tag gcr.io/YOUR_PROJECT_ID/nexus-backend -f backend/Dockerfile .
gcloud run deploy nexus-backend \
  --image gcr.io/YOUR_PROJECT_ID/nexus-backend \
  --platform managed \
  --region asia-southeast1 \
  --allow-unauthenticated \
  --set-env-vars "NEXUS_DB_PATH=/app/data/nexus_index.db,OPENROUTER_API_KEY=your_key,PUBLIC_BASE_URL=https://YOUR_CLOUD_RUN_URL"
```

## Option 2: Railway
1. Create a new Railway project from this GitHub repo (`railway.toml` is preconfigured).
2. Add a persistent Volume mounted at `/app/data`.
3. Set `OPENROUTER_API_KEY`, `NEXUS_DB_PATH=/app/data/nexus_index.db`, and `PUBLIC_BASE_URL=https://<your-app>.up.railway.app`.
4. Add a second service from `crawler/Dockerfile` sharing the volume to run `python3 supervisor.py` 24/7.

## Option 3: Render
1. Connect the repository as a **Blueprint** (`backend/render.yaml` is preconfigured with a 5 GB persistent `/app/data` disk).
2. Enter `OPENROUTER_API_KEY` and `PUBLIC_BASE_URL` in Render's Environment dashboard.
