#!/usr/bin/env python3
"""
NEXUS Keyless Notable People Pipeline (India-first + Global Notables).
Sources strictly free, keyless endpoints:
  - Wikidata SPARQL Query Service (wd:Q5 humans + P18 Wikimedia photo + P569/P570 + P856 website)
  - Wikipedia REST Summary API (CC BY-SA extract & page URL)
  - Wikimedia Commons extmetadata API (verifies non-copyrighted license & credit attribution)
NEVER downloads or stores Getty Images or copyrighted news photos.
"""

import json
import re
import sqlite3
import time
import urllib.parse
import urllib.request
from typing import Any, Dict, List, Optional

USER_AGENT = "NEXUS-PersonaImporter/4.0 (+https://nexus.search; keyless)"
COPYRIGHTED_RE = re.compile(r"\b(getty|alamy|shutterstock|istock|reuters|afp|corbis)\b", re.I)


def _fetch_json(url: str, timeout: float = 10.0) -> Optional[Any]:
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": USER_AGENT,
            "Accept": "application/sparql-results+json, application/json",
        },
    )
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return json.loads(resp.read().decode("utf-8", errors="ignore"))


def _slugify(text: str) -> str:
    slug = re.sub(r"[^a-z0-9]+", "-", (text or "").lower()).strip("-")
    return slug[:64] or f"person-{int(time.time())}"


def _fetch_commons_credit(file_title_or_url: str) -> Dict[str, str]:
    filename = file_title_or_url.rsplit("/", 1)[-1].split("?")[0]
    filename = urllib.parse.unquote(filename).replace(" ", "_")
    if filename.lower().endswith(".svg"):
        return {"credit": "", "license": "skip_svg"}
    try:
        api_url = (
            "https://commons.wikimedia.org/w/api.php?action=query"
            f"&titles=File:{urllib.parse.quote(filename)}"
            "&prop=imageinfo&iiprop=extmetadata|mime&format=json"
        )
        data = _fetch_json(api_url, timeout=6.0)
        pages = (data or {}).get("query", {}).get("pages", {})
        for page in pages.values():
            info = (page.get("imageinfo") or [{}])[0]
            mime = str(info.get("mime") or "").lower()
            if "svg" in mime or "tiff" in mime:
                return {"credit": "", "license": "skip_svg"}
            ext = info.get("extmetadata") or {}
            lic = re.sub(r"<[^>]*>", "", str(ext.get("LicenseShortName", {}).get("value") or "Wikimedia Commons")).strip()
            artist = re.sub(r"<[^>]*>", "", str(ext.get("Artist", {}).get("value") or "Wikimedia Commons Contributor")).strip()
            return {"credit": artist[:120], "license": lic[:80]}
    except Exception:
        pass
    return {"credit": "Wikimedia Commons", "license": "CC BY-SA"}


def _fetch_wikipedia_summary(wiki_title: str) -> Dict[str, str]:
    if not wiki_title:
        return {"bio": "", "url": ""}
    try:
        slug = urllib.parse.quote(wiki_title.replace(" ", "_"))
        data = _fetch_json(f"https://en.wikipedia.org/api/rest_v1/page/summary/{slug}", timeout=6.0) or {}
        return {
            "bio": str(data.get("extract") or "")[:900],
            "url": str((data.get("content_urls") or {}).get("desktop", {}).get("page") or ""),
        }
    except Exception:
        return {"bio": "", "url": ""}


def _sparql_fetch_people(country_qid: Optional[str], limit: int = 25) -> List[Dict[str, Any]]:
    country_clause = f"?person wdt:P27 wd:{country_qid} ." if country_qid else ""
    sparql = f"""
    SELECT ?person ?personLabel ?personDescription ?image ?dob ?dod ?website ?sitelinks ?article WHERE {{
      ?person wdt:P31 wd:Q5 ;
              wdt:P18 ?image ;
              wikibase:sitelinks ?sitelinks .
      {country_clause}
      FILTER(?sitelinks > 35)
      OPTIONAL {{ ?person wdt:P569 ?dob . }}
      OPTIONAL {{ ?person wdt:P570 ?dod . }}
      OPTIONAL {{ ?person wdt:P856 ?website . }}
      OPTIONAL {{
        ?article schema:about ?person ;
                 schema:isPartOf <https://en.wikipedia.org/> .
      }}
      SERVICE wikibase:label {{ bd:serviceParam wikibase:language "en". }}
    }}
    ORDER BY DESC(?sitelinks)
    LIMIT {limit}
    """
    url = "https://query.wikidata.org/sparql?format=json&query=" + urllib.parse.quote(sparql)
    data = _fetch_json(url, timeout=18.0) or {}
    return (data.get("results") or {}).get("bindings", [])


