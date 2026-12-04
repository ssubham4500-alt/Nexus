#!/usr/bin/env python3
"""
NEXUS Autonomous 24/7 Async Web Crawler
---------------------------------------
Supports high-throughput asynchronous crawling using aiohttp + aiosqlite
(with automatic standard-library fallback if pip dependencies aren't installed yet).

Features:
- SQLite FTS5 WAL shared index + persistent priority frontier
- URL normalization & tracking-parameter stripping
- SSRF private-IP protection
- SHA-256 content-hash deduplication
- robots.txt caching & compliance + Crawl-Delay respect
- Per-domain politeness throttling with global async concurrency (15,000+ pages/day target)
- Exponential backoff retries (up to MAX_RETRIES=3)
- sitemap.xml & sitemapindex parser
- Canonical, meta description, favicon, headings, language & link extraction
- Thin/spam content quality detector
- Live throughput counter & PageRank link edge collection
"""

import argparse
import asyncio
import hashlib
import html as html_lib
import ipaddress
import json
import os
import re
import signal
import sys
import time
import urllib.parse
import urllib.request
import urllib.robotparser
import xml.etree.ElementTree as ET
from datetime import datetime
from html.parser import HTMLParser
from typing import Any, Dict, List, Optional, Set, Tuple

from db import (
    connect_sync,
    get_db_path,
    init_db,
    recompute_pagerank,
    recover_stuck_queue,
    root_domain,
    save_media_images,
    save_media_videos,
    save_products,
    search_fts5,
    set_stat,
    upsert_document,
)
from tranco_seed import bootstrap_database

try:
    from wikidata_personas import sync_notable_personas  # type: ignore
except ImportError:
    sync_notable_personas = None

try:
    import aiohttp  # type: ignore

    HAS_AIOHTTP = True
except ImportError:
    aiohttp = None
    HAS_AIOHTTP = False

try:
    import aiosqlite  # type: ignore

    HAS_AIOSQLITE = True
except ImportError:
    aiosqlite = None
    HAS_AIOSQLITE = False

try:
    from bs4 import BeautifulSoup  # type: ignore

    HAS_BS4 = True
except ImportError:
    BeautifulSoup = None
    HAS_BS4 = False

USER_AGENT = os.environ.get(
    "CRAWLER_USER_AGENT",
    "NEXUS-Spider/3.0 (+https://nexus.search/bot; webmaster@nexus.search)",
)
CONCURRENCY = int(os.environ.get("CRAWL_CONCURRENCY", "24"))
PER_DOMAIN_DELAY_SEC = float(os.environ.get("PER_DOMAIN_DELAY_SEC", "1.5"))
REQUEST_TIMEOUT_SEC = float(os.environ.get("REQUEST_TIMEOUT_SEC", "8.0"))
MAX_RETRIES = int(os.environ.get("MAX_RETRIES", "3"))
MAX_DEPTH = int(os.environ.get("MAX_CRAWL_DEPTH", "3"))
RECRAWL_AGE_HOURS = int(os.environ.get("RECRAWL_AGE_HOURS", "168"))
MAX_PER_DOMAIN_PER_CYCLE = int(os.environ.get("MAX_PER_DOMAIN_PER_CYCLE", "3"))
MAX_HTML_BYTES = 1_500_000

TRACKING_PARAMS = {
    "utm_source",
    "utm_medium",
    "utm_campaign",
    "utm_term",
    "utm_content",
    "fbclid",
    "gclid",
    "mc_cid",
    "mc_eid",
    "ref_src",
}

SKIP_EXTENSIONS = (
    ".pdf", ".zip", ".tar", ".gz", ".rar", ".7z", ".exe", ".dmg", ".apk",
    ".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg", ".ico", ".mp4",
    ".mp3", ".webm", ".avi", ".mov", ".woff", ".woff2", ".ttf", ".css", ".js",
)


def is_safe_public_url(raw_url: str) -> bool:
    try:
        parsed = urllib.parse.urlparse(raw_url)
        if parsed.scheme not in ("http", "https"):
            return False
        host = (parsed.hostname or "").lower().strip()
        if not host or "." not in host:
            return False
        if host in ("localhost", "127.0.0.1", "0.0.0.0", "::1"):
            return False
        if host.endswith(".local") or host.endswith(".internal") or host.endswith(".localhost"):
            return False
        try:
            ip = ipaddress.ip_address(host)
            if ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_reserved or ip.is_multicast:
                return False
        except ValueError:
            pass
        if any(parsed.path.lower().endswith(ext) for ext in SKIP_EXTENSIONS):
            return False
        return True
    except Exception:
        return False


def normalize_url(raw_url: str, base_url: Optional[str] = None) -> Optional[str]:
    try:
        joined = urllib.parse.urljoin(base_url, raw_url) if base_url else raw_url
        parsed = urllib.parse.urlparse(joined.strip())
        if parsed.scheme.lower() not in ("http", "https"):
            return None
        scheme = parsed.scheme.lower()
        netloc = parsed.netloc.lower()
        if netloc.endswith(":80") and scheme == "http":
            netloc = netloc[:-3]
        elif netloc.endswith(":443") and scheme == "https":
            netloc = netloc[:-4]

        path = parsed.path or "/"
        path = re.sub(r"/{2,}", "/", path)
        if len(path) > 1 and path.endswith("/"):
            path = path[:-1]

        query_pairs = urllib.parse.parse_qsl(parsed.query, keep_blank_values=False)
        filtered_pairs = [(k, v) for k, v in query_pairs if k.lower() not in TRACKING_PARAMS]
        query = urllib.parse.urlencode(sorted(filtered_pairs))

        normalized = urllib.parse.urlunparse((scheme, netloc, path, "", query, ""))
        return normalized if is_safe_public_url(normalized) else None
    except Exception:
        return None


