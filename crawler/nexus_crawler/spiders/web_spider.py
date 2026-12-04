import scrapy
from urllib.parse import urlparse
from bs4 import BeautifulSoup
from nexus_crawler.processors.document_processor import DocumentItem

class NexusWebSpider(scrapy.Spider):
    name = "nexus_spider"
    allowed_domains = []
    start_urls = [
        "https://opensearch.org",
        "https://developer.mozilla.org",
        "https://kotlinlang.org"
    ]

    def parse(self, response):
        if response.headers.get("Content-Type", b"").startswith(b"text/html"):
            soup = BeautifulSoup(response.text, "lxml")

            title = soup.title.string.strip() if soup.title and soup.title.string else response.url
            meta_desc = ""
            desc_tag = soup.find("meta", attrs={"name": "description"})
            if desc_tag and desc_tag.get("content"):
                meta_desc = desc_tag["content"].strip()

            # Clean body text
            for script_or_style in soup(["script", "style", "nav", "footer", "header"]):
                script_or_style.decompose()

            body_text = soup.get_text(separator=" ", strip=True)
            domain = urlparse(response.url).netloc

            canonical = ""
            canonical_tag = soup.find("link", rel="canonical")
            if canonical_tag and canonical_tag.get("href"):
                canonical = canonical_tag["href"]

            yield DocumentItem(
                url=response.url,
                canonical_url=canonical,
                title=title,
                body_text=body_text[:5000],
                description=meta_desc,
                domain=domain,
                status_code=response.status
            )

            # Discover further links within same domain
            for href in response.css("a::attr(href)").getall():
                if href.startswith("http://") or href.startswith("https://") or href.startswith("/"):
                    yield response.follow(href, callback=self.parse)
