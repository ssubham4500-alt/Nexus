import crypto from "crypto";
import fs from "fs";
import path from "path";
import express, { NextFunction, Request, Response } from "express";
import cors from "cors";
import helmet from "helmet";
import rateLimit from "express-rate-limit";
import dotenv from "dotenv";
import { PersistentCrawlQueue } from "./crawler/queue";
import { SearchIndexer } from "./crawler/indexer";
import { ContinuousCrawlerWorker } from "./crawler/worker";
import { SearchProviderManager } from "./providers";
import { OrbitConnectAuthService } from "./identity";
import { DeepResearchManager } from "./deepResearch";
import { SqliteFts5Index } from "./db/sqliteIndex";
import { renderResultsPageHtml, renderStartPageHtml } from "./web/searchHtml";
import {
  aiSeoAuditWithDinoAi,
  AiModeChatTurn,
  assistPersonaWithDinoAi,
  DinoUserContext,
  generateAiModeResponse,
  streamAiModeResponse,
  summarizePageWithDinoAi
} from "./aiOverview";
import { PersonaService } from "./services/personaService";
import { ConsoleService } from "./services/consoleService";
import { isUnsafeFetchHost } from "./providers/productProvider";

dotenv.config();

process.on("uncaughtException", (err) => {
  console.error("[NEXUS Server] Uncaught exception caught safely:", err);
});
process.on("unhandledRejection", (reason) => {
  console.error("[NEXUS Server] Unhandled rejection caught safely:", reason);
});

const app = express();
const PORT = process.env.PORT || 8085;
const OPENSEARCH_URL = process.env.OPENSEARCH_URL || "http://localhost:9200";

app.set("trust proxy", 1);
app.use(
  helmet({
    contentSecurityPolicy: {
      directives: {
        defaultSrc: ["'self'"],
        styleSrc: ["'self'", "'unsafe-inline'"],
        scriptSrc: ["'self'", "'unsafe-inline'"],
        imgSrc: ["'self'", "data:", "https:", "http:"]
      }
    }
  })
);
app.use(cors({ origin: "*" }));
app.use(express.json({ limit: "50mb" }));
app.use(express.static(path.resolve(__dirname, "../public")));

// Global API & Search rate limiters
const searchLimiter = rateLimit({
  windowMs: 60 * 1000,
  max: 180,
  standardHeaders: true,
  legacyHeaders: false,
  message: { error: "Rate limit exceeded. Please throttle query frequency." }
});

const apiKeyMintLimiter = rateLimit({
  windowMs: 60 * 60 * 1000,
  max: 20,
  standardHeaders: true,
  legacyHeaders: false,
  message: { error: "Too many API key creation requests. Please try again later." }
});

// Shared SQLite FTS5 WAL index, crawl queue, in-memory BM25 indexer, auth, Persona, Console & Deep Research
const sqliteIndex = new SqliteFts5Index();
const personaService = new PersonaService(sqliteIndex);
const consoleService = new ConsoleService(sqliteIndex);
const crawlQueue = new PersistentCrawlQueue();
const searchIndexer = new SearchIndexer();
const crawlerWorker = new ContinuousCrawlerWorker(crawlQueue, searchIndexer);
const providerManager = new SearchProviderManager(searchIndexer, sqliteIndex, personaService);
const authService = new OrbitConnectAuthService();
const deepResearchManager = new DeepResearchManager(searchIndexer, sqliteIndex);

app.use("/media/personas", express.static(personaService.getUploadDir()));

if (process.env.DISABLE_INTERNAL_NODE_CRAWLER !== "true") {
  crawlerWorker.start();
}

function getRequestOrigin(req: Request): string {
  const configured = (process.env.PUBLIC_BASE_URL || "").trim().replace(/\/$/, "");
  if (configured) return configured;
  const proto = (req.headers["x-forwarded-proto"] as string)?.split(",")[0]?.trim() || req.protocol || "http";
  const host = req.get("host") || `localhost:${PORT}`;
  return `${proto}://${host}`;
}

/**
 * Enforces API-key + daily quota protection for external REST API consumers
 * while allowing verified first-party NEXUS Android clients and same-origin requests.
 */
function requireApiKeyOrFirstParty(req: Request, res: Response, next: NextFunction) {
  const apiKey =
    (req.header("x-api-key") || (typeof req.query.api_key === "string" ? req.query.api_key : "")).trim();

  if (apiKey) {
    const check = sqliteIndex.validateAndConsumeApiKey(apiKey);
    if (!check.valid) {
      const code = check.error?.includes("quota") ? 429 : 401;
      return res.status(code).json({ error: check.error || "Unauthorized API key" });
    }
    res.setHeader("X-RateLimit-Remaining", String(check.remaining));
    return next();
  }

  const clientHeader = (req.header("x-nexus-client") || "").trim().toLowerCase();
  const host = req.get("host") || "";
  const referer = req.get("referer") || "";
  if (
    clientHeader === "android-app" ||
    host.startsWith("localhost") ||
    host.startsWith("127.0.0.1") ||
    host.startsWith("10.0.2.2") ||
    (referer && host && referer.includes(host))
  ) {
    return next();
  }

  return res.status(401).json({
    error: "API key required for external requests. Mint a key via POST /api/keys and pass header 'X-API-Key'."
  });
}

interface SubmissionItem {
  id: string;
  url: string;
  sitemapUrl?: string;
  description?: string;
  status: "QUEUED" | "CRAWLING" | "INDEXED" | "FAILED";
  submittedAt: number;
}
const submissionQueue: SubmissionItem[] = [];