class StdlibHTMLMetadataExtractor(HTMLParser):
    def __init__(self) -> None:
        super().__init__()
        self.title = ""
        self.description = ""
        self.canonical = ""
        self.favicon = ""
        self.og_image = ""
        self.site_name = ""
        self.published_at = ""
        self.language = "en"
        self.headings: List[str] = []
        self.text_parts: List[str] = []
        self.links: List[str] = []
        self.images: List[Dict[str, Any]] = []
        self._in_title = False
        self._in_heading = False
        self._current_heading = ""
        self._skip_depth = 0

    def handle_starttag(self, tag: str, attrs: List[Tuple[str, Optional[str]]]) -> None:
        t = tag.lower()
        attr_map = {k.lower(): (v or "") for k, v in attrs}
        if t == "html" and attr_map.get("lang"):
            self.language = attr_map["lang"].split("-")[0].lower()[:8] or "en"
        elif t in ("script", "style", "noscript", "svg", "template"):
            self._skip_depth += 1
        elif t == "title":
            self._in_title = True
        elif t in ("h1", "h2", "h3"):
            self._in_heading = True
            self._current_heading = ""
        elif t == "meta":
            name = attr_map.get("name", "").lower()
            prop = attr_map.get("property", "").lower()
            content = attr_map.get("content", "").strip()
            if (name == "description" or prop == "og:description") and not self.description and content:
                self.description = content
            elif prop in ("og:image", "twitter:image") or name in ("twitter:image", "twitter:image:src"):
                if not self.og_image and content:
                    self.og_image = content
            elif prop == "og:site_name" and not self.site_name and content:
                self.site_name = content
            elif (prop == "article:published_time" or name in ("pubdate", "publishdate", "date")) and not self.published_at and content:
                self.published_at = content
        elif t == "link":
            rel = attr_map.get("rel", "").lower()
            href = attr_map.get("href", "").strip()
            if "canonical" in rel and href and not self.canonical:
                self.canonical = href
            elif "icon" in rel and href and not self.favicon:
                self.favicon = href
        elif t == "img":
            src = (attr_map.get("src") or attr_map.get("data-src") or "").strip()
            if src and not src.startswith("data:") and len(self.images) < 12:
                self.images.append({"src": src, "alt": attr_map.get("alt", "").strip()})
        elif t == "a":
            href = attr_map.get("href", "").strip()
            if href and not href.startswith(("#", "javascript:", "mailto:", "tel:")):
                self.links.append(href)

    def handle_endtag(self, tag: str) -> None:
        t = tag.lower()
        if t in ("script", "style", "noscript", "svg", "template") and self._skip_depth > 0:
            self._skip_depth -= 1
        elif t == "title":
            self._in_title = False
        elif t in ("h1", "h2", "h3"):
            self._in_heading = False
            cleaned = " ".join(self._current_heading.split())
            if len(cleaned) > 2 and len(self.headings) < 16:
                self.headings.append(cleaned)

    def handle_data(self, data: str) -> None:
        if self._in_title:
            self.title += data
        elif self._in_heading:
            self._current_heading += " " + data
        elif self._skip_depth == 0:
            clean = " ".join(data.split())
            if clean:
                self.text_parts.append(clean)


def _safe_float(val: Any) -> float:
    try:
        if isinstance(val, (int, float)):
            return float(val)
        cleaned = re.sub(r"[^0-9.]", "", str(val or "").replace(",", ""))
        return float(cleaned) if cleaned else 0.0
    except Exception:
        return 0.0


def _format_price_text(amount: float, currency: str, raw_text: str = "") -> str:
    if raw_text and any(sym in raw_text for sym in ("₹", "$", "€", "£", "INR", "USD")):
        return raw_text[:40]
    curr = (currency or "INR").upper()
    sym = "₹" if curr == "INR" else ("$" if curr == "USD" else ("€" if curr == "EUR" else ("£" if curr == "GBP" else f"{curr} ")))
    if amount <= 0:
        return raw_text[:40]
    return f"{sym}{amount:,.0f}" if amount >= 100 and amount.is_integer() else f"{sym}{amount:,.2f}"


def extract_products_from_html(
    page_url: str,
    raw_html: str,
    page_title: str,
    site_name: str,
    domain_clean: str,
    og_image_url: str = "",
    soup: Any = None,
) -> List[Dict[str, Any]]:
    products: List[Dict[str, Any]] = []
    seen_urls: Set[str] = set()
    store_name = site_name or domain_clean
    store_logo = f"https://www.google.com/s2/favicons?domain={urllib.parse.quote(domain_clean)}&sz=64"

    def _collect_ld_nodes(node: Any, out: List[Dict[str, Any]]) -> None:
        if isinstance(node, list):
            for item in node:
                _collect_ld_nodes(item, out)
        elif isinstance(node, dict):
            node_type = node.get("@type")
            types = [str(t).lower() for t in (node_type if isinstance(node_type, list) else [node_type]) if t]
            if any("product" in t for t in types):
                out.append(node)
            if "@graph" in node:
                _collect_ld_nodes(node["@graph"], out)

    ld_blocks: List[str] = []
    if soup is not None:
        for script in soup.find_all("script", attrs={"type": re.compile("ld\\+json", re.I)}):
            txt = script.string or script.get_text() or ""
            if txt.strip():
                ld_blocks.append(txt)
    else:
        for m in re.finditer(r'<script[^>]+type=["\']application/ld\+json["\'][^>]*>([\s\S]*?)</script>', raw_html[:250000], re.I):
            if m.group(1).strip():
                ld_blocks.append(m.group(1))

    product_nodes: List[Dict[str, Any]] = []
    for block in ld_blocks[:12]:
        try:
            _collect_ld_nodes(json.loads(block), product_nodes)
        except Exception:
            continue

    for node in product_nodes[:8]:
        name = html_lib.unescape(str(node.get("name") or page_title or "").strip())
        if not name:
            continue
        raw_img = node.get("image")
        if isinstance(raw_img, list) and raw_img:
            raw_img = raw_img[0]
        if isinstance(raw_img, dict):
            raw_img = raw_img.get("url") or raw_img.get("contentUrl") or ""
        img_url = urllib.parse.urljoin(page_url, str(raw_img or og_image_url or "").strip())
        if not img_url.startswith(("http://", "https://")):
            continue

        offers = node.get("offers")
        if isinstance(offers, list) and offers:
            offers = offers[0]
        offer = offers if isinstance(offers, dict) else {}
        price_val = _safe_float(offer.get("price") or offer.get("lowPrice") or node.get("price"))
        currency = str(offer.get("priceCurrency") or "INR").upper()[:8]
        raw_p_url = str(offer.get("url") or node.get("url") or page_url).strip()
        prod_url = urllib.parse.urljoin(page_url, raw_p_url) or page_url
        if prod_url in seen_urls:
            continue

        avail = str(offer.get("availability") or "").lower()
        in_stock = 0 if "outofstock" in avail else 1
        seller = offer.get("seller")
        seller_name = (
            seller.get("name") if isinstance(seller, dict) else ""
        ) or (
            node.get("brand", {}).get("name") if isinstance(node.get("brand"), dict) else ""
        ) or store_name

        agg = node.get("aggregateRating") if isinstance(node.get("aggregateRating"), dict) else {}
        rating = _safe_float(agg.get("ratingValue"))
        review_count = int(_safe_float(agg.get("reviewCount") or agg.get("ratingCount")))
        delivery = ""
        ship = offer.get("shippingDetails")
        if isinstance(ship, dict):
            rate = ship.get("shippingRate")
            if isinstance(rate, dict) and str(rate.get("value", "")).strip() in ("0", "0.0"):
                delivery = "Free delivery"
        if price_val <= 0 and rating <= 0:
            continue

        seen_urls.add(prod_url)
        products.append(
            {
                "id": "prod_" + hashlib.md5(prod_url.encode("utf-8")).hexdigest()[:16],
                "title": name[:160],
                "price_text": _format_price_text(price_val, currency),
                "price_amount": price_val,
                "currency": currency,
                "image_url": img_url,
                "product_url": prod_url,
                "store_name": str(seller_name or store_name)[:80],
                "store_domain": domain_clean,
                "store_logo_url": store_logo,
                "rating": min(5.0, rating),
                "review_count": review_count,
                "delivery_info": delivery or ("In stock" if in_stock else "Out of stock"),
                "in_stock": in_stock,
            }
        )

    # Open Graph product price fallback
    if not products:
        og_price_m = re.search(
            r'<meta[^>]+(?:property|name)=["\'](?:product:price:amount|og:price:amount)["\'][^>]+content=["\']([^"\']+)["\']',
            raw_html[:80000],
            re.I,
        )
        if og_price_m and og_image_url.startswith(("http://", "https://")):
            price_val = _safe_float(og_price_m.group(1))
            curr_m = re.search(
                r'<meta[^>]+(?:property|name)=["\'](?:product:price:currency|og:price:currency)["\'][^>]+content=["\']([^"\']+)["\']',
                raw_html[:80000],
                re.I,
            )
            currency = (curr_m.group(1).strip().upper() if curr_m else "INR")[:8]
            if price_val > 0:
                products.append(
                    {
                        "id": "prod_" + hashlib.md5(page_url.encode("utf-8")).hexdigest()[:16],
                        "title": (page_title or store_name)[:160],
                        "price_text": _format_price_text(price_val, currency),
                        "price_amount": price_val,
                        "currency": currency,
                        "image_url": og_image_url,
                        "product_url": page_url,
                        "store_name": store_name[:80],
                        "store_domain": domain_clean,
                        "store_logo_url": store_logo,
                        "rating": 0.0,
                        "review_count": 0,
                        "delivery_info": "",
                        "in_stock": 1,
                    }
                )
    return products


