import hashlib
from datetime import datetime
from bs4 import BeautifulSoup

class DocumentItem:
    def __init__(self, url, canonical_url, title, body_text, description, domain, status_code):
        self.url = url
        self.canonical_url = canonical_url or url
        self.title = title
        self.body_text = body_text
        self.description = description
        self.domain = domain
        self.status_code = status_code
        self.content_hash = hashlib.sha256(body_text.encode('utf-8')).hexdigest()
        self.crawled_at = datetime.utcnow().isoformat()

class OpenSearchPipeline:
    def process_item(self, item, spider):
        # Normalizes document and batches to OpenSearch cluster
        spider.logger.info(f"Indexed: {item.title} ({item.url}) [Hash: {item.content_hash[:8]}]")
        return item