// ==========================================
// PUBLIC WEB SEARCH UI & OPENSEARCH BROWSER INTEGRATION (PART E)
// ==========================================
app.get("/", (req: Request, res: Response) => {
  res.type("html").send(renderStartPageHtml(getRequestOrigin(req)));
});

app.get("/search", searchLimiter, async (req: Request, res: Response) => {
  const origin = getRequestOrigin(req);
  const query = typeof req.query.q === "string" ? req.query.q.trim() : "";
  const category = typeof req.query.category === "string" ? req.query.category : "All";
  const page = Math.max(1, parseInt(req.query.page as string, 10) || 1);
  const safeParam = typeof req.query.safe === "string" ? req.query.safe.trim().toLowerCase() : "1";
  const safeSearchOn = !(safeParam === "0" || safeParam === "off" || safeParam === "false");

  if (!query) {
    return res.type("html").send(renderStartPageHtml(origin));
  }

  // Hard block illegal queries regardless of safeSearchOn
  if (/\b(csam|cp|child\s*porn|underage\s*sex|loli\s*sex|nonconsensual|rape\s*video)\b/i.test(query)) {
    return res.status(400).type("text/plain").send("Search blocked by NEXUS safety policy.");
  }

  try {
    const response = await providerManager.search(query, category, page, 10);
    if (safeSearchOn && (category === "Images" || category === "Videos") && Array.isArray(response?.results)) {
      const nsfwHost = /(pornhub|xvideos|xnxx|xhamster|redtube|youporn|brazzers|onlyfans|spankbang|chaturbate)/i;
      response.results = response.results.filter((r: any) => !nsfwHost.test(`${r?.domain || ""} ${r?.url || ""}`));
    }
    return res.type("html").send(renderResultsPageHtml(origin, query, category, page, response));
  } catch (err: any) {
    return res.status(500).type("text/plain").send(`NEXUS search error: ${err.message}`);
  }
});

app.get("/opensearch.xml", (req: Request, res: Response) => {
  const origin = getRequestOrigin(req);
  const xml = `<?xml version="1.0" encoding="UTF-8"?>
<OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
  <ShortName>NEXUS</ShortName>
  <Description>Search the web with NEXUS (FTS5 BM25 &amp; AI Synthesis)</Description>
  <InputEncoding>UTF-8</InputEncoding>
  <OutputEncoding>UTF-8</OutputEncoding>
  <Image width="64" height="64" type="image/png">${origin}/favicon.png</Image>
  <Url type="text/html" method="get" template="${origin}/search?q={searchTerms}" />
  <Url type="application/x-suggestions+json" method="get" template="${origin}/suggest?q={searchTerms}&amp;format=opensearch" />
</OpenSearchDescription>`;
  res.setHeader("Content-Type", "application/opensearchdescription+xml; charset=utf-8");
  res.send(xml);
});

app.get("/suggest", (req: Request, res: Response) => {
  const prefix = typeof req.query.q === "string" ? req.query.q.trim() : "";
  if (!prefix) {
    return req.query.format === "opensearch"
      ? res.json(["", []])
      : res.json({ query: "", suggestions: [] });
  }

  const ftsSuggestions = sqliteIndex.getSuggestions(prefix, 6);
  const legacySuggestions = searchIndexer.getSuggestions(prefix.toLowerCase(), 6);
  const merged = Array.from(new Set([...ftsSuggestions, ...legacySuggestions])).slice(0, 6);

  if (req.query.format === "opensearch") {
    return res.json([prefix, merged]);
  }
  return res.json({ query: prefix, suggestions: merged });
});

app.post("/api/keys", apiKeyMintLimiter, (req: Request, res: Response) => {
  const label = typeof req.body?.label === "string" ? req.body.label : "NEXUS Search API Client";
  const created = sqliteIndex.mintApiKey(label);
  res.status(201).json({
    success: true,
    apiKey: created.apiKey,
    dailyLimit: created.dailyLimit,
    createdAt: created.createdAt,
    usage: "Pass 'X-API-Key: <key>' header to GET /api/search?q=instagram&page=1"
  });
});

// ==========================================
// SYSTEM HEALTH & STATS
// ==========================================
app.get("/api/health", async (_req: Request, res: Response) => {
  let openSearchStatus = "standalone_sqlite_fts5";
  try {
    const osRes = await fetch(`${OPENSEARCH_URL}/_cluster/health`, { signal: AbortSignal.timeout(1000) });
    if (osRes.ok) {
      const data: any = await osRes.json();
      openSearchStatus = data.status || "connected";
    }
  } catch {
    openSearchStatus = "standalone_sqlite_fts5";
  }

  const dbStats = sqliteIndex.getStats();
  const diagnostics = crawlerWorker.getDiagnostics();

  res.json({
    status: "ok",
    service: "NEXUS Search, Deep Research & Orbit Connect Backend",
    version: "4.0.0",
    ecosystem: "Orbit Connect (Dino, Prime Browser, My Lab, NEXUS)",
    indexEngine: "SQLite FTS5 BM25 + PageRank",
    openSearchStatus,
    indexedPagesCount: Math.max(dbStats.documentsCount, diagnostics.pagesIndexed),
    freshLast24hCount: dbStats.freshLast24hCount,
    queueSize: Math.max(dbStats.queuePending, diagnostics.pagesAwaitingProcessing),
    pagesPerMinute: dbStats.pagesPerMinute,
    projectedPagesPerDay: dbStats.projectedPagesPerDay,
    discoveredSitesToday: dbStats.discoveredSitesToday,
    openRouterConfigured: Boolean((process.env.OPENROUTER_API_KEY || "").trim()),
    timestamp: new Date().toISOString()
  });
});