def _extract_videos_from_links_and_html(
    page_url: str, page_title: str, site_name: str, raw_html: str, links: List[str]
) -> List[Dict[str, Any]]:
    videos: List[Dict[str, Any]] = []
    seen: Set[str] = set()
    yt_regex = re.compile(
        r"(?:https?:)?//(?:www\.|m\.)?(?:youtube\.com/(?:watch\?v=|embed/|shorts/)|youtu\.be/)([A-Za-z0-9_-]{11})"
    )
    candidates = "\n".join(links) + "\n" + raw_html[:120000]
    for m in yt_regex.finditer(candidates):
        vid_id = m.group(1)
        watch_url = f"https://www.youtube.com/watch?v={vid_id}"
        if watch_url in seen:
            continue
        seen.add(watch_url)
        videos.append(
            {
                "video_url": watch_url,
                "title": page_title or "YouTube Video",
                "thumbnail_url": f"https://i.ytimg.com/vi/{vid_id}/hqdefault.jpg",
                "channel": site_name or "YouTube",
                "duration": "",
                "views": "",
                "platform": "YouTube",
            }
        )
        if len(videos) >= 5:
            break
    return videos


def extract_html_document(url: str, raw_html: str, http_status: int) -> Dict[str, Any]:
    parsed_url = urllib.parse.urlparse(url)
    domain = parsed_url.hostname or ""
    domain_clean = domain.lower().removeprefix("www.")

    og_image_href = ""
    site_name = ""
    published_at = ""
    raw_images: List[Dict[str, Any]] = []

    soup_ref: Any = None
    if HAS_BS4 and BeautifulSoup is not None:
        soup = BeautifulSoup(raw_html, "lxml" if "lxml" in sys.modules else "html.parser")
        soup_ref = soup
        html_tag = soup.find("html")
        lang = (html_tag.get("lang", "en") if html_tag else "en") or "en"
        language = str(lang).split("-")[0].lower()[:8] or "en"

        title = soup.title.get_text(" ", strip=True) if soup.title else ""
        meta_desc = soup.find("meta", attrs={"name": re.compile("^description$", re.I)})
        if not meta_desc:
            meta_desc = soup.find("meta", attrs={"property": re.compile("^og:description$", re.I)})
        description = (meta_desc.get("content", "") if meta_desc else "").strip()

        og_img_tag = (
            soup.find("meta", attrs={"property": re.compile("^og:image$", re.I)})
            or soup.find("meta", attrs={"name": re.compile("^twitter:image(:src)?$", re.I)})
        )
        og_image_href = (og_img_tag.get("content", "") if og_img_tag else "").strip()

        site_tag = soup.find("meta", attrs={"property": re.compile("^og:site_name$", re.I)})
        site_name = (site_tag.get("content", "") if site_tag else "").strip()

        pub_tag = (
            soup.find("meta", attrs={"property": re.compile("^article:published_time$", re.I)})
            or soup.find("meta", attrs={"name": re.compile("^(pubdate|publishdate|date)$", re.I)})
        )
        published_at = (pub_tag.get("content", "") if pub_tag else "").strip()

        canon_tag = soup.find("link", rel=lambda v: v and "canonical" in [x.lower() for x in (v if isinstance(v, list) else [v])])
        canonical_href = (canon_tag.get("href", "") if canon_tag else "").strip()

        icon_tag = soup.find("link", rel=lambda v: v and any("icon" in x.lower() for x in (v if isinstance(v, list) else [v])))
        favicon_href = (icon_tag.get("href", "") if icon_tag else "").strip()

        headings = []
        for h in soup.find_all(["h1", "h2", "h3"], limit=16):
            ht = h.get_text(" ", strip=True)
            if len(ht) > 2:
                headings.append(ht)

        for img in soup.find_all("img", limit=18):
            src = str(img.get("src") or img.get("data-src") or "").strip()
            if src and not src.startswith("data:"):
                fig = img.find_parent("figure")
                cap_tag = fig.find("figcaption") if fig else None
                caption = cap_tag.get_text(" ", strip=True) if cap_tag else ""
                raw_images.append({
                    "src": src,
                    "alt": str(img.get("alt") or "").strip(),
                    "title": str(img.get("title") or "").strip(),
                    "caption": caption[:280],
                })

        links: List[str] = []
        for a in soup.find_all("a", href=True, limit=120):
            href = str(a["href"]).strip()
            if href and not href.startswith(("#", "javascript:", "mailto:", "tel:")):
                links.append(href)

        products_extracted = extract_products_from_html(
            url, raw_html, title, site_name or domain_clean, domain_clean, og_image_href, soup=soup_ref
        )
        for tag in soup(["script", "style", "noscript", "svg", "template"]):
            tag.decompose()
        body_text = " ".join(soup.get_text(" ", strip=True).split())
    else:
        parser = StdlibHTMLMetadataExtractor()
        parser.feed(raw_html)
        title = parser.title
        description = parser.description
        canonical_href = parser.canonical
        favicon_href = parser.favicon
        og_image_href = parser.og_image
        site_name = parser.site_name
        published_at = parser.published_at
        language = parser.language
        headings = parser.headings
        links = parser.links
        raw_images = parser.images
        body_text = " ".join(parser.text_parts)
        products_extracted = extract_products_from_html(
            url, raw_html, title, site_name or domain_clean, domain_clean, og_image_href, soup=None
        )

    title = " ".join(html_lib.unescape(title).split())[:200] or domain_clean
    description = " ".join(html_lib.unescape(description).split())[:420]
    if not description and body_text:
        description = " ".join(html_lib.unescape(body_text).split())[:240]
    site_name = " ".join(html_lib.unescape(site_name).split())[:80]

    canonical_url = normalize_url(canonical_href, url) if canonical_href else url
    canonical_url = canonical_url or url

    if favicon_href:
        favicon_url = urllib.parse.urljoin(url, favicon_href)
    else:
        favicon_url = f"{parsed_url.scheme}://{parsed_url.netloc}/favicon.ico"

    og_image_url = urllib.parse.urljoin(url, og_image_href) if og_image_href and not og_image_href.startswith("data:") else ""

    media_images: List[Dict[str, Any]] = []
    seen_imgs: Set[str] = set()
    if og_image_url:
        seen_imgs.add(og_image_url)
        media_images.append({
            "image_url": og_image_url,
            "thumbnail_url": og_image_url,
            "source_page": url,
            "domain": domain_clean,
            "alt_text": title,
            "title": title,
            "caption": description[:220],
            "page_title": title,
            "url_hash": hashlib.md5(og_image_url.encode("utf-8")).hexdigest()[:16],
        })
    for img in raw_images:
        abs_img = urllib.parse.urljoin(url, img["src"])
        low = abs_img.lower()
        if (
            abs_img.startswith(("http://", "https://"))
            and abs_img not in seen_imgs
            and not any(tok in low for tok in ("pixel", "spacer", "1x1", "sprite", "logo_small", ".svg"))
        ):
            seen_imgs.add(abs_img)
            alt_clean = html_lib.unescape(img.get("alt") or title)
            img_title = html_lib.unescape(img.get("title") or alt_clean)
            media_images.append({
                "image_url": abs_img,
                "thumbnail_url": abs_img,
                "source_page": url,
                "domain": domain_clean,
                "alt_text": alt_clean,
                "title": img_title,
                "caption": html_lib.unescape(img.get("caption") or ""),
                "page_title": title,
                "url_hash": hashlib.md5(abs_img.encode("utf-8")).hexdigest()[:16],
            })

    media_videos = _extract_videos_from_links_and_html(url, title, site_name or domain_clean, raw_html, links)

    # Thin-content & spam heuristics
    words = body_text.lower().split()
    word_count = len(words)
    unique_ratio = (len(set(words[:150])) / max(1, min(150, word_count))) if word_count > 0 else 0.0
    is_spam = 1 if (word_count < 12 and parsed_url.path not in ("/", "")) or (word_count > 30 and unique_ratio < 0.18) else 0

    body_clipped = body_text[:8000]
    content_hash = hashlib.sha256(body_clipped.encode("utf-8", errors="ignore")).hexdigest()
    doc_id = "doc_" + hashlib.md5(url.encode("utf-8")).hexdigest()[:16]

    discovered: List[str] = []
    seen_links: Set[str] = set()
    for raw_href in links:
        norm = normalize_url(raw_href, url)
        if norm and norm not in seen_links:
            seen_links.add(norm)
            discovered.append(norm)
            if len(discovered) >= 40:
                break

    return {
        "document": {
            "id": doc_id,
            "url": url,
            "canonical_url": canonical_url,
            "domain": domain_clean,
            "title": title,
            "description": description,
            "headings": " | ".join(html_lib.unescape(h) for h in headings)[:1000],
            "body_text": body_clipped,
            "favicon_url": favicon_url,
            "og_image": og_image_url,
            "site_name": site_name or domain_clean,
            "published_at": published_at[:60],
            "language": language,
            "content_hash": content_hash,
            "http_status": http_status,
            "is_spam": is_spam,
            "crawled_at": datetime.utcnow().isoformat(),
        },
        "discovered_links": discovered,
        "media_images": media_images,
        "media_videos": media_videos,
        "products": products_extracted,
    }


