BOT_NAME = "nexus_crawler"

SPIDER_MODULES = ["nexus_crawler.spiders"]
NEWSPIDER_MODULE = "nexus_crawler.spiders"

# Obey robots.txt rules strictly
ROBOTSTXT_OBEY = True

# Polite crawling defaults
CONCURRENT_REQUESTS_PER_DOMAIN = 4
DOWNLOAD_DELAY = 1.0
DOWNLOAD_TIMEOUT = 10
MAX_RESPONSE_SIZE = 10 * 1024 * 1024  # 10MB limit

# User Agent Identification
USER_AGENT = "NEXUS-Spider/1.0 (+https://nexus.search/bot; webmaster@nexus.search)"

ITEM_PIPELINES = {
    "nexus_crawler.processors.document_processor.OpenSearchPipeline": 300,
}