app.get("/api/stats", (_req: Request, res: Response) => {
  const dbStats = sqliteIndex.getStats();
  const diagnostics = crawlerWorker.getDiagnostics();
  res.json({
    totalIndexedDocs: Math.max(dbStats.documentsCount, diagnostics.pagesIndexed),
    freshLast24hCount: dbStats.freshLast24hCount,
    activeQueueSize: Math.max(dbStats.queuePending, diagnostics.pagesAwaitingProcessing),
    avgResponseTimeMs: diagnostics.averageLatencyMs,
    pagesPerMinute: dbStats.pagesPerMinute,
    projectedPagesPerDay: dbStats.projectedPagesPerDay,
    discoveredSitesToday: dbStats.discoveredSitesToday
  });
});

app.get("/api/index/summary", (_req: Request, res: Response) => {
  res.json(sqliteIndex.getIndexSummary());
});

// ==========================================
// SEARCH & AUTOCOMPLETE API ENDPOINTS
// ==========================================
app.get("/api/search", searchLimiter, requireApiKeyOrFirstParty, async (req: Request, res: Response) => {
  const query = typeof req.query.q === "string" ? req.query.q.trim() : "";
  const page = Math.max(1, parseInt(req.query.page as string, 10) || 1);
  const limit = Math.min(parseInt(req.query.limit as string, 10) || 10, 50);

  if (!query) {
    return res.status(400).json({ error: "Query parameter 'q' is required." });
  }

  try {
    const response = await providerManager.searchWeb(query, page, limit);
    res.json(response);
  } catch (err: any) {
    console.error("[NEXUS API] Search failed:", err);
    res.status(500).json({ error: "Search execution failed.", details: err.message });
  }
});

app.get("/api/search/images", searchLimiter, requireApiKeyOrFirstParty, async (req: Request, res: Response) => {
  const query = typeof req.query.q === "string" ? req.query.q.trim() : "";
  const page = Math.max(1, parseInt(req.query.page as string, 10) || 1);
  const limit = Math.min(parseInt(req.query.limit as string, 10) || 12, 50);

  if (!query) return res.status(400).json({ error: "Query parameter 'q' is required." });
  try {
    const response = await providerManager.searchImages(query, page, limit);
    res.json(response);
  } catch (err: any) {
    res.status(500).json({ error: "Image search failed.", details: err.message });
  }
});

app.get("/api/search/videos", searchLimiter, requireApiKeyOrFirstParty, async (req: Request, res: Response) => {
  const query = typeof req.query.q === "string" ? req.query.q.trim() : "";
  const page = Math.max(1, parseInt(req.query.page as string, 10) || 1);
  const limit = Math.min(parseInt(req.query.limit as string, 10) || 10, 50);

  if (!query) return res.status(400).json({ error: "Query parameter 'q' is required." });
  try {
    const response = await providerManager.searchVideos(query, page, limit);
    res.json(response);
  } catch (err: any) {
    res.status(500).json({ error: "Video search failed.", details: err.message });
  }
});

app.get("/api/search/news", searchLimiter, requireApiKeyOrFirstParty, async (req: Request, res: Response) => {
  const query = typeof req.query.q === "string" ? req.query.q.trim() : "";
  const page = Math.max(1, parseInt(req.query.page as string, 10) || 1);
  const limit = Math.min(parseInt(req.query.limit as string, 10) || 10, 50);

  if (!query) return res.status(400).json({ error: "Query parameter 'q' is required." });
  try {
    const response = await providerManager.searchNews(query, page, limit);
    res.json(response);
  } catch (err: any) {
    res.status(500).json({ error: "News search failed.", details: err.message });
  }
});

app.get("/api/suggest", (req: Request, res: Response) => {
  const prefix = typeof req.query.q === "string" ? req.query.q.trim() : "";
  if (!prefix) return res.json({ query: "", suggestions: [] });
  const ftsSuggestions = sqliteIndex.getSuggestions(prefix, 6);
  const memSuggestions = searchIndexer.getSuggestions(prefix.toLowerCase(), 6);
  const suggestions = Array.from(new Set([...ftsSuggestions, ...memSuggestions])).slice(0, 6);
  res.json({ query: prefix, suggestions });
});

app.post("/api/feedback/click", (req: Request, res: Response) => {
  const url = typeof req.body?.url === "string" ? req.body.url.trim() : "";
  const query = typeof req.body?.query === "string" ? req.body.query.trim() : undefined;
  if (url.startsWith("http")) {
    sqliteIndex.recordClick(url, query);
  }
  res.json({ ok: true });
});

// ==========================================
// LIGHTWEIGHT CACHING IMAGE PROXY (SSRF-SAFE, HOTLINK BYPASS)
// ==========================================
const IMG_CACHE_DIR = path.resolve(__dirname, "../data/img_cache");
if (!fs.existsSync(IMG_CACHE_DIR)) {
  fs.mkdirSync(IMG_CACHE_DIR, { recursive: true });
}