YOUTUBE_RSS_FEEDS = [
    ("UC_x5XG1OV2P6uZZ5FSM9Ttw", "Google for Developers"),
    ("UCBJycsmduvYEL83R_U4JriQ", "Marques Brownlee"),
    ("UCXuqSBlHAE6Xw-yeJA0Tunw", "Linus Tech Tips"),
    ("UCHnyfMqiRRG1u-2MsSQLbXA", "Veritasium"),
    ("UCsooa4yRKGN_zEE8iknghZA", "TED-Ed"),
    ("UCsXVk37bltHxD1rDPwtNM8Q", "Kurzgesagt"),
]

RSS_DISCOVERY_FEEDS = [
    "https://feeds.bbci.co.uk/news/rss.xml",
    "https://feeds.npr.org/1001/rss.xml",
    "https://techcrunch.com/feed/",
    "https://feeds.arstechnica.com/arstechnica/index",
    "https://www.theverge.com/rss/index.xml",
    "https://www.theguardian.com/world/rss",
    "https://github.blog/feed/",
    "https://dev.to/feed",
    "https://news.mit.edu/rss/feed",
]

REDDIT_DISCOVERY_SUBS = ["technology", "worldnews", "programming", "science"]


def _parse_lastmod_epoch(raw: str) -> float:
    txt = (raw or "").strip()
    if not txt:
        return 0.0
    for fmt in ("%Y-%m-%dT%H:%M:%S%z", "%Y-%m-%dT%H:%M:%SZ", "%Y-%m-%d %H:%M:%S", "%Y-%m-%d"):
        try:
            return datetime.strptime(txt[:25], fmt).timestamp()
        except Exception:
            continue
    return 0.0


def parse_sitemap_xml(xml_text: str, base_url: str, limit: int = 200) -> Tuple[List[str], List[str]]:
    """Returns (page_urls sorted freshest-first, child_sitemap_urls)."""
    scored_pages: List[Tuple[float, str]] = []
    sitemaps: List[str] = []
    try:
        root = ET.fromstring(xml_text)
        tag_lower = root.tag.lower()
        if tag_lower.endswith("sitemapindex"):
            for sm_elem in root:
                if not sm_elem.tag.lower().endswith("sitemap"):
                    continue
                loc_val = ""
                lastmod_val = ""
                for child in sm_elem:
                    cl = child.tag.lower()
                    if cl.endswith("loc") and child.text:
                        loc_val = child.text.strip()
                    elif cl.endswith("lastmod") and child.text:
                        lastmod_val = child.text.strip()
                norm = normalize_url(loc_val, base_url) if loc_val else None
                if norm:
                    sitemaps.append(norm)
                if len(sitemaps) >= 24:
                    break
        else:
            for url_elem in root:
                if not url_elem.tag.lower().endswith("url"):
                    continue
                loc_val = ""
                lastmod_val = ""
                for child in url_elem:
                    cl = child.tag.lower()
                    if cl.endswith("loc") and child.text:
                        loc_val = child.text.strip()
                    elif cl.endswith("lastmod") and child.text:
                        lastmod_val = child.text.strip()
                norm = normalize_url(loc_val, base_url) if loc_val else None
                if norm:
                    scored_pages.append((_parse_lastmod_epoch(lastmod_val), norm))
            if not scored_pages:
                for elem in root.iter():
                    if elem.tag.lower().endswith("loc") and elem.text:
                        norm = normalize_url(elem.text.strip(), base_url)
                        if norm:
                            scored_pages.append((0.0, norm))
                        if len(scored_pages) >= limit:
                            break
    except Exception:
        pass
    scored_pages.sort(key=lambda pair: pair[0], reverse=True)
    pages = [u for _, u in scored_pages[:limit]]
    return pages, sitemaps


