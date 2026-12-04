import { UnifiedSearchResponse } from "../providers";

function escapeHtml(str: string): string {
  return String(str || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function formatBreadcrumb(rawUrl: string, domain: string): string {
  try {
    const u = new URL(rawUrl);
    const parts = u.pathname.split("/").filter(Boolean).slice(0, 2);
    return parts.length > 0 ? `${u.protocol}//${u.host} › ${parts.join(" › ")}` : `${u.protocol}//${u.host}`;
  } catch {
    return `https://${domain}`;
  }
}

const SHARED_GLASS_CSS = `
:root {
  color-scheme: light;
  --bg-top: #ffffff;
  --bg-bottom: #f7f8fa;
  --glass-bg: rgba(255, 255, 255, 0.68);
  --glass-elevated: rgba(255, 255, 255, 0.84);
  --glass-border-top: rgba(255, 255, 255, 0.96);
  --glass-hairline: rgba(15, 23, 42, 0.08);
  --ink: #0f172a;
  --muted: #475569;
  --subtle: #64748b;
  --ios-blue: #007aff;
  --link-blue: #1a0dab;
}
* { box-sizing: border-box; }
body {
  margin: 0;
  min-height: 100vh;
  font-family: -apple-system, BlinkMacSystemFont, "SF Pro Text", "SF Pro Display", "Segoe UI", Roboto, sans-serif;
  color: var(--ink);
  background: linear-gradient(180deg, var(--bg-top) 0%, var(--bg-bottom) 100%);
  -webkit-font-smoothing: antialiased;
}
.glass {
  background: var(--glass-bg);
  backdrop-filter: blur(28px) saturate(180%);
  -webkit-backdrop-filter: blur(28px) saturate(180%);
  border: 1px solid var(--glass-hairline);
  border-top-color: var(--glass-border-top);
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.06), inset 0 1px 0 rgba(255, 255, 255, 0.95);
}
.glass-elevated {
  background: var(--glass-elevated);
  backdrop-filter: blur(30px) saturate(190%);
  -webkit-backdrop-filter: blur(30px) saturate(190%);
  border: 1px solid rgba(15, 23, 42, 0.09);
  border-top-color: rgba(255, 255, 255, 1);
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.08), inset 0 1px 0 rgba(255, 255, 255, 1);
}
.search-shell { position: relative; width: 100%; max-width: 680px; }
.search-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 7px 8px 7px 18px;
  border-radius: 999px;
}
.search-bar input {
  flex: 1;
  border: none;
  outline: none;
  background: transparent;
  font-size: 16px;
  color: var(--ink);
}
.search-btn {
  border: none;
  cursor: pointer;
  border-radius: 999px;
  padding: 10px 20px;
  font-weight: 600;
  font-size: 14px;
  color: #fff;
  background: var(--ios-blue);
  box-shadow: 0 4px 12px rgba(0, 122, 255, 0.25);
}
.suggest-box {
  position: absolute;
  top: calc(100% + 8px);
  left: 0;
  right: 0;
  border-radius: 22px;
  overflow: hidden;
  display: none;
  z-index: 40;
}
.suggest-item {
  display: block;
  width: 100%;
  text-align: left;
  padding: 11px 18px;
  background: transparent;
  border: none;
  border-bottom: 1px solid rgba(15, 23, 42, 0.06);
  font-size: 14px;
  color: var(--ink);
  cursor: pointer;
}
.suggest-item:last-child { border-bottom: none; }
.suggest-item:hover { background: rgba(0, 122, 255, 0.07); }
a { color: var(--ios-blue); text-decoration: none; }
a:hover { text-decoration: underline; }
`;

const SUGGEST_SCRIPT = `
<script>
(function() {
  var inp = document.getElementById('q');
  var box = document.getElementById('suggestBox');
  if (!inp || !box) return;
  var timer = null;
  inp.addEventListener('input', function() {
    clearTimeout(timer);
    var v = inp.value.trim();
    if (!v) { box.style.display = 'none'; box.innerHTML = ''; return; }
    timer = setTimeout(function() {
      fetch('/suggest?q=' + encodeURIComponent(v))
        .then(function(r) { return r.json(); })
        .then(function(data) {
          var list = (data && data.suggestions) || [];
          if (!list.length) { box.style.display = 'none'; return; }
          box.innerHTML = list.map(function(s) {
            return '<button type="button" class="suggest-item">' + s.replace(/</g, '&lt;') + '</button>';
          }).join('');
          box.style.display = 'block';
          box.querySelectorAll('.suggest-item').forEach(function(btn) {
            btn.addEventListener('click', function() {
              inp.value = btn.textContent;
              inp.form.submit();
            });
          });
        }).catch(function(){});
    }, 150);
  });
  document.addEventListener('click', function(e) {
    if (!box.contains(e.target) && e.target !== inp) box.style.display = 'none';
  });
})();
</script>
`;

export function renderStartPageHtml(origin: string): string {
  const safeOrigin = escapeHtml(origin);
  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, viewport-fit=cover" />
  <title>NEXUS Search</title>
  <link rel="icon" type="image/png" href="/favicon.png" />
  <link rel="search" type="application/opensearchdescription+xml" title="NEXUS" href="/opensearch.xml" />
  <style>${SHARED_GLASS_CSS}
    .center-stage {
      min-height: 100vh;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      padding: calc(env(safe-area-inset-top, 16px) + 24px) 20px 40px;
    }
    .logo-tile {
      width: 92px; height: 92px; border-radius: 26px;
      display: flex; align-items: center; justify-content: center; padding: 14px;
      margin-bottom: 14px;
    }
    .logo-tile img { width: 100%; height: 100%; object-fit: contain; }
    .brand { font-size: 38px; font-weight: 800; letter-spacing: -1px; margin: 0 0 6px; }
    .tag { color: var(--muted); font-size: 15px; margin: 0 0 26px; }
    .tiles {
      display: grid; grid-template-columns: repeat(4, minmax(72px, 1fr)); gap: 12px;
      width: 100%; max-width: 680px; margin-top: 24px;
    }
    .tile {
      border-radius: 20px; padding: 14px 10px; text-align: center; font-size: 13px;
      font-weight: 600; color: var(--ink); display: block;
    }
    .tile:hover { text-decoration: none; transform: translateY(-1px); }
    .browser-box {
      width: 100%; max-width: 680px; margin-top: 22px; border-radius: 22px; padding: 16px 20px;
      font-size: 13px; color: var(--muted);
    }
    code { background: rgba(15, 23, 42, 0.05); padding: 3px 7px; border-radius: 8px; color: var(--ink); }
    @media (max-width: 560px) { .tiles { grid-template-columns: repeat(2, 1fr); } }
  </style>
</head>
<body>
  <main class="center-stage">
    <div class="glass-elevated logo-tile">
      <img src="/nexus-logo.png" alt="NEXUS" />
    </div>
    <h1 class="brand">NEXUS</h1>
    <p class="tag">Search Beyond Limits</p>

    <div class="search-shell">
      <form action="/search" method="GET" class="glass-elevated search-bar">
        <input id="q" name="q" type="search" placeholder="Search NEXUS or enter website..." autocomplete="off" autofocus required />
        <button type="submit" class="search-btn">Search</button>
      </form>
      <div id="suggestBox" class="glass-elevated suggest-box"></div>
    </div>

    <section class="tiles">
      <a class="glass tile" href="/search?q=python">Python</a>
      <a class="glass tile" href="/search?q=instagram">Instagram</a>
      <a class="glass tile" href="/search?q=github">GitHub</a>
      <a class="glass tile" href="/search?q=youtube">YouTube</a>
    </section>

    <section class="glass browser-box">
      <strong style="color: var(--ink);">Set NEXUS as your browser search engine:</strong>
      Add <code>${safeOrigin}/search?q=%s</code> in Chrome / Edge / Brave or auto-discover OpenSearch via <code>${safeOrigin}/opensearch.xml</code>.
    </section>
  </main>
  ${SUGGEST_SCRIPT}
</body>
</html>`;
}

export function renderResultsPageHtml(
  _origin: string,
  query: string,
  category: string,
  page: number,
  response: UnifiedSearchResponse
): string {
  const safeQ = escapeHtml(query);
  const categories = ["All", "Images", "News", "Videos"];

  const tabsHtml = categories
    .map((cat) => {
      const active = cat === category;
      const cls = active ? "tab active" : "tab";
      return `<a class="${cls}" href="/search?q=${encodeURIComponent(query)}&category=${encodeURIComponent(cat)}">${escapeHtml(cat)}</a>`;
    })
    .join("");

  const productsHtml =
    response.products && response.products.length > 0 && category === "All"
      ? `<section class="glass-elevated card">
          <div class="ai-badge" style="color:var(--ink);margin-bottom:10px;">Products</div>
          <div style="display:flex;gap:10px;overflow-x:auto;padding-bottom:4px;">
            ${response.products
              .map(
                (p) => `<a href="${escapeHtml(p.productUrl)}" target="_blank" rel="noopener noreferrer" style="min-width:155px;max-width:165px;border:1px solid rgba(15,23,42,0.08);border-radius:16px;padding:10px;background:#fff;display:flex;flex-direction:column;gap:6px;text-decoration:none;color:var(--ink);">
                  <img src="${escapeHtml(p.imageUrl)}" alt="${escapeHtml(p.title)}" style="width:100%;height:110px;object-fit:contain;border-radius:10px;background:#f8fafc;" loading="lazy" />
                  <div style="font-size:12px;font-weight:600;color:var(--link-blue);line-height:1.3;height:32px;overflow:hidden;">${escapeHtml(p.title)}</div>
                  <div style="font-size:15px;font-weight:800;">${escapeHtml(p.priceText)}</div>
                  <div style="font-size:11px;color:var(--muted);">${escapeHtml(p.storeName)}</div>
                  <div style="font-size:12px;color:var(--ios-blue);font-weight:600;margin-top:auto;">Shop now</div>
                </a>`
              )
              .join("")}
          </div>
        </section>`
      : "";

  const kp = response.knowledgePanel;
  const kpHtml =
    kp && category === "All"
      ? `<section class="glass-elevated card">
          <div style="display:flex;align-items:center;justify-content:space-between;gap:10px;">
            <div>
              <div style="font-size:22px;font-weight:800;">${escapeHtml(kp.fullName)} ${kp.verified ? "✓" : ""}</div>
              <div style="font-size:13px;color:var(--muted);">${escapeHtml(kp.subtitle)}</div>
            </div>
            <span style="font-size:11px;font-weight:700;padding:4px 10px;border-radius:999px;background:rgba(0,122,255,0.08);color:var(--ios-blue);">${escapeHtml(kp.category)}</span>
          </div>
          ${kp.photos?.length ? `<div style="display:flex;gap:8px;overflow-x:auto;margin-top:12px;">${kp.photos.map((ph) => `<div style="position:relative;flex-shrink:0;"><img src="${escapeHtml(ph.url)}" style="width:190px;height:180px;object-fit:cover;border-radius:16px;" loading="lazy"/><div style="position:absolute;left:8px;bottom:8px;background:rgba(15,23,42,0.7);color:#fff;font-size:10px;padding:2px 7px;border-radius:6px;">${escapeHtml(ph.credit || ph.license)}</div></div>`).join("")}</div>` : ""}
          <p style="margin:12px 0 6px;font-size:14px;line-height:1.5;">${escapeHtml(kp.bio)} <a href="${escapeHtml(kp.sourceUrl)}" target="_blank" rel="noopener noreferrer">${escapeHtml(kp.sourceLabel)}</a></p>
        </section>`
      : "";

  const aiHtml =
    response.aiSummary && category !== "Images"
      ? `<section class="glass-elevated card ai-card">
          <div class="ai-badge">Dino AI Overview</div>
          <p style="margin: 8px 0 0; line-height: 1.55; white-space: pre-line; font-size: 14px;">${escapeHtml(response.aiSummary)}</p>
        </section>`
      : "";

  let resultsHtml = "";
  if (response.results.length === 0) {
    resultsHtml = `<section class="glass card"><p style="margin:0;color:var(--muted);">No results matched "${safeQ}".</p></section>`;
  } else if (category === "Images") {
    const imgs = response.results
      .filter((r) => r.imageUrl || r.thumbnailUrl)
      .map(
        (item) =>
          `<a class="img-tile" href="${escapeHtml(item.imageUrl || item.url)}" target="_blank" rel="noopener noreferrer" title="${escapeHtml(item.title)}">
             <img src="${escapeHtml(item.thumbnailUrl || item.imageUrl || "")}" alt="${escapeHtml(item.altText || item.title)}" loading="lazy" />
           </a>`
      )
      .join("");
    resultsHtml = `<div class="img-grid">${imgs}</div>`;
  } else if (category === "Videos") {
    resultsHtml = response.results
      .map(
        (item) => `<article class="glass video-card">
          <a href="${escapeHtml(item.url)}" target="_blank" rel="noopener noreferrer" class="video-thumb-wrap">
            <img src="${escapeHtml(item.thumbnailUrl || item.imageUrl || "")}" alt="${escapeHtml(item.title)}" loading="lazy" />
            ${item.duration ? `<span class="dur-pill">${escapeHtml(item.duration)}</span>` : ""}
          </a>
          <div class="video-body">
            <a class="result-title" href="${escapeHtml(item.url)}" target="_blank" rel="noopener noreferrer">${escapeHtml(item.title)}</a>
            <div class="video-meta">${escapeHtml(item.channel || item.domain)}${item.publishedAt ? " • " + escapeHtml(item.publishedAt) : ""}</div>
          </div>
        </article>`
      )
      .join("");
  } else if (category === "News") {
    resultsHtml = response.results
      .map((item) => {
        const favicon = item.faviconUrl || `https://www.google.com/s2/favicons?domain=${encodeURIComponent(item.domain)}&sz=64`;
        const thumb = item.thumbnailUrl || item.imageUrl;
        return `<article class="glass card">
          <div class="news-row">
            <div style="flex:1;min-width:0;">
              <div class="site-head">
                <img class="favicon" src="${escapeHtml(favicon)}" alt="" />
                <span class="site-name">${escapeHtml(item.publisher || item.domain)}</span>
                ${item.publishedAt ? `<span class="time-dot">• ${escapeHtml(item.publishedAt)}</span>` : ""}
              </div>
              <a class="result-title" href="${escapeHtml(item.url)}" target="_blank" rel="noopener noreferrer">${escapeHtml(item.title)}</a>
              <p class="snippet">${escapeHtml(item.snippet)}</p>
            </div>
            ${thumb ? `<img class="right-thumb" src="${escapeHtml(thumb)}" alt="" loading="lazy" />` : ""}
          </div>
        </article>`;
      })
      .join("");
  } else {
    resultsHtml = response.results
      .map((item, idx) => {
        const favicon = item.faviconUrl || `https://www.google.com/s2/favicons?domain=${encodeURIComponent(item.domain)}&sz=64`;
        const sitelinksHtml =
          item.sitelinks && item.sitelinks.length > 0
            ? `<div class="sitelinks">${item.sitelinks
                .map((sl) => `<a class="sitelink-chip" href="${escapeHtml(sl.url)}" target="_blank" rel="noopener noreferrer">${escapeHtml(sl.title)}</a>`)
                .join("")}</div>`
            : "";
        const thumb = item.thumbnailUrl || item.imageUrl;
        return `<article class="${idx === 0 && item.isNavigational ? "glass-elevated card" : "glass card"}">
          <div class="site-head">
            <img class="favicon" src="${escapeHtml(favicon)}" alt="" />
            <div style="min-width:0;">
              <div class="site-name">${escapeHtml(item.source || item.domain)}</div>
              <div class="result-url">${escapeHtml(formatBreadcrumb(item.url, item.domain))}</div>
            </div>
          </div>
          <div class="news-row">
            <div style="flex:1;min-width:0;">
              <a class="result-title" href="${escapeHtml(item.url)}" target="_blank" rel="noopener noreferrer">${escapeHtml(item.title)}</a>
              <p class="snippet">${escapeHtml(item.snippet)}</p>
            </div>
            ${thumb ? `<img class="right-thumb" src="${escapeHtml(thumb)}" alt="" loading="lazy" />` : ""}
          </div>
          ${sitelinksHtml}
        </article>`;
      })
      .join("");
  }

  const relatedHtml =
    response.relatedQueries && response.relatedQueries.length > 0 && category === "All"
      ? `<section class="glass card">
          <div class="related-title">People also search for</div>
          <div class="related-grid">${response.relatedQueries
            .map((rq) => `<a class="related-chip" href="/search?q=${encodeURIComponent(rq)}">${escapeHtml(rq)}</a>`)
            .join("")}</div>
        </section>`
      : "";

  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, viewport-fit=cover" />
  <title>${safeQ} - NEXUS</title>
  <link rel="icon" type="image/png" href="/favicon.png" />
  <link rel="search" type="application/opensearchdescription+xml" title="NEXUS" href="/opensearch.xml" />
  <style>${SHARED_GLASS_CSS}
    .topbar {
      position: sticky; top: 0; z-index: 30;
      padding: calc(env(safe-area-inset-top, 12px) + 10px) 16px 12px;
      background: rgba(255, 255, 255, 0.78);
      backdrop-filter: blur(28px) saturate(180%);
      -webkit-backdrop-filter: blur(28px) saturate(180%);
      border-bottom: 1px solid rgba(15, 23, 42, 0.08);
    }
    .topbar-inner { max-width: 820px; margin: 0 auto; display: flex; align-items: center; gap: 14px; }
    .brand-pill {
      display: flex; align-items: center; gap: 8px; font-weight: 800; color: var(--ink);
      padding: 6px 12px; border-radius: 999px; flex-shrink: 0;
    }
    .brand-pill img { width: 22px; height: 22px; }
    .tabs-pill {
      max-width: 820px; margin: 10px auto 0; display: inline-flex; gap: 4px;
      padding: 4px; border-radius: 999px;
    }
    .tab {
      padding: 7px 15px; border-radius: 999px; font-size: 13px; font-weight: 600;
      color: var(--muted); transition: all 0.2s;
    }
    .tab:hover { text-decoration: none; color: var(--ink); }
    .tab.active {
      background: #ffffff; color: var(--ios-blue);
      box-shadow: 0 3px 10px rgba(15, 23, 42, 0.09);
    }
    .container { max-width: 820px; margin: 16px auto 52px; padding: 0 16px; display: flex; flex-direction: column; gap: 12px; }
    .card { border-radius: 22px; padding: 16px 18px; }
    .ai-badge { font-size: 13px; font-weight: 700; color: var(--ios-blue); }
    .site-head { display: flex; align-items: center; gap: 10px; margin-bottom: 6px; }
    .favicon { width: 26px; height: 26px; border-radius: 50%; background: #f1f5f9; object-fit: cover; border: 1px solid rgba(15,23,42,0.06); }
    .site-name { font-size: 13px; font-weight: 600; color: var(--ink); }
    .result-url { font-size: 12px; color: var(--subtle); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .time-dot { font-size: 12px; color: var(--subtle); }
    .result-title { display: block; font-size: 18px; font-weight: 600; color: var(--link-blue); line-height: 1.32; }
    .snippet { margin: 5px 0 0; font-size: 14px; color: var(--muted); line-height: 1.5; }
    .news-row { display: flex; align-items: flex-start; gap: 14px; }
    .right-thumb { width: 84px; height: 84px; border-radius: 14px; object-fit: cover; flex-shrink: 0; background: #f1f5f9; }
    .sitelinks { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; margin-top: 12px; }
    .sitelink-chip {
      padding: 8px 12px; border-radius: 12px; font-size: 13px; font-weight: 600;
      background: rgba(0, 122, 255, 0.07); color: var(--ios-blue);
    }
    .img-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 10px; }
    .img-tile { display: block; aspect-ratio: 1 / 1; border-radius: 16px; overflow: hidden; background: #f1f5f9; }
    .img-tile img { width: 100%; height: 100%; object-fit: cover; display: block; }
    .video-card { border-radius: 22px; overflow: hidden; }
    .video-thumb-wrap { position: relative; display: block; aspect-ratio: 16/9; background: #0f172a; }
    .video-thumb-wrap img { width: 100%; height: 100%; object-fit: cover; display: block; }
    .dur-pill {
      position: absolute; right: 10px; bottom: 10px; background: rgba(15,23,42,0.78); color: #fff;
      font-size: 12px; font-weight: 600; padding: 3px 8px; border-radius: 8px;
    }
    .video-body { padding: 14px 16px; }
    .video-meta { font-size: 13px; color: var(--muted); margin-top: 6px; }
    .related-title { font-size: 14px; font-weight: 700; margin-bottom: 10px; color: var(--ink); }
    .related-grid { display: flex; flex-wrap: wrap; gap: 8px; }
    .related-chip {
      padding: 8px 14px; border-radius: 999px; font-size: 13px; font-weight: 500;
      background: rgba(15, 23, 42, 0.04); color: var(--ink);
    }
    .pager { display: flex; justify-content: center; gap: 12px; margin-top: 6px; }
    .pager a { padding: 10px 18px; border-radius: 999px; font-weight: 600; font-size: 13px; }
  </style>
</head>
<body>
  <header class="topbar">
    <div class="topbar-inner">
      <a class="glass brand-pill" href="/">
        <img src="/nexus-logo.png" alt="NEXUS" />
        <span>NEXUS</span>
      </a>
      <div class="search-shell">
        <form action="/search" method="GET" class="glass-elevated search-bar">
          <input id="q" name="q" type="search" value="${safeQ}" autocomplete="off" required />
          <input type="hidden" name="category" value="${escapeHtml(category)}" />
          <button type="submit" class="search-btn">Search</button>
        </form>
        <div id="suggestBox" class="glass-elevated suggest-box"></div>
      </div>
    </div>
    <div style="max-width:820px;margin:0 auto;">
      <nav class="glass tabs-pill">${tabsHtml}</nav>
    </div>
  </header>

  <main class="container">
    ${productsHtml}
    ${kpHtml}
    ${aiHtml}
    ${resultsHtml}
    ${relatedHtml}
    <nav class="pager">
      ${page > 1 ? `<a class="glass" href="/search?q=${encodeURIComponent(query)}&category=${encodeURIComponent(category)}&page=${page - 1}">Previous</a>` : ""}
      ${response.hasMore ? `<a class="glass" href="/search?q=${encodeURIComponent(query)}&category=${encodeURIComponent(category)}&page=${page + 1}">Next Page</a>` : ""}
    </nav>
  </main>
  ${SUGGEST_SCRIPT}
</body>
</html>`;
}