app.get("/img", async (req: Request, res: Response) => {
  const rawUrl = typeof req.query.url === "string" ? req.query.url.trim() : "";
  if (!rawUrl || !rawUrl.startsWith("http") || isUnsafeFetchHost(rawUrl)) {
    return res.status(400).json({ error: "Invalid or blocked image URL." });
  }
  try {
    const hash = crypto.createHash("sha256").update(rawUrl).digest("hex");
    const cacheFile = path.join(IMG_CACHE_DIR, `${hash}.bin`);
    const metaFile = path.join(IMG_CACHE_DIR, `${hash}.ct`);

    if (fs.existsSync(cacheFile) && fs.existsSync(metaFile)) {
      const ct = fs.readFileSync(metaFile, "utf8") || "image/jpeg";
      res.setHeader("Content-Type", ct);
      res.setHeader("Cache-Control", "public, max-age=86400");
      return res.sendFile(cacheFile);
    }

    const origin = new URL(rawUrl).origin;
    const upstream = await fetch(rawUrl, {
      headers: {
        "User-Agent": "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36",
        Referer: origin,
        Accept: "image/avif,image/webp,image/png,image/jpeg,image/*,*/*;q=0.8"
      },
      redirect: "follow",
      signal: AbortSignal.timeout(5500)
    });
    if (!upstream.ok) {
      return res.status(upstream.status).end();
    }
    const ct = upstream.headers.get("content-type") || "image/jpeg";
    if (!ct.toLowerCase().startsWith("image/") && !ct.toLowerCase().includes("octet-stream")) {
      return res.status(415).json({ error: "Upstream response is not an image." });
    }
    const arrBuf = await upstream.arrayBuffer();
    const buf = Buffer.from(arrBuf);
    if (buf.length > 0 && buf.length <= 4 * 1024 * 1024) {
      fs.writeFileSync(cacheFile, buf);
      fs.writeFileSync(metaFile, ct);
    }
    res.setHeader("Content-Type", ct);
    res.setHeader("Cache-Control", "public, max-age=86400");
    return res.send(buf);
  } catch (err: any) {
    return res.status(502).json({ error: "Image proxy fetch failed." });
  }
});

app.post("/api/submit-url", (req: Request, res: Response) => {
  const { url, sitemapUrl, description } = req.body;
  if (!url || typeof url !== "string") {
    return res.status(400).json({ error: "URL is required" });
  }
  const id = "sub-" + Math.random().toString(36).substring(2, 9);
  const submission: SubmissionItem = {
    id,
    url,
    sitemapUrl,
    description,
    status: "QUEUED",
    submittedAt: Date.now()
  };
  submissionQueue.unshift(submission);
  crawlQueue.enqueue(url, 10, 0, "user_submission");
  sqliteIndex.enqueueUrl(url, 25, "user_submission");
  res.status(201).json({
    message: "URL successfully submitted and prioritized in NEXUS crawl queue.",
    submission
  });
});

// ==========================================
// ORBIT CONNECT ECOSYSTEM AUTHENTICATION
// ==========================================
app.post("/api/auth/register", (req: Request, res: Response) => {
  const { email, password, displayName } = req.body;
  if (!email || !password) {
    return res.status(400).json({ error: "Email and password are required." });
  }
  try {
    const result = authService.registerUser(email, password, displayName || "");
    res.json({ success: true, user: result.user, token: result.token });
  } catch (err: any) {
    res.status(400).json({ error: err.message });
  }
});

app.post("/api/auth/login", (req: Request, res: Response) => {
  const { email, password } = req.body;
  if (!email || !password) {
    return res.status(400).json({ error: "Email and password are required." });
  }
  try {
    const result = authService.authenticateWithPassword(email, password);
    res.json({ success: true, user: result.user, token: result.token });
  } catch (err: any) {
    res.status(401).json({ error: err.message });
  }
});

app.post("/api/auth/google", (req: Request, res: Response) => {
  const { email, displayName, photoUrl, uid } = req.body;
  if (!email) {
    return res.status(400).json({ error: "Google email is required." });
  }
  try {
    const result = authService.authenticateWithGoogle(email, displayName, photoUrl, uid);
    res.json({ success: true, user: result.user, token: result.token });
  } catch (err: any) {
    res.status(400).json({ error: err.message });
  }
});

app.post("/api/auth/verify-caller", (req: Request, res: Response) => {
  const { packageName, certFingerprint } = req.body;
  if (!packageName || !certFingerprint) {
    return res.status(400).json({ error: "packageName and certFingerprint are required." });
  }
  if (!authService.checkRateLimit(packageName)) {
    return res.status(429).json({ error: "Rate limit exceeded (5 requests/minute). Please throttle handoff requests." });
  }
  const verification = authService.verifyCaller(packageName, certFingerprint);
  res.json(verification);
});

app.post("/api/auth/issue-code", (req: Request, res: Response) => {
  const { userId, packageName, codeChallenge, codeChallengeMethod, scope } = req.body;
  if (!userId || !packageName || !codeChallenge) {
    return res.status(400).json({ error: "userId, packageName, and codeChallenge are required." });
  }
  try {
    const code = authService.issueAuthCode(userId, packageName, codeChallenge, codeChallengeMethod, scope);
    res.json({ success: true, code, expiresInSeconds: 60 });
  } catch (err: any) {
    res.status(400).json({ error: err.message });
  }
});

app.post("/api/auth/token", (req: Request, res: Response) => {
  const { code, codeVerifier, packageName } = req.body;
  if (!code || !codeVerifier || !packageName) {
    return res.status(400).json({ error: "code, codeVerifier, and packageName are required." });
  }
  try {
    const tokenResult = authService.exchangeAuthCode(code, codeVerifier, packageName);
    res.json({
      success: true,
      accessToken: tokenResult.accessToken,
      refreshToken: tokenResult.refreshToken,
      user: tokenResult.user,
      appName: tokenResult.appName
    });
  } catch (err: any) {
    res.status(400).json({ error: err.message });
  }
});

app.get("/api/auth/sessions/:userId", (req: Request, res: Response) => {
  const sessions = authService.getSessionsForUser(req.params.userId);
  res.json({ sessions });
});

app.post("/api/auth/revoke", (req: Request, res: Response) => {
  const { sessionId } = req.body;
  if (!sessionId) return res.status(400).json({ error: "sessionId is required." });
  const success = authService.revokeSession(sessionId);
  res.json({ success, message: success ? "Session revoked immediately across ecosystem." : "Session not found." });
});