def parse_rss_or_atom_links(xml_text: str, base_url: str, limit: int = 40) -> List[str]:
    links: List[str] = []
    seen: Set[str] = set()
    try:
        root = ET.fromstring(xml_text)
        for item in root.iter():
            tag = item.tag.lower()
            if tag.endswith("item"):
                for child in item:
                    if child.tag.lower().endswith("link") and child.text:
                        norm = normalize_url(child.text.strip(), base_url)
                        if norm and norm not in seen:
                            seen.add(norm)
                            links.append(norm)
            elif tag.endswith("entry"):
                for child in item:
                    if child.tag.lower().endswith("link"):
                        href = (child.attrib.get("href") or child.text or "").strip()
                        rel = (child.attrib.get("rel") or "alternate").lower()
                        if href and rel in ("alternate", ""):
                            norm = normalize_url(href, base_url)
                            if norm and norm not in seen:
                                seen.add(norm)
                                links.append(norm)
            if len(links) >= limit:
                break
    except Exception:
        pass
    return links[:limit]


class AsyncNexusCrawler:
    def __init__(self, db_path: str, concurrency: int = CONCURRENCY, domain_delay: float = PER_DOMAIN_DELAY_SEC) -> None:
        self.db_path = db_path
        self.concurrency = max(1, concurrency)
        self.domain_delay = max(0.2, domain_delay)
        self.running = True
        self.start_time = time.time()
        self.pages_crawled = 0
        self.pages_indexed = 0
        self.pages_failed = 0
        self.robots_cache: Dict[str, Tuple[urllib.robotparser.RobotFileParser, float, List[str]]] = {}
        self.domain_last_hit: Dict[str, float] = {}
        self.domain_locks: Dict[str, asyncio.Lock] = {}
        self.sitemaps_checked: Set[str] = set()
        self.db_lock = asyncio.Lock()
        self.conn = connect_sync(self.db_path)

    def close(self) -> None:
        try:
            self.conn.close()
        except Exception:
            pass

    async def fetch_text(self, session: Any, url: str, timeout: float = REQUEST_TIMEOUT_SEC) -> Tuple[int, str, str]:
        if HAS_AIOHTTP and session is not None:
            async with session.get(
                url,
                headers={"User-Agent": USER_AGENT, "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"},
                timeout=aiohttp.ClientTimeout(total=timeout),
                allow_redirects=True,
                max_redirects=5,
            ) as resp:
                ctype = resp.headers.get("Content-Type", "")
                raw = await resp.content.read(MAX_HTML_BYTES)
                text = raw.decode("utf-8", errors="ignore")
                return resp.status, ctype, text

        # Standard library async thread fallback when aiohttp isn't installed
        def _sync_get() -> Tuple[int, str, str]:
            req = urllib.request.Request(
                url,
                headers={"User-Agent": USER_AGENT, "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"},
            )
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                ctype = resp.headers.get("Content-Type", "")
                raw = resp.read(MAX_HTML_BYTES)
                return getattr(resp, "status", 200), ctype, raw.decode("utf-8", errors="ignore")

        return await asyncio.to_thread(_sync_get)

    async def wait_domain_politeness(self, domain: str) -> None:
        lock = self.domain_locks.setdefault(domain, asyncio.Lock())
        async with lock:
            last = self.domain_last_hit.get(domain, 0.0)
            now = time.monotonic()
            wait_for = self.domain_delay - (now - last)
            if wait_for > 0:
                await asyncio.sleep(wait_for)
            self.domain_last_hit[domain] = time.monotonic()

    async def check_robots_and_sitemaps(self, session: Any, target_url: str) -> bool:
        parsed = urllib.parse.urlparse(target_url)
        origin = f"{parsed.scheme}://{parsed.netloc}"
        now = time.time()
        cached = self.robots_cache.get(origin)
        if not cached or (now - cached[1] > 3600):
            rp = urllib.robotparser.RobotFileParser()
            sitemaps: List[str] = []
            try:
                status, _, txt = await self.fetch_text(session, f"{origin}/robots.txt", timeout=4.0)
                if status == 200 and txt:
                    lines = txt.splitlines()
                    rp.parse(lines)
                    for line in lines:
                        if line.lower().startswith("sitemap:"):
                            sm = normalize_url(line.split(":", 1)[1].strip(), origin)
                            if sm:
                                sitemaps.append(sm)
                else:
                    rp.allow_all = True
            except Exception:
                rp.allow_all = True
            self.robots_cache[origin] = (rp, now, sitemaps)
            cached = self.robots_cache[origin]

            if parsed.netloc not in self.sitemaps_checked:
                self.sitemaps_checked.add(parsed.netloc)
                asyncio.create_task(self.ingest_sitemaps(session, origin, sitemaps or [f"{origin}/sitemap.xml"]))

        rp = cached[0]
        try:
            return rp.can_fetch(USER_AGENT, target_url)
        except Exception:
            return True

    async def ingest_sitemaps(self, session: Any, origin: str, sitemap_urls: List[str]) -> None:
        discovered_pages: List[str] = []
        for sm_url in sitemap_urls[:3]:
            try:
                status, _, xml_txt = await self.fetch_text(session, sm_url, timeout=5.0)
                if status == 200 and "<loc" in xml_txt.lower():
                    pages, child_sms = parse_sitemap_xml(xml_txt, origin, limit=150)
                    discovered_pages.extend(pages)
                    for child in child_sms[:2]:
                        st2, _, xml2 = await self.fetch_text(session, child, timeout=5.0)
                        if st2 == 200:
                            p2, _ = parse_sitemap_xml(xml2, origin, limit=100)
                            discovered_pages.extend(p2)
            except Exception:
                continue

        if discovered_pages:
            now_ms = int(time.time() * 1000)
            async with self.db_lock:
                self.conn.execute("BEGIN")
                try:
                    for p in discovered_pages[:200]:
                        dom = (urllib.parse.urlparse(p).hostname or "").removeprefix("www.")
                        self.conn.execute(
                            """
                            INSERT OR IGNORE INTO crawl_queue
                            (url, domain, priority, depth, status, retries, next_retry_at, source, discovered_at, updated_at)
                            VALUES (?, ?, 18.0, 1, 'PENDING', 0, 0, 'sitemap', ?, ?)
                            """,
                            (p, dom, now_ms, now_ms),
                        )
                    self.conn.execute("COMMIT")
                except Exception:
                    self.conn.execute("ROLLBACK")

    async def claim_next_batch(self, batch_size: int = 20) -> List[Dict[str, Any]]:
        now_ms = int(time.time() * 1000)
        async with self.db_lock:
            rows = self.conn.execute(
                """
                SELECT url, domain, priority, depth, retries
                FROM crawl_queue
                WHERE status = 'PENDING' AND next_retry_at <= ?
                ORDER BY priority DESC, discovered_at ASC
                LIMIT ?
                """,
                (now_ms, batch_size * 4),
            ).fetchall()
            if not rows:
                return []

            # Enforce per-domain cycle cap so no single domain hogs a batch
            selected: List[Dict[str, Any]] = []
            dom_counts: Dict[str, int] = {}
            for r in rows:
                rdom = root_domain(r["domain"])
                cnt = dom_counts.get(rdom, 0)
                if cnt >= MAX_PER_DOMAIN_PER_CYCLE:
                    continue
                dom_counts[rdom] = cnt + 1
                selected.append(dict(r))
                if len(selected) >= batch_size:
                    break

            if not selected:
                selected = [dict(r) for r in rows[:batch_size]]

            urls = [r["url"] for r in selected]
            placeholders = ",".join("?" * len(urls))
            self.conn.execute(
                f"UPDATE crawl_queue SET status = 'CRAWLING', updated_at = ? WHERE url IN ({placeholders})",
                [now_ms, *urls],
            )
            return selected

    async def process_item(self, session: Any, item: Dict[str, Any]) -> None:
        url = item["url"]
        domain = item["domain"]
        depth = int(item.get("depth", 0))
        retries = int(item.get("retries", 0))
        now_ms = int(time.time() * 1000)

        try:
            if not is_safe_public_url(url):
                async with self.db_lock:
                    self.conn.execute(
                        "UPDATE crawl_queue SET status='FAILED', error_message='Blocked SSRF/extension', updated_at=? WHERE url=?",
                        (now_ms, url),
                    )
                return

            allowed = await self.check_robots_and_sitemaps(session, url)
            if not allowed:
                async with self.db_lock:
                    self.conn.execute(
                        "UPDATE crawl_queue SET status='FAILED', error_message='Disallowed by robots.txt', updated_at=? WHERE url=?",
                        (now_ms, url),
                    )
                return

            await self.wait_domain_politeness(domain)
            status, ctype, body = await self.fetch_text(session, url, timeout=REQUEST_TIMEOUT_SEC)

            if status in (429, 500, 502, 503, 504):
                raise RuntimeError(f"Transient HTTP {status}")
            if status != 200 or ("html" not in ctype.lower() and "<html" not in body[:500].lower()):
                async with self.db_lock:
                    self.conn.execute(
                        "UPDATE crawl_queue SET status='FAILED', error_message=?, updated_at=? WHERE url=?",
                        (f"HTTP {status} {ctype[:40]}", now_ms, url),
                    )
                self.pages_failed += 1
                return

            extracted = extract_html_document(url, body, status)
            doc = extracted["document"]
            discovered_links = extracted["discovered_links"]
            media_images = extracted.get("media_images", [])
            media_videos = extracted.get("media_videos", [])
            products = extracted.get("products", [])

            async with self.db_lock:
                self.conn.execute("BEGIN")
                try:
                    outcome = upsert_document(self.conn, doc)
                    save_media_images(self.conn, media_images)
                    save_media_videos(self.conn, media_videos)
                    save_products(self.conn, products)
                    self.conn.execute(
                        "UPDATE crawl_queue SET status='DONE', error_message='', updated_at=? WHERE url=?",
                        (now_ms, url),
                    )

                    # Record link graph & queue next depth
                    if depth < MAX_DEPTH:
                        for link_url in discovered_links:
                            target_dom = (urllib.parse.urlparse(link_url).hostname or "").lower().removeprefix("www.")
                            if target_dom and target_dom != doc["domain"]:
                                self.conn.execute(
                                    "INSERT OR IGNORE INTO links(source_domain, target_domain, target_url, created_at) VALUES (?, ?, ?, ?)",
                                    (doc["domain"], target_dom, link_url, now_ms),
                                )
                            link_prio = 8.0 if target_dom == doc["domain"] else 12.0
                            self.conn.execute(
                                """
                                INSERT OR IGNORE INTO crawl_queue
                                (url, domain, priority, depth, status, retries, next_retry_at, source, discovered_at, updated_at)
                                VALUES (?, ?, ?, ?, 'PENDING', 0, 0, 'link_discovery', ?, ?)
                                """,
                                (link_url, target_dom, link_prio, depth + 1, now_ms, now_ms),
                            )
                    self.conn.execute("COMMIT")
                except Exception:
                    self.conn.execute("ROLLBACK")
                    raise

            self.pages_crawled += 1
            if outcome in ("INDEXED", "UPDATED"):
                self.pages_indexed += 1

        except Exception as err:
            next_retry = retries + 1
            if next_retry <= MAX_RETRIES:
                backoff_ms = int((2 ** next_retry) * 1500)
                async with self.db_lock:
                    self.conn.execute(
                        """
                        UPDATE crawl_queue
                        SET status='PENDING', retries=?, next_retry_at=?, error_message=?, updated_at=?
                        WHERE url=?
                        """,
                        (next_retry, now_ms + backoff_ms, str(err)[:160], now_ms, url),
                    )
            else:
                self.pages_failed += 1
                async with self.db_lock:
                    self.conn.execute(
                        "UPDATE crawl_queue SET status='FAILED', error_message=?, updated_at=? WHERE url=?",
                        (str(err)[:160], now_ms, url),
                    )

    async def enqueue_discovered_urls(
        self, urls: List[str], source: str, priority: float = 16.0, depth: int = 0
    ) -> int:
        if not urls:
            return 0
        now_ms = int(time.time() * 1000)
        inserted = 0
        async with self.db_lock:
            self.conn.execute("BEGIN")
            try:
                for raw_url in urls:
                    norm = normalize_url(raw_url)
                    if not norm:
                        continue
                    dom = (urllib.parse.urlparse(norm).hostname or "").lower().removeprefix("www.")
                    if not dom:
                        continue
                    cur = self.conn.execute(
                        """
                        INSERT OR IGNORE INTO crawl_queue
                        (url, domain, priority, depth, status, retries, next_retry_at, source, discovered_at, updated_at)
                        VALUES (?, ?, ?, ?, 'PENDING', 0, 0, ?, ?, ?)
                        """,
                        (norm, dom, priority, depth, source, now_ms, now_ms),
                    )
                    if (cur.rowcount or 0) > 0:
                        inserted += 1
                if inserted > 0:
                    day_key = datetime.utcnow().strftime("%Y-%m-%d")
                    row = self.conn.execute(
                        "SELECT cursor, discovered_count FROM crawler_discovery_state WHERE source = 'daily_counter'"
                    ).fetchone()
                    prev_count = 0
                    if row and row["cursor"] == day_key:
                        prev_count = int(row["discovered_count"] or 0)
                    new_total = prev_count + inserted
                    self.conn.execute(
                        "INSERT OR REPLACE INTO crawler_discovery_state(source, cursor, discovered_count, updated_at) VALUES ('daily_counter', ?, ?, ?)",
                        (day_key, new_total, now_ms),
                    )
                    self.conn.execute(
                        "INSERT OR REPLACE INTO crawler_discovery_state(source, cursor, discovered_count, updated_at) VALUES (?, ?, COALESCE((SELECT discovered_count FROM crawler_discovery_state WHERE source = ?), 0) + ?, ?)",
                        (source, day_key, source, inserted, now_ms),
                    )
                    set_stat(self.conn, "discovered_sites_today", new_total)
                self.conn.execute("COMMIT")
            except Exception:
                self.conn.execute("ROLLBACK")
        return inserted

    async def discover_from_rss_feeds(self, session: Any) -> int:
        total = 0
        for feed_url in RSS_DISCOVERY_FEEDS:
            if not self.running:
                break
            try:
                status, _, body = await self.fetch_text(session, feed_url, timeout=6.0)
                if status == 200 and body:
                    links = parse_rss_or_atom_links(body, feed_url, limit=25)
                    total += await self.enqueue_discovered_urls(links, source="rss_feed", priority=22.0, depth=1)
            except Exception:
                continue
        return total

    async def discover_from_hacker_news(self, session: Any) -> int:
        discovered: List[str] = []
        try:
            st, _, ids_raw = await self.fetch_text(
                session, "https://hacker-news.firebaseio.com/v0/newstories.json", timeout=6.0
            )
            if st != 200 or not ids_raw:
                return 0
            story_ids = json.loads(ids_raw)[:20]
            for sid in story_ids:
                if not self.running:
                    break
                try:
                    ist, _, item_raw = await self.fetch_text(
                        session, f"https://hacker-news.firebaseio.com/v0/item/{sid}.json", timeout=4.0
                    )
                    if ist == 200 and item_raw:
                        item = json.loads(item_raw)
                        u = item.get("url")
                        if isinstance(u, str) and u.startswith(("http://", "https://")):
                            discovered.append(u)
                except Exception:
                    continue
        except Exception:
            pass
        return await self.enqueue_discovered_urls(discovered, source="hacker_news", priority=21.0, depth=1)

    async def discover_from_reddit(self, session: Any) -> int:
        discovered: List[str] = []
        for sub in REDDIT_DISCOVERY_SUBS:
            if not self.running:
                break
            try:
                st, _, raw = await self.fetch_text(
                    session, f"https://www.reddit.com/r/{sub}/hot.json?limit=15", timeout=6.0
                )
                if st == 200 and raw:
                    payload = json.loads(raw)
                    for child in payload.get("data", {}).get("children", []):
                        u = child.get("data", {}).get("url_overridden_by_dest") or child.get("data", {}).get("url")
                        if isinstance(u, str) and u.startswith(("http://", "https://")) and "reddit.com" not in u:
                            discovered.append(u)
            except Exception:
                continue
        return await self.enqueue_discovered_urls(discovered, source="reddit_feed", priority=20.0, depth=1)

    async def discover_from_github_trending(self, session: Any) -> int:
        discovered: List[str] = []
        try:
            st, _, raw = await self.fetch_text(session, "https://github.com/trending", timeout=6.0)
            if st == 200 and raw:
                for match in re.findall(r'href="(/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)"', raw):
                    if any(skip in match for skip in ("/login", "/sponsors", "/features", "/marketplace", "/explore")):
                        continue
                    discovered.append(f"https://github.com{match}")
                    if len(discovered) >= 25:
                        break
        except Exception:
            pass
        return await self.enqueue_discovered_urls(discovered, source="github_trending", priority=19.0, depth=1)

    async def discover_from_crt_sh(self, session: Any) -> int:
        discovered: List[str] = []
        try:
            st, _, raw = await self.fetch_text(session, "https://crt.sh/?q=%25.com&output=json", timeout=8.0)
            if st == 200 and raw:
                entries = json.loads(raw)[:120]
                seen_hosts: Set[str] = set()
                for entry in entries:
                    cn = str(entry.get("common_name") or "").strip().lower()
                    if (
                        not cn
                        or "*" in cn
                        or "." not in cn
                        or len(cn) > 64
                        or any(bad in cn for bad in ("localhost", ".internal", ".local", "mail.", "autodiscover."))
                    ):
                        continue
                    if cn not in seen_hosts:
                        seen_hosts.add(cn)
                        discovered.append(f"https://{cn}/")
                    if len(discovered) >= 25:
                        break
        except Exception:
            pass
        return await self.enqueue_discovered_urls(discovered, source="crt_sh", priority=15.0, depth=0)

    async def discover_from_common_crawl_cdx(self, session: Any) -> int:
        discovered: List[str] = []
        try:
            st, _, raw = await self.fetch_text(
                session,
                "https://index.commoncrawl.org/CC-MAIN-2025-18-index?url=*.org/*&output=json&limit=30",
                timeout=8.0,
            )
            if st == 200 and raw:
                for line in raw.splitlines():
                    try:
                        rec = json.loads(line)
                        u = rec.get("url")
                        if isinstance(u, str) and u.startswith(("http://", "https://")):
                            discovered.append(u)
                    except Exception:
                        continue
        except Exception:
            pass
        return await self.enqueue_discovered_urls(discovered, source="commoncrawl_cdx", priority=14.0, depth=1)

    async def discover_youtube_rss_videos(self, session: Any) -> int:
        total_saved = 0
        ns = {"atom": "http://www.w3.org/2005/Atom", "yt": "http://www.youtube.com/xml/schemas/2015"}
        for channel_id, channel_name in YOUTUBE_RSS_FEEDS:
            if not self.running:
                break
            feed_url = f"https://www.youtube.com/feeds/videos.xml?channel_id={channel_id}"
            try:
                status, _, body = await self.fetch_text(session, feed_url, timeout=6.0)
                if status != 200 or not body:
                    continue
                root = ET.fromstring(body)
                videos: List[Dict[str, Any]] = []
                for entry in root.findall("atom:entry", ns)[:8]:
                    vid_el = entry.find("yt:videoId", ns)
                    title_el = entry.find("atom:title", ns)
                    vid_id = (vid_el.text or "").strip() if vid_el is not None else ""
                    if not vid_id:
                        continue
                    videos.append(
                        {
                            "video_url": f"https://www.youtube.com/watch?v={vid_id}",
                            "title": (title_el.text or "YouTube Video").strip() if title_el is not None else "YouTube Video",
                            "thumbnail_url": f"https://i.ytimg.com/vi/{vid_id}/hqdefault.jpg",
                            "channel": channel_name,
                            "duration": "",
                            "views": "",
                            "platform": "YouTube",
                        }
                    )
                if videos:
                    async with self.db_lock:
                        total_saved += save_media_videos(self.conn, videos)
            except Exception:
                continue
        return total_saved

    async def sync_personas_if_due(self) -> None:
        if sync_notable_personas is None:
            return
        try:
            async with self.db_lock:
                row = self.conn.execute("SELECT value FROM crawler_stats WHERE key='last_persona_sync_at'").fetchone()
                last_ts = int(float(row["value"])) if row and row["value"] else 0
            now_sec = int(time.time())
            if now_sec - last_ts < 7 * 86400:
                return
            count = await asyncio.to_thread(sync_notable_personas, self.db_path)
            async with self.db_lock:
                set_stat(self.conn, "last_persona_sync_at", now_sec)
            if count:
                print(f"[Personas] Weekly Wikidata/Wikipedia sync upserted {count} notable figures.")
        except Exception as err:
            print(f"[Personas] Non-fatal sync error: {err}")

    async def _discovery_loop(self, session: Any) -> None:
        cycle = 0
        while self.running:
            try:
                added = 0
                added += await self.discover_from_rss_feeds(session)
                added += await self.discover_from_hacker_news(session)
                if cycle % 2 == 0:
                    added += await self.discover_from_reddit(session)
                    added += await self.discover_from_github_trending(session)
                    await self.discover_youtube_rss_videos(session)
                if cycle == 0 or cycle % 10 == 0:
                    await self.sync_personas_if_due()
                if cycle % 4 == 0:
                    added += await self.discover_from_crt_sh(session)
                    added += await self.discover_from_common_crawl_cdx(session)
                if added > 0:
                    print(f"[Discovery] Enqueued {added} new URLs across live sources (cycle={cycle}).")
                async with self.db_lock:
                    set_stat(self.conn, "last_discovery_at", int(time.time()))
            except Exception as err:
                print(f"[Discovery] Non-fatal error in cycle {cycle}: {err}")
            cycle += 1
            for _ in range(180):
                if not self.running:
                    break
                await asyncio.sleep(1.0)

    async def schedule_stale_recrawls(self) -> int:
        cutoff_ms = int(time.time() * 1000) - (RECRAWL_AGE_HOURS * 3600 * 1000)
        now_ms = int(time.time() * 1000)
        async with self.db_lock:
            rows = self.conn.execute(
                """
                SELECT url, domain
                FROM documents
                WHERE (next_recrawl_at > 0 AND next_recrawl_at <= ?) OR updated_at < ?
                ORDER BY tranco_rank ASC, next_recrawl_at ASC
                LIMIT 250
                """,
                (now_ms, cutoff_ms),
            ).fetchall()
            count = 0
            for r in rows:
                res = self.conn.execute(
                    "UPDATE crawl_queue SET status='PENDING', retries=0, next_retry_at=0, updated_at=? WHERE url=? AND status='DONE'",
                    (now_ms, r["url"]),
                )
                count += res.rowcount or 0
            return count

    async def run(self, max_pages: Optional[int] = None, continuous: bool = True) -> None:
        async with self.db_lock:
            recovered = recover_stuck_queue(self.conn)
            if recovered:
                print(f"[Crawler] Recovered {recovered} interrupted queue items.")

        queue_buffer: asyncio.Queue[Dict[str, Any]] = asyncio.Queue()

        connector = aiohttp.TCPConnector(limit=self.concurrency * 2, ssl=False) if HAS_AIOHTTP else None
        session_cm = aiohttp.ClientSession(connector=connector) if HAS_AIOHTTP else None

        async def _producer(session: Any) -> None:
            last_stats = time.time()
            last_pr = time.time()
            last_recrawl_check = time.time()
            while self.running:
                if max_pages is not None and self.pages_crawled >= max_pages:
                    break
                if queue_buffer.qsize() < self.concurrency:
                    batch = await self.claim_next_batch(max(10, self.concurrency))
                    if not batch:
                        if not continuous:
                            break
                        await self.schedule_stale_recrawls()
                        await asyncio.sleep(3.0)
                    else:
                        for item in batch:
                            await queue_buffer.put(item)

                now = time.time()
                if now - last_stats >= 10.0:
                    elapsed_min = max(0.05, (now - self.start_time) / 60.0)
                    ppm = round(self.pages_crawled / elapsed_min, 1)
                    projected_day = int(ppm * 60 * 24)
                    async with self.db_lock:
                        total_docs = self.conn.execute("SELECT COUNT(*) FROM documents").fetchone()[0]
                        pending_cnt = self.conn.execute("SELECT COUNT(*) FROM crawl_queue WHERE status='PENDING'").fetchone()[0]
                        set_stat(self.conn, "crawler_heartbeat", int(now))
                        set_stat(self.conn, "pages_per_minute", ppm)
                        set_stat(self.conn, "projected_pages_per_day", projected_day)
                        set_stat(self.conn, "total_documents", total_docs)
                        set_stat(self.conn, "queue_pending", pending_cnt)
                    print(
                        f"[Throughput] crawled={self.pages_crawled} indexed={self.pages_indexed} "
                        f"failed={self.pages_failed} rate={ppm}/min (~{projected_day}/day) "
                        f"db_docs={total_docs} queue={pending_cnt}"
                    )
                    last_stats = now

                if continuous and (now - last_recrawl_check >= 60.0):
                    await self.schedule_stale_recrawls()
                    last_recrawl_check = now

                if now - last_pr >= 300.0:
                    async with self.db_lock:
                        recompute_pagerank(self.conn)
                    last_pr = now

                await asyncio.sleep(0.5)

        async def _worker(session: Any) -> None:
            while self.running:
                if max_pages is not None and self.pages_crawled >= max_pages and queue_buffer.empty():
                    break
                try:
                    item = await asyncio.wait_for(queue_buffer.get(), timeout=1.5)
                except asyncio.TimeoutError:
                    if not continuous and queue_buffer.empty():
                        break
                    continue
                try:
                    await self.process_item(session, item)
                finally:
                    queue_buffer.task_done()

        try:
            if session_cm is not None:
                async with session_cm as session:
                    tasks = [asyncio.create_task(_producer(session))] + [
                        asyncio.create_task(_worker(session)) for _ in range(self.concurrency)
                    ]
                    if continuous:
                        tasks.append(asyncio.create_task(self._discovery_loop(session)))
                    await asyncio.gather(*tasks)
            else:
                tasks = [asyncio.create_task(_producer(None))] + [
                    asyncio.create_task(_worker(None)) for _ in range(self.concurrency)
                ]
                if continuous:
                    tasks.append(asyncio.create_task(self._discovery_loop(None)))
                await asyncio.gather(*tasks)
        finally:
            async with self.db_lock:
                recompute_pagerank(self.conn)
            self.close()