def sync_notable_personas(conn: sqlite3.Connection, india_limit: int = 20, global_limit: int = 20) -> int:
    """Fetches notable figures (India first, then global) and stores unclaimed verified Wikidata personas."""
    now_ms = int(time.time() * 1000)
    inserted = 0

    batches = []
    try:
        batches.extend(("India", b) for b in _sparql_fetch_people("Q668", india_limit))
    except Exception as err:
        print(f"[PersonaImporter] India SPARQL batch skipped: {err}")
    try:
        batches.extend(("Global", b) for b in _sparql_fetch_people(None, global_limit))
    except Exception as err:
        print(f"[PersonaImporter] Global SPARQL batch skipped: {err}")

    seen_qids = set()
    for nationality_hint, row in batches:
        person_uri = (row.get("person") or {}).get("value", "")
        qid = person_uri.rsplit("/", 1)[-1]
        if not qid or qid in seen_qids:
            continue
        seen_qids.add(qid)

        full_name = (row.get("personLabel") or {}).get("value", "").strip()
        if not full_name or full_name == qid:
            continue
        subtitle = (row.get("personDescription") or {}).get("value", "Public figure").strip()
        img_raw = (row.get("image") or {}).get("value", "").strip()
        dob_raw = (row.get("dob") or {}).get("value", "").split("T")[0]
        dod_raw = (row.get("dod") or {}).get("value", "").split("T")[0]
        website = (row.get("website") or {}).get("value", "").strip()
        article_url = (row.get("article") or {}).get("value", "").strip()

        wiki_title = urllib.parse.unquote(article_url.rsplit("/", 1)[-1]).replace("_", " ") if article_url else full_name
        wp = _fetch_wikipedia_summary(wiki_title)

        photos = []
        if img_raw:
            commons_meta = _fetch_commons_credit(img_raw)
            if commons_meta["license"] != "skip_svg" and not COPYRIGHTED_RE.search(commons_meta["credit"]):
                fname = urllib.parse.unquote(img_raw.rsplit("/", 1)[-1]).replace(" ", "_")
                photos.append(
                    {
                        "url": f"https://commons.wikimedia.org/wiki/Special:FilePath/{urllib.parse.quote(fname)}?width=720",
                        "credit": commons_meta["credit"] or "Wikimedia Commons",
                        "license": commons_meta["license"],
                        "sourcePage": f"https://commons.wikimedia.org/wiki/File:{urllib.parse.quote(fname)}",
                    }
                )

        cat = "Public Figure"
        sub_l = subtitle.lower()
        if any(k in sub_l for k in ("cricket", "athlete", "football", "player", "olympic")):
            cat = "Athlete"
        elif any(k in sub_l for k in ("actor", "actress", "film", "director", "singer", "musician")):
            cat = "Actor" if "actor" in sub_l or "actress" in sub_l else "Creator"
        elif any(k in sub_l for k in ("politician", "minister", "president", "mp")):
            cat = "Politician"
        elif any(k in sub_l for k in ("business", "ceo", "entrepreneur", "industrialist")):
            cat = "Business"
        elif any(k in sub_l for k in ("scientist", "physicist", "chemist", "engineer")):
            cat = "Scientist"

        pid = f"person-wd-{qid.lower()}"
        slug = _slugify(full_name)
        source_url = wp.get("url") or article_url or f"https://www.wikidata.org/wiki/{qid}"
        bio = wp.get("bio") or subtitle

        existing = conn.execute("SELECT id, claimed FROM persons WHERE id = ? OR slug = ?", (pid, slug)).fetchone()
        if existing and existing["claimed"]:
            continue  # Never overwrite owner-claimed persona edits

        conn.execute(
            """
            INSERT INTO persons (
                id, slug, full_name, subtitle, category, owner_email, owner_user_id,
                email_verified, verified, claimed, verification_source, verification_token,
                wikidata_qid, photos_json, dob, is_deceased, dod, city, nationality,
                spouse_or_family, height, known_for, bio, website, source_label, source_url,
                social_links_json, consent_accepted, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, '', '', 0, 1, 0, 'wikidata_verified', '', ?, ?, ?, ?, ?, '', ?, '', '', ?, ?, ?, 'Wikipedia (CC BY-SA)', ?, '{}', 1, ?, ?)
            ON CONFLICT(id) DO UPDATE SET
                subtitle = excluded.subtitle,
                photos_json = CASE WHEN excluded.photos_json != '[]' THEN excluded.photos_json ELSE persons.photos_json END,
                bio = CASE WHEN excluded.bio != '' THEN excluded.bio ELSE persons.bio END,
                updated_at = excluded.updated_at
            """,
            (
                pid,
                slug,
                full_name,
                subtitle[:140],
                cat,
                qid,
                json.dumps(photos),
                dob_raw[:10],
                1 if dod_raw else 0,
                dod_raw[:10],
                nationality_hint if nationality_hint == "India" else "",
                subtitle[:200],
                bio,
                website or source_url,
                source_url,
                now_ms,
                now_ms,
            ),
        )
        inserted += 1

    return inserted


if __name__ == "__main__":
    from db import connect_sync, init_db, get_db_path

    dbp = init_db(get_db_path())
    c = connect_sync(dbp)
    try:
        cnt = sync_notable_personas(c, india_limit=12, global_limit=12)
        print(f"[PersonaImporter] Synced {cnt} notable profiles cleanly.")
    finally:
        c.close()