app.post("/api/auth/revoke-app", (req: Request, res: Response) => {
  const { userId, appName } = req.body;
  if (!userId || !appName) return res.status(400).json({ error: "userId and appName are required." });
  const revokedCount = authService.revokeAllForApp(userId, appName);
  res.json({ success: true, revokedCount, message: `Revoked ${revokedCount} active sessions for ${appName}.` });
});

// ==========================================
// DEEP RESEARCH ENGINE ENDPOINTS
// ==========================================
app.post("/api/research/start", (req: Request, res: Response) => {
  const { query, userId } = req.body;
  if (!query || typeof query !== "string") {
    return res.status(400).json({ error: "Research query is required." });
  }
  const job = deepResearchManager.createJob(query.trim(), userId || "usr_guest");
  res.status(201).json({
    success: true,
    message: "NEXUS Deep research job initialized.",
    job
  });
});

app.get("/api/research/status/:jobId", (req: Request, res: Response) => {
  const job = deepResearchManager.getJob(req.params.jobId);
  if (!job) return res.status(404).json({ error: "Research job not found." });
  res.json({ job });
});

app.get("/api/research/user/:userId", (req: Request, res: Response) => {
  const jobs = deepResearchManager.getAllJobsForUser(req.params.userId);
  res.json({ jobs });
});

app.get("/api/research/export/:jobId", (req: Request, res: Response) => {
  const jobId = req.params.jobId;
  const job = deepResearchManager.getJob(jobId);
  if (!job) return res.status(404).json({ error: "Research job not found." });
  res.setHeader("Content-Disposition", `attachment; filename="mylab_research_${jobId}.json"`);
  res.json(job.myLabExportJson || { error: "Report not ready yet." });
});

// ==========================================
// DINO AI MODE (CONVERSATIONAL SEARCH + SSE STREAMING + ACCOUNT SYNC)
// ==========================================
app.post("/api/ai/chat", searchLimiter, requireApiKeyOrFirstParty, async (req: Request, res: Response) => {
  const query = typeof req.body?.query === "string" ? req.body.query.trim() : "";
  const sessionId = typeof req.body?.sessionId === "string" ? req.body.sessionId.trim() : `chat_${Date.now()}`;
  const userId = typeof req.body?.userId === "string" ? req.body.userId.trim() : "guest_user";
  const rawHist = Array.isArray(req.body?.history)
    ? req.body.history
    : Array.isArray(req.body?.messages)
    ? req.body.messages
    : [];
  const history: AiModeChatTurn[] = rawHist
    .filter((h: any) => h && (h.role === "user" || h.role === "assistant") && typeof h.content === "string")
    .map((h: any) => ({ role: h.role, content: h.content }));

  const userContext: DinoUserContext | undefined =
    req.body?.userContext && typeof req.body.userContext === "object"
      ? {
          displayName: typeof req.body.userContext.displayName === "string" ? req.body.userContext.displayName : undefined,
          claimedPersona: typeof req.body.userContext.claimedPersona === "string" ? req.body.userContext.claimedPersona : undefined,
          preferredLanguage: typeof req.body.userContext.preferredLanguage === "string" ? req.body.userContext.preferredLanguage : undefined
        }
      : undefined;

  if (!query) {
    return res.status(400).json({ error: "Field 'query' is required." });
  }

  try {
    const searchRes = await providerManager.searchWeb(query, 1, 6);
    const bodyTexts = await providerManager.enrichBodyTexts(searchRes.results);
    const aiRes = await generateAiModeResponse(query, history, searchRes.results, searchRes.knowledgePanel, {
      bodyTexts,
      products: searchRes.products,
      userContext
    });
    const now = Date.now();
    const userMsgId = `u_${now}`;
    const assistantMsgId = `a_${now + 1}`;

    if (userId && userId !== "guest_user") {
      sqliteIndex.upsertAiChatSessionWithMessages(userId, {
        id: sessionId,
        title: query.slice(0, 64),
        createdAt: now,
        updatedAt: now,
        messages: [
          { id: userMsgId, role: "user", content: query, createdAt: now },
          {
            id: assistantMsgId,
            role: "assistant",
            content: aiRes.answer,
            citations: aiRes.citations,
            followUpQuestions: aiRes.followUpQuestions,
            createdAt: now + 1
          }
        ]
      });
    }

    res.json({
      sessionId,
      messageId: assistantMsgId,
      answer: aiRes.answer,
      citations: aiRes.citations,
      followUpQuestions: aiRes.followUpQuestions
    });
  } catch (err: any) {
    res.status(500).json({ error: "Dino AI synthesis failed.", details: err.message });
  }
});