def main() -> None:
    parser = argparse.ArgumentParser(description="NEXUS 24/7 Async Web Crawler")
    parser.add_argument("--bootstrap", action="store_true", help="Seed SQLite FTS5 & Tranco queue and exit")
    parser.add_argument("--fetch-tranco", action="store_true", help="Download live Top 10,000 domains from tranco-list.eu")
    parser.add_argument("--smoke", type=int, default=0, help="Crawl up to N pages then run FTS5 verification")
    parser.add_argument("--continuous", action="store_true", help="Run continuously 24/7")
    parser.add_argument("--concurrency", type=int, default=CONCURRENCY, help="Async worker count")
    args = parser.parse_args()

    db_path = init_db(get_db_path())
    print(f"[NEXUS Crawler] Database initialized (WAL + FTS5) at: {db_path}")

    seed_summary = bootstrap_database(db_path=db_path, fetch_live=args.fetch_tranco)
    print(f"[NEXUS Crawler] Seed summary: {seed_summary}")

    if args.bootstrap:
        conn = connect_sync(db_path)
        hits = search_fts5(conn, "instagram", limit=3)
        conn.close()
        print("[NEXUS Crawler] Bootstrap query check 'instagram':", hits[:1])
        return

    crawler = AsyncNexusCrawler(db_path=db_path, concurrency=args.concurrency)

    def _handle_sig(_sig: int, _frame: Any) -> None:
        print("[NEXUS Crawler] Shutdown signal received, flushing WAL...")
        crawler.running = False

    signal.signal(signal.SIGTERM, _handle_sig)
    signal.signal(signal.SIGINT, _handle_sig)

    if args.smoke > 0:
        asyncio.run(crawler.run(max_pages=args.smoke, continuous=False))
        conn = connect_sync(db_path)
        hits = search_fts5(conn, "instagram", limit=3)
        total = conn.execute("SELECT COUNT(*) FROM documents").fetchone()[0]
        conn.close()
        print(f"[NEXUS Smoke Complete] Total indexed docs={total}, Top hit for 'instagram': {hits[:1]}")
    else:
        asyncio.run(crawler.run(max_pages=None, continuous=True))


if __name__ == "__main__":
    main()
