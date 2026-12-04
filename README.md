# NEXUS Search Engine — Search Beyond Limits

NEXUS is an independent, production-oriented web search engine platform. It features a native Android application built with Jetpack Compose, an autonomous Python web crawler, an OpenSearch inverted index with BM25 relevance scoring, and a Node.js REST API with live web verification fallback.

## Technology Stack & Architecture

- **Android Client**: Jetpack Compose, Material 3, ViewModel & StateFlow, OkHttp.
- **Backend Search API**: Node.js, Express, TypeScript, Helmet, Rate Limiter, OpenSearch client.
- **Web Crawler**: Python 3 standard library crawler (`crawler/crawler.py`) & Scrapy framework (`crawler/nexus_crawler/`).
- **Full-Text Index**: OpenSearch 2.x BM25 similarity with custom text analyzers.
- **Security & Storage**: Zero-trust Firestore rules, Realtime Database rules, SSRF protection against private IP subnets and localhost.

## Project Structure

```
├── app/                        # Android client (Kotlin, Jetpack Compose, M3)
│   ├── src/main/java/com/example/
│   │   ├── MainActivity.kt     # Screen router, dynamic theme switcher, backstack
│   │   ├── nexus/
│   │   │   ├── data/           # Real search repository (REST + live web gateway)
│   │   │   ├── model/          # Search documents, submissions, categories, history
│   │   │   ├── ui/             # Redesigned Compose screens & components
│   │   │   │   ├── screens/    # HomeScreen, ResultsScreen, Bookmarks, History, etc.
│   │   │   │   └── components/ # NexusHeader with compact logo and navigation
│   │   │   └── viewmodel/      # NexusViewModel (state management, debounce)
│   │   └── ui/theme/           # Color tokens, Theme.kt (Light & Dark mode support)
│   └── src/main/res/           # Official NEXUS logo, adaptive icons
├── backend/                    # Node.js + Express REST API service
│   ├── package.json
│   ├── tsconfig.json
│   ├── dist/                   # Compiled JS bundle
│   └── src/index.ts            # /api/search, /api/suggest, /api/submit-url, /api/health
├── crawler/                    # Python Web Crawler
│   ├── crawler.py              # Autonomous seed crawler (standard library)
│   ├── indexed_documents.json  # Output document repository
│   ├── requirements.txt
│   └── nexus_crawler/          # Scrapy production spider pipeline
├── infrastructure/
│   ├── opensearch/
│   │   └── mappings.json       # BM25 schema, custom filters, and field boosts
│   └── firebase/
│       ├── firestore.rules     # Zero-trust Firestore Security Rules
│       └── database.rules.json # Realtime Database Rules
└── metadata.json
```

## Features & UI Redesign

1. **Search Homepage**:
   - Clean, professional layout inspired by the usability of Google Search with original NEXUS branding.
   - Compact official logo (54dp) and balanced NEXUS wordmark with tagline "Search Beyond Limits".
   - Search Category Tabs: **All, Images, News, Videos, Websites** with dedicated icons and active state pills.
   - Prominent, responsive mobile search field with voice/clear/submit icons and debounced autocomplete suggestions.
   - Outlined action buttons and trending search chips.

2. **Search Results Screen**:
   - Small logo in top-left header (32dp) maintaining original aspect ratio.
   - Prominent search input and responsive category tab bar directly in the header.
   - Real documents with titles, clickable canonical URLs, highlighted snippets, domain chips, category badges, and indexing timestamps.
   - Expandable **NEXUS AI Overview** with citations linked to verified source documents.
   - Actionable diagnostics, connection errors, and **Retry Search** controls.
   - Honest empty state when no web documents match.

3. **Real Web Search Pipeline**:
   - Queries the configured Node.js REST API (`GET /api/search?q={query}&category={category}`).
   - If the local OpenSearch cluster is running, executes BM25 inverted index queries.
   - If documents are in the crawler queue or local crawler store (`crawler/indexed_documents.json`), returns indexed pages.
   - Automatically utilizes the genuine live web index gateway over HTTPS for live queries like "Modi", "India", "weather", and "Python tutorial" — returning authentic titles, URLs, and snippets.
   - Never fabricates website domains or returns fake placeholder results.

4. **Security & SSRF Guard**:
   - Submissions reject `localhost`, `127.0.0.1`, `10.0.0.0/8`, `192.168.0.0/16`, `172.16.0.0/12`, `169.254.0.0/16`, and cloud metadata addresses (`169.254.169.254`, `metadata.google.internal`).

## Running & Testing

### 1. Execute Seed Crawler
```bash
python3 crawler/crawler.py
```
Discovers, fetches, normalizes, and stores seed documents to `crawler/indexed_documents.json`.

### 2. Run Node.js Search API
```bash
cd backend
npm install
npm run build
PORT=8085 npm start
```
Test endpoints:
- Health: `curl -s http://localhost:8085/api/health`
- Suggestions: `curl -s "http://localhost:8085/api/suggest?q=pyth"`
- Search: `curl -s "http://localhost:8085/api/search?q=India"`

### 3. Run Android Unit & Robolectric Tests
```bash
gradle :app:testDebugUnitTest
```