app.post("/api/ai/chat/stream", searchLimiter, requireApiKeyOrFirstParty, async (req: Request, res: Response) => {
  const query = typeof req.body?.query === "string" ? req.body.query.trim() : "";
  const sessionId = typeof req.body?.sessionId === "string" ? req.body.sessionId.trim() : `chat_${Date.now()}`;
  const userId = typeof req.body?.userId === "string" ? req.body.userId.trim() : "guest_user";
  const rawHist = Array.isArray(req.body?.history)
    ? req.body.history
    : Array.isArray(req.body?.messages)
    ? req.body.messages
    : [];
  const history: AiModeChatTurn[] = rawHist
    .filter((h: any) => h && (h.role === "user" || h.role === "assistant") && typeof h.content === "string")
    .map((h: any) => ({ role: h.role, content: h.content }));
  const userContext: DinoUserContext | undefined =
    req.body?.userContext && typeof req.body.userContext === "object"
      ? {
          displayName: typeof req.body.userContext.displayName === "string" ? req.body.userContext.displayName : undefined,
          claimedPersona: typeof req.body.userContext.claimedPersona === "string" ? req.body.userContext.claimedPersona : undefined,
          preferredLanguage: typeof req.body.userContext.preferredLanguage === "string" ? req.body.userContext.preferredLanguage : undefined
        }
      : undefined;

  if (!query) {
    return res.status(400).json({ error: "Field 'query' is required." });
  }

  res.setHeader("Content-Type", "text/event-stream; charset=utf-8");
  res.setHeader("Cache-Control", "no-cache, no-transform");
  res.setHeader("Connection", "keep-alive");
  res.flushHeaders?.();

  const sendEvent = (eventName: string, data: any) => {
    res.write(`event: ${eventName}\ndata: ${JSON.stringify(data)}\n\n`);
  };

  try {
    const searchRes = await providerManager.searchWeb(query, 1, 6);
    const bodyTexts = await providerManager.enrichBodyTexts(searchRes.results);
    const result = await streamAiModeResponse(
      query,
      history,
      searchRes.results,
      (delta) => {
        sendEvent("token", { delta });
      },
      searchRes.knowledgePanel,
      {
        bodyTexts,
        products: searchRes.products,
        userContext
      }
    );

    const now = Date.now();
    const userMsgId = `u_${now}`;
    const assistantMsgId = `a_${now + 1}`;
    if (userId && userId !== "guest_user") {
      sqliteIndex.upsertAiChatSessionWithMessages(userId, {
        id: sessionId,
        title: query.slice(0, 64),
        createdAt: now,
        updatedAt: now,
        messages: [
          { id: userMsgId, role: "user", content: query, createdAt: now },
          {
            id: assistantMsgId,
            role: "assistant",
            content: result.answer,
            citations: result.citations,
            followUpQuestions: result.followUpQuestions,
            createdAt: now + 1
          }
        ]
      });
    }

    sendEvent("done", {
      sessionId,
      messageId: assistantMsgId,
      answer: result.answer,
      citations: result.citations,
      followUps: result.followUpQuestions,
      followUpQuestions: result.followUpQuestions
    });
    res.end();
  } catch (err: any) {
    sendEvent("error", { error: err?.message || "Streaming error" });
    res.end();
  }
});

app.get("/api/ai/chats", (req: Request, res: Response) => {
  const userId = typeof req.query.userId === "string" ? req.query.userId.trim() : "";
  const q = typeof req.query.q === "string" ? req.query.q.trim() : "";
  if (!userId) return res.status(400).json({ error: "userId is required." });
  const sessions = sqliteIndex.listAiChatSessions(userId, q);
  res.json({ sessions });
});

app.post("/api/ai/chats/sync", (req: Request, res: Response) => {
  const userId = typeof req.body?.userId === "string" ? req.body.userId.trim() : "";
  const sessions = Array.isArray(req.body?.sessions) ? req.body.sessions : [];
  if (!userId || userId === "guest_user") {
    return res.status(400).json({ error: "Signed-in userId is required for account chat sync." });
  }
  for (const s of sessions) {
    if (s && typeof s.id === "string") {
      sqliteIndex.upsertAiChatSessionWithMessages(userId, s);
    }
  }
  const merged = sqliteIndex.listAiChatSessions(userId);
  res.json({ success: true, sessions: merged });
});

app.patch("/api/ai/chats/:sessionId", (req: Request, res: Response) => {
  const userId = typeof req.body?.userId === "string" ? req.body.userId.trim() : "";
  const title = typeof req.body?.title === "string" ? req.body.title.trim() : "";
  if (!userId || !title) return res.status(400).json({ error: "userId and title are required." });
  const updated = sqliteIndex.renameAiChatSession(userId, req.params.sessionId, title);
  res.json({ success: updated });
});

app.delete("/api/ai/chats/:sessionId", (req: Request, res: Response) => {
  const userId = typeof req.query.userId === "string"
    ? req.query.userId.trim()
    : typeof req.body?.userId === "string"
    ? req.body.userId.trim()
    : "";
  if (!userId) return res.status(400).json({ error: "userId is required." });
  const deleted = sqliteIndex.deleteAiChatSession(userId, req.params.sessionId);
  res.json({ success: deleted });
});

// Dino AI summarize/ask about ANY visited website inside NEXUS Browser
app.post("/api/ai/page-summary", searchLimiter, async (req: Request, res: Response) => {
  try {
    const url = typeof req.body?.url === "string" ? req.body.url.trim() : "";
    const title = typeof req.body?.title === "string" ? req.body.title : "";
    const textExcerpt = typeof req.body?.textExcerpt === "string" ? req.body.textExcerpt : "";
    const question = typeof req.body?.question === "string" ? req.body.question : "";
    if (!url) return res.status(400).json({ error: "url is required." });
    const summary = await summarizePageWithDinoAi({
      url,
      title,
      textExcerpt,
      question,
      userContext: req.body?.userContext
    });
    res.json({ success: true, summary });
  } catch (err: any) {
    res.status(500).json({ error: err?.message || "Failed to summarize page." });
  }
});

// ==========================================
// NEXUS PERSONA API (personality.shivonex.com / personality.civilx.com)
// ==========================================
app.get("/api/persona/list", (req: Request, res: Response) => {
  const q = typeof req.query.q === "string" ? req.query.q : "";
  const ownerUserId = typeof req.query.ownerUserId === "string" ? req.query.ownerUserId : "";
  const limit = Math.min(50, parseInt(req.query.limit as string, 10) || 25);
  res.json({ personas: personaService.listPersonas(q, limit, ownerUserId) });
});

app.get("/api/persona/match", async (req: Request, res: Response) => {
  const q = typeof req.query.q === "string" ? req.query.q : "";
  const person = q ? await personaService.matchKnowledgePanel(q) : null;
  res.json({ person });
});

app.get("/api/persona/:idOrSlug", (req: Request, res: Response) => {
  const person = personaService.getPersonaByIdOrSlug(req.params.idOrSlug);
  if (!person) return res.status(404).json({ error: "Persona not found." });
  const token = personaService.getVerificationToken(person.id);
  res.json({ person, verificationToken: token });
});

app.post("/api/persona/upload-photo", (req: Request, res: Response) => {
  try {
    const base64 = typeof req.body?.base64 === "string" ? req.body.base64 : "";
    const mimeType = typeof req.body?.mimeType === "string" ? req.body.mimeType : "image/jpeg";
    if (!base64) return res.status(400).json({ error: "base64 photo payload is required." });
    const saved = personaService.saveUploadedPhoto(base64, mimeType);
    res.status(201).json({ success: true, ...saved });
  } catch (err: any) {
    res.status(400).json({ error: err.message });
  }
});

const PERSONA_ADMIN_EMAIL = "swainom879@gmail.com";

app.post("/api/persona", (req: Request, res: Response) => {
  try {
    const body = req.body || {};
    const targetId = typeof body.id === "string" ? body.id.trim() : "";
    const targetSlug = typeof body.slug === "string" ? body.slug.trim() : "";
    const existing = targetId
      ? personaService.getPersonaByIdOrSlug(targetId)
      : targetSlug
      ? personaService.getPersonaByIdOrSlug(targetSlug)
      : null;
    if (existing) {
      const callerEmail = String(
        body.callerEmail || body.ownerEmail || req.headers["x-user-email"] || ""
      ).trim().toLowerCase();
      if (callerEmail !== PERSONA_ADMIN_EMAIL) {
        return res.status(403).json({
          error: "Only the NEXUS administrator (swainom879@gmail.com) can edit existing profiles. Please submit a Suggest Edit request."
        });
      }
    }
    const created = personaService.createOrUpdatePersona(body);
    const token = personaService.getVerificationToken(created.id);
    res.status(201).json({ success: true, person: created, verificationToken: token });
  } catch (err: any) {
    res.status(400).json({ error: err.message });
  }
});

app.post("/api/persona/ai-assist", async (req: Request, res: Response) => {
  try {
    const result = await assistPersonaWithDinoAi(req.body || {});
    res.json({ success: true, ...result });
  } catch (err: any) {
    res.status(500).json({ error: err?.message || "Dino AI bio assist failed." });
  }
});

app.post("/api/persona/verify-website", async (req: Request, res: Response) => {
  const personId = typeof req.body?.personId === "string" ? req.body.personId : "";
  const proofUrl = typeof req.body?.websiteUrl === "string"
    ? req.body.websiteUrl
    : typeof req.body?.proofUrl === "string"
    ? req.body.proofUrl
    : "";
  if (!personId) return res.status(400).json({ error: "personId is required." });
  const result = await personaService.verifyWebsiteProof(personId, proofUrl);
  res.json(result);
});

app.post("/api/persona/:id/verify-website", async (req: Request, res: Response) => {
  const proofUrl = typeof req.body?.websiteUrl === "string"
    ? req.body.websiteUrl
    : typeof req.body?.proofUrl === "string"
    ? req.body.proofUrl
    : "";
  const result = await personaService.verifyWebsiteProof(req.params.id, proofUrl);
  res.json(result);
});

app.post("/api/persona/report", (req: Request, res: Response) => {
  const { personId, reportType, type, reporterEmail, reason, details, proofUrl } = req.body || {};
  if (!personId || !reason) return res.status(400).json({ error: "personId and reason are required." });
  const rep = personaService.submitReport({
    personId,
    reportType: reportType || type || "ERROR",
    reporterEmail,
    reason,
    details,
    proofUrl
  });
  res.status(201).json({ success: true, report: rep });
});

app.post("/api/persona/:id/report", (req: Request, res: Response) => {
  const { reportType, type, reporterEmail, reason, details, proofUrl } = req.body || {};
  if (!reason) return res.status(400).json({ error: "Reason is required." });
  const rep = personaService.submitReport({
    personId: req.params.id,
    reportType: reportType || type || "ERROR",
    reporterEmail,
    reason,
    details,
    proofUrl
  });
  res.status(201).json({ success: true, report: rep });
});

app.get("/api/persona/:id/export", (req: Request, res: Response) => {
  const data = personaService.exportPersonaData(req.params.id);
  if (!data) return res.status(404).json({ error: "Persona not found." });
  res.json(data);
});

app.delete("/api/persona/:id", (req: Request, res: Response) => {
  const ownerEmail = String(
    typeof req.query.email === "string"
      ? req.query.email
      : req.body?.email || req.headers["x-user-email"] || ""
  ).trim().toLowerCase();
  if (ownerEmail !== PERSONA_ADMIN_EMAIL) {
    return res.status(403).json({ error: "Only the NEXUS administrator can delete profiles." });
  }
  const ownerUserId = typeof req.query.userId === "string" ? req.query.userId : req.body?.userId;
  const deleted = personaService.deletePersona(req.params.id, ownerEmail, ownerUserId);
  if (!deleted) return res.status(403).json({ error: "Not found or not authorized." });
  res.json({ success: true });
});

// ==========================================
// NEXUS CONSOLE API (console.shivonex.com / console.civilx.com)
// ==========================================
app.get("/api/console/sites", (req: Request, res: Response) => {
  const userId =
    typeof req.query.ownerUserId === "string"
      ? req.query.ownerUserId
      : typeof req.query.userId === "string"
      ? req.query.userId
      : undefined;
  const email =
    typeof req.query.ownerEmail === "string"
      ? req.query.ownerEmail
      : typeof req.query.email === "string"
      ? req.query.email
      : undefined;
  res.json({ sites: consoleService.listSites(userId, email) });
});

app.post("/api/console/sites", (req: Request, res: Response) => {
  try {
    const body = req.body || {};
    const rawSite = body.domain || body.siteUrl;
    const ownerUserId = body.ownerUserId || body.userId || "guest_user";
    const ownerEmail = body.ownerEmail || body.email || "guest@nexus.search";
    if (!rawSite) return res.status(400).json({ error: "domain or siteUrl is required." });
    const site = consoleService.addSite(ownerUserId, ownerEmail, rawSite);
    res.status(201).json({ success: true, site });
  } catch (err: any) {
    res.status(400).json({ error: err.message });
  }
});

app.post("/api/console/sites/verify", async (req: Request, res: Response) => {
  try {
    const siteId = typeof req.body?.siteId === "string" ? req.body.siteId : "";
    const method = (req.body?.method || "meta") as "meta" | "file" | "dns";
    if (!siteId) return res.status(400).json({ error: "siteId is required." });
    const result = await consoleService.verifySite(siteId, method);
    res.json(result);
  } catch (err: any) {
    res.status(400).json({ error: err.message });
  }
});

app.post("/api/console/sites/:id/verify", async (req: Request, res: Response) => {
  try {
    const method = (req.body?.method || "meta") as "meta" | "file" | "dns";
    const result = await consoleService.verifySite(req.params.id, method);
    res.json(result);
  } catch (err: any) {
    res.status(400).json({ error: err.message });
  }
});

app.get("/api/console/analytics", (req: Request, res: Response) => {
  const domain = typeof req.query.domain === "string" ? req.query.domain : "";
  const days = parseInt(req.query.days as string, 10) || 28;
  res.json(consoleService.getSiteAnalytics(domain, days));
});

app.post("/api/console/request-crawl", (req: Request, res: Response) => {
  try {
    const body = req.body || {};
    const domain = String(body.domain || "");
    const sitemapUrl = String(body.sitemapUrl || "").trim();
    const targetUrl = String(body.targetUrl || body.url || sitemapUrl || (domain ? `https://${domain}` : "")).trim();
    const requestType = body.requestType || (sitemapUrl && !body.url ? "sitemap" : "indexing");
    if (!targetUrl) return res.status(400).json({ error: "url or targetUrl is required." });
    const result = consoleService.submitSitemapOrCrawlRequest(domain, targetUrl, requestType);
    res.status(201).json({ success: true, ...result });
  } catch (err: any) {
    res.status(400).json({ error: err.message });
  }
});

app.post("/api/console/audit", async (req: Request, res: Response) => {
  try {
    const url = typeof req.body?.url === "string" ? req.body.url : "";
    if (!url) return res.status(400).json({ error: "url is required." });
    const audit = await consoleService.auditPage(url);
    res.json({ success: true, ...audit, audit });
  } catch (err: any) {
    res.status(400).json({ error: err.message });
  }
});

app.post("/api/console/ai-audit", async (req: Request, res: Response) => {
  try {
    const url = typeof req.body?.url === "string" ? req.body.url : "";
    if (!url) return res.status(400).json({ error: "url is required." });
    const audit = await consoleService.auditPage(url);
    const recommendations = await aiSeoAuditWithDinoAi(audit);
    res.json({ success: true, ...audit, audit, recommendations });
  } catch (err: any) {
    res.status(400).json({ error: err.message });
  }
});

app.get("/api/console/moderation", (_req: Request, res: Response) => {
  res.json(personaService.listPendingModeration());
});

app.post("/api/console/moderation/persona", (req: Request, res: Response) => {
  const personId = typeof req.body?.personId === "string" ? req.body.personId : "";
  if (!personId) return res.status(400).json({ error: "personId is required." });
  const rawAction = String(req.body?.action || "APPROVE").toUpperCase();
  const action = rawAction === "REJECT" || rawAction === "REJECTED" ? "REJECT" : "APPROVE";
  const note = typeof req.body?.note === "string" ? req.body.note : "";
  res.json(personaService.moderatePersona(personId, action, note));
});

app.post("/api/console/moderation/persona/:id", (req: Request, res: Response) => {
  const rawAction = String(req.body?.action || "APPROVE").toUpperCase();
  const action = rawAction === "REJECT" || rawAction === "REJECTED" ? "REJECT" : "APPROVE";
  const note = typeof req.body?.note === "string" ? req.body.note : "";
  res.json(personaService.moderatePersona(req.params.id, action, note));
});

app.post("/api/console/moderation/report/:id", (req: Request, res: Response) => {
  const rawAction = String(req.body?.action || "APPROVE").toUpperCase();
  const action = rawAction === "REJECT" || rawAction === "REJECTED" ? "REJECT" : "APPROVE";
  const note = typeof req.body?.note === "string" ? req.body.note : "";
  const ok = personaService.moderateReport(req.params.id, action, note);
  res.json({ success: ok });
});

app.get("/api/trends", (_req: Request, res: Response) => {
  res.json(consoleService.getPublicTrends());
});

app.get("/api/console/docs", (_req: Request, res: Response) => {
  res.json(consoleService.getDeveloperDocs());
});

// ==========================================
// START SERVER
// ==========================================
if (require.main === module) {
  app.listen(PORT, () => {
    console.log(`[NEXUS] Search, SQLite FTS5, Dino AI, Persona & Console Server online on port ${PORT}`);
  });
}

export default app;
