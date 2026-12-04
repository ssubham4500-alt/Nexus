#!/usr/bin/env python3
"""
NEXUS Tranco Top 10,000 Seeder & Verified Flagship Domain Registry.
Populates SQLite FTS5 documents + persistent crawl_queue for immediate navigational precision
and high-value web discovery. Supports optional live download from tranco-list.eu.
"""

import csv
import hashlib
import io
import os
import time
import urllib.request
import zipfile
from datetime import datetime
from typing import Any, Dict, List, Tuple

from db import connect_sync, init_db, set_stat, upsert_document

# Verified flagship web domains with official sitelinks for instant navigational intent accuracy
VERIFIED_FLAGSHIP_SITES: List[Dict[str, Any]] = [
    {
        "rank": 1,
        "domain": "google.com",
        "url": "https://www.google.com/",
        "title": "Google",
        "description": "Search the world's information, including webpages, images, videos and more.",
        "sitelinks": [
            {"title": "Images", "url": "https://images.google.com/"},
            {"title": "Maps", "url": "https://maps.google.com/"},
            {"title": "News", "url": "https://news.google.com/"},
            {"title": "Translate", "url": "https://translate.google.com/"},
        ],
    },
    {
        "rank": 2,
        "domain": "youtube.com",
        "url": "https://www.youtube.com/",
        "title": "YouTube",
        "description": "Enjoy the videos and music you love, upload original content, and share it all with friends, family, and the world on YouTube.",
        "sitelinks": [
            {"title": "Trending", "url": "https://www.youtube.com/feed/trending"},
            {"title": "Music", "url": "https://music.youtube.com/"},
            {"title": "Subscriptions", "url": "https://www.youtube.com/feed/subscriptions"},
            {"title": "YouTube Studio", "url": "https://studio.youtube.com/"},
        ],
    },
    {
        "rank": 3,
        "domain": "facebook.com",
        "url": "https://www.facebook.com/",
        "title": "Facebook - log in or sign up",
        "description": "Create an account or log into Facebook. Connect with friends, family and other people you know.",
        "sitelinks": [
            {"title": "Log In", "url": "https://www.facebook.com/login/"},
            {"title": "Marketplace", "url": "https://www.facebook.com/marketplace/"},
            {"title": "Messenger", "url": "https://www.messenger.com/"},
            {"title": "Help Center", "url": "https://www.facebook.com/help/"},
        ],
    },
    {
        "rank": 4,
        "domain": "instagram.com",
        "url": "https://www.instagram.com/",
        "title": "Instagram",
        "description": "Create an account or log in to Instagram - Share what you're into with the people who get you. Photos, Reels, Stories, and direct messaging.",
        "sitelinks": [
            {"title": "Log In", "url": "https://www.instagram.com/accounts/login/"},
            {"title": "Explore", "url": "https://www.instagram.com/explore/"},
            {"title": "Reels", "url": "https://www.instagram.com/reels/"},
            {"title": "Help Center", "url": "https://help.instagram.com/"},
        ],
    },
    {
        "rank": 120,
        "domain": "wikipedia.org",
        "url": "https://www.wikipedia.org/",
        "title": "Wikipedia",
        "description": "Wikipedia is a free online encyclopedia, created and edited by volunteers around the world and hosted by the Wikimedia Foundation.",
        "sitelinks": [
            {"title": "English Wikipedia", "url": "https://en.wikipedia.org/wiki/Main_Page"},
            {"title": "Wikimedia Commons", "url": "https://commons.wikimedia.org/"},
        ],
    },
    {
        "rank": 6,
        "domain": "x.com",
        "url": "https://x.com/",
        "title": "X (formerly Twitter)",
        "description": "From breaking news and entertainment to sports and politics, get the full story with all the live commentary on X.",
        "sitelinks": [
            {"title": "Explore", "url": "https://x.com/explore"},
            {"title": "Log In", "url": "https://x.com/i/flow/login"},
            {"title": "Sign Up", "url": "https://x.com/i/flow/signup"},
            {"title": "Help Center", "url": "https://help.x.com/"},
        ],
    },
    {
        "rank": 7,
        "domain": "reddit.com",
        "url": "https://www.reddit.com/",
        "title": "Reddit - Dive into anything",
        "description": "Reddit is a network of communities where people can dive into their interests, hobbies and passions.",
        "sitelinks": [
            {"title": "Popular", "url": "https://www.reddit.com/r/popular/"},
            {"title": "AskReddit", "url": "https://www.reddit.com/r/AskReddit/"},
            {"title": "Technology", "url": "https://www.reddit.com/r/technology/"},
            {"title": "Help Center", "url": "https://support.reddithelp.com/"},
        ],
    },
    {
        "rank": 8,
        "domain": "amazon.com",
        "url": "https://www.amazon.com/",
        "title": "Amazon.com. Spend less. Smile more.",
        "description": "Free shipping on millions of items. Get the best of Shopping and Entertainment with Prime.",
        "sitelinks": [
            {"title": "Today's Deals", "url": "https://www.amazon.com/gp/goldbox"},
            {"title": "Prime Video", "url": "https://www.amazon.com/gp/video/storefront"},
            {"title": "AWS Cloud", "url": "https://aws.amazon.com/"},
            {"title": "Customer Service", "url": "https://www.amazon.com/gp/help/customer/display.html"},
        ],
    },
    {
        "rank": 9,
        "domain": "linkedin.com",
        "url": "https://www.linkedin.com/",
        "title": "LinkedIn: Log In or Sign Up",
        "description": "Manage your professional identity. Build and engage with your professional network. Access knowledge, insights and opportunities.",
        "sitelinks": [
            {"title": "Jobs", "url": "https://www.linkedin.com/jobs/"},
            {"title": "Learning", "url": "https://www.linkedin.com/learning/"},
            {"title": "Sign In", "url": "https://www.linkedin.com/login"},
            {"title": "People", "url": "https://www.linkedin.com/pub/dir/+/+"},
        ],
    },
    {
        "rank": 10,
        "domain": "github.com",
        "url": "https://github.com/",
        "title": "GitHub · Build and ship software on a single, collaborative platform",
        "description": "GitHub is where over 100 million developers shape the future of software, together. Contribute to open source and manage Git repositories.",
        "sitelinks": [
            {"title": "Explore", "url": "https://github.com/explore"},
            {"title": "Trending", "url": "https://github.com/trending"},
            {"title": "Sign In", "url": "https://github.com/login"},
            {"title": "Docs", "url": "https://docs.github.com/"},
        ],
    },
    {
        "rank": 11,
        "domain": "openai.com",
        "url": "https://openai.com/",
        "title": "OpenAI",
        "description": "We believe our research will eventually lead to artificial general intelligence, a system that can solve human-level problems.",
        "sitelinks": [
            {"title": "ChatGPT", "url": "https://chatgpt.com/"},
            {"title": "API Platform", "url": "https://platform.openai.com/"},
            {"title": "Research", "url": "https://openai.com/research/"},
            {"title": "News", "url": "https://openai.com/news/"},
        ],
    },
    {
        "rank": 12,
        "domain": "chatgpt.com",
        "url": "https://chatgpt.com/",
        "title": "ChatGPT",
        "description": "ChatGPT helps you get answers, find inspiration and be more productive.",
        "sitelinks": [
            {"title": "Pricing", "url": "https://openai.com/chatgpt/pricing/"},
            {"title": "OpenAI", "url": "https://openai.com/"},
        ],
    },
    {
        "rank": 13,
        "domain": "microsoft.com",
        "url": "https://www.microsoft.com/",
        "title": "Microsoft – AI, Cloud, Productivity, Computing, Gaming & Apps",
        "description": "Explore Microsoft products and services and support for your home or business.",
        "sitelinks": [
            {"title": "Microsoft 365", "url": "https://www.microsoft.com/microsoft-365"},
            {"title": "Azure", "url": "https://azure.microsoft.com/"},
            {"title": "Windows", "url": "https://www.microsoft.com/windows"},
            {"title": "Support", "url": "https://support.microsoft.com/"},
        ],
    },
    {
        "rank": 14,
        "domain": "apple.com",
        "url": "https://www.apple.com/",
        "title": "Apple",
        "description": "Discover the innovative world of Apple and shop everything iPhone, iPad, Apple Watch, Mac, and Apple TV.",
        "sitelinks": [
            {"title": "iPhone", "url": "https://www.apple.com/iphone/"},
            {"title": "Mac", "url": "https://www.apple.com/mac/"},
            {"title": "Developer", "url": "https://developer.apple.com/"},
            {"title": "Support", "url": "https://support.apple.com/"},
        ],
    },
    {
        "rank": 15,
        "domain": "netflix.com",
        "url": "https://www.netflix.com/",
        "title": "Netflix - Watch TV Shows Online, Watch Movies Online",
        "description": "Watch Netflix movies & TV shows online or stream right to your smart TV, game console, PC, Mac, mobile, tablet and more.",
        "sitelinks": [
            {"title": "Sign In", "url": "https://www.netflix.com/login"},
            {"title": "Help Center", "url": "https://help.netflix.com/"},
        ],
    },
    {
        "rank": 16,
        "domain": "whatsapp.com",
        "url": "https://www.whatsapp.com/",
        "title": "WhatsApp | Secure and Reliable Free Private Messaging and Calling",
        "description": "Use WhatsApp Messenger to stay in touch with friends and family. Free, simple, secure and reliable messaging.",
        "sitelinks": [
            {"title": "WhatsApp Web", "url": "https://web.whatsapp.com/"},
            {"title": "Download", "url": "https://www.whatsapp.com/download"},
        ],
    },
    {
        "rank": 17,
        "domain": "tiktok.com",
        "url": "https://www.tiktok.com/",
        "title": "TikTok - Make Your Day",
        "description": "TikTok is THE destination for mobile videos. On TikTok, short-form videos are exciting, spontaneous, and genuine.",
        "sitelinks": [
            {"title": "Explore", "url": "https://www.tiktok.com/explore"},
            {"title": "Log In", "url": "https://www.tiktok.com/login"},
        ],
    },
    {
        "rank": 18,
        "domain": "spotify.com",
        "url": "https://open.spotify.com/",
        "title": "Spotify – Web Player: Music for everyone",
        "description": "Spotify is a digital music service that gives you access to millions of songs and podcasts.",
        "sitelinks": [
            {"title": "Download", "url": "https://www.spotify.com/download/"},
            {"title": "Premium", "url": "https://www.spotify.com/premium/"},
        ],
    },
    {
        "rank": 19,
        "domain": "discord.com",
        "url": "https://discord.com/",
        "title": "Discord - Group Chat That's All Fun & Games",
        "description": "Discord is great for playing games and chilling with friends, or even building a worldwide community.",
        "sitelinks": [
            {"title": "Download", "url": "https://discord.com/download"},
            {"title": "Nitro", "url": "https://discord.com/nitro"},
        ],
    },
    {
        "rank": 20,
        "domain": "twitch.tv",
        "url": "https://www.twitch.tv/",
        "title": "Twitch",
        "description": "Twitch is an interactive livestreaming service for content spanning gaming, entertainment, sports, music, and more.",
        "sitelinks": [
            {"title": "Browse", "url": "https://www.twitch.tv/directory"},
        ],
    },
    {
        "rank": 21,
        "domain": "pinterest.com",
        "url": "https://www.pinterest.com/",
        "title": "Pinterest",
        "description": "Discover recipes, home ideas, style inspiration and other ideas to try on Pinterest.",
        "sitelinks": [
            {"title": "Explore", "url": "https://www.pinterest.com/ideas/"},
        ],
    },
    {
        "rank": 22,
        "domain": "stackoverflow.com",
        "url": "https://stackoverflow.com/",
        "title": "Stack Overflow - Where Developers Learn, Share, & Build Careers",
        "description": "Stack Overflow is the largest, most trusted online community for developers to learn, share their programming knowledge, and build their careers.",
        "sitelinks": [
            {"title": "Questions", "url": "https://stackoverflow.com/questions"},
            {"title": "Tags", "url": "https://stackoverflow.com/tags"},
        ],
    },
    {
        "rank": 15,
        "domain": "python.org",
        "url": "https://www.python.org/",
        "title": "Welcome to Python.org",
        "description": "The official home of the Python Programming Language. Downloads, documentation, tutorials, and community packages.",
        "sitelinks": [
            {"title": "Downloads", "url": "https://www.python.org/downloads/"},
            {"title": "Documentation", "url": "https://docs.python.org/3/"},
            {"title": "Python Tutorial", "url": "https://docs.python.org/3/tutorial/"},
            {"title": "PyPI", "url": "https://pypi.org/"},
        ],
    },
    {
        "rank": 23,
        "domain": "docs.python.org",
        "url": "https://docs.python.org/3/",
        "title": "3.13 Documentation — Python",
        "description": "Official Python language reference, standard library documentation, tutorials, and setup guides.",
        "sitelinks": [
            {"title": "The Python Tutorial", "url": "https://docs.python.org/3/tutorial/"},
            {"title": "Library Reference", "url": "https://docs.python.org/3/library/"},
        ],
    },
    {
        "rank": 24,
        "domain": "developer.mozilla.org",
        "url": "https://developer.mozilla.org/en-US/",
        "title": "MDN Web Docs",
        "description": "The MDN Web Docs site provides information about Open Web technologies including HTML, CSS, and APIs for both Web sites and progressive web apps.",
        "sitelinks": [
            {"title": "HTML", "url": "https://developer.mozilla.org/en-US/docs/Web/HTML"},
            {"title": "JavaScript", "url": "https://developer.mozilla.org/en-US/docs/Web/JavaScript"},
            {"title": "CSS", "url": "https://developer.mozilla.org/en-US/docs/Web/CSS"},
        ],
    },
    {
        "rank": 25,
        "domain": "kotlinlang.org",
        "url": "https://kotlinlang.org/",
        "title": "Kotlin Programming Language",
        "description": "Kotlin is a concise, multiplatform, and modern programming language backed by JetBrains and Google for Android.",
        "sitelinks": [
            {"title": "Docs", "url": "https://kotlinlang.org/docs/home.html"},
            {"title": "Kotlin Multiplatform", "url": "https://kotlinlang.org/docs/multiplatform.html"},
        ],
    },
    {
        "rank": 26,
        "domain": "developer.android.com",
        "url": "https://developer.android.com/",
        "title": "Android Developers",
        "description": "The official site for Android app developers. Provides Jetpack Compose, SDK tools, and guides.",
        "sitelinks": [
            {"title": "Jetpack Compose", "url": "https://developer.android.com/compose"},
            {"title": "Android Studio", "url": "https://developer.android.com/studio"},
        ],
    },
    {
        "rank": 27,
        "domain": "huggingface.co",
        "url": "https://huggingface.co/",
        "title": "Hugging Face – The AI community building the future.",
        "description": "Open-source machine learning platform for models, datasets, and AI applications.",
        "sitelinks": [
            {"title": "Models", "url": "https://huggingface.co/models"},
            {"title": "Datasets", "url": "https://huggingface.co/datasets"},
            {"title": "Spaces", "url": "https://huggingface.co/spaces"},
        ],
    },
    {
        "rank": 28,
        "domain": "arxiv.org",
        "url": "https://arxiv.org/",
        "title": "arXiv.org e-Print archive",
        "description": "Open-access archive for nearly 2.4 million scholarly articles in physics, mathematics, computer science, and quantitative biology.",
        "sitelinks": [
            {"title": "Computer Science", "url": "https://arxiv.org/archive/cs"},
            {"title": "Search", "url": "https://arxiv.org/search/"},
        ],
    },
    {
        "rank": 29,
        "domain": "nasa.gov",
        "url": "https://www.nasa.gov/",
        "title": "NASA",
        "description": "Official website of the National Aeronautics and Space Administration. Space exploration, missions, Earth science, and imagery.",
        "sitelinks": [
            {"title": "Missions", "url": "https://www.nasa.gov/nasa-missions/"},
            {"title": "Image of the Day", "url": "https://www.nasa.gov/image-of-the-day/"},
        ],
    },
    {
        "rank": 30,
        "domain": "bbc.com",
        "url": "https://www.bbc.com/",
        "title": "BBC Home - Breaking News, World News, US News, Sports",
        "description": "Visit BBC for trusted reporting on the latest world and US news, sports, business, climate, innovation, culture and much more.",
        "sitelinks": [
            {"title": "News", "url": "https://www.bbc.com/news"},
            {"title": "Sport", "url": "https://www.bbc.com/sport"},
            {"title": "Business", "url": "https://www.bbc.com/business"},
        ],
    },
    {
        "rank": 31,
        "domain": "nytimes.com",
        "url": "https://www.nytimes.com/",
        "title": "The New York Times - Breaking News, US News, World News",
        "description": "Live news, investigations, opinion, photos and video by the journalists of The New York Times.",
        "sitelinks": [
            {"title": "World", "url": "https://www.nytimes.com/section/world"},
            {"title": "Technology", "url": "https://www.nytimes.com/section/technology"},
        ],
    },
    {
        "rank": 32,
        "domain": "reuters.com",
        "url": "https://www.reuters.com/",
        "title": "Reuters | Breaking International News & Views",
        "description": "Find latest news from every corner of the globe at Reuters.com, your online source for breaking international news coverage.",
        "sitelinks": [
            {"title": "Markets", "url": "https://www.reuters.com/markets/"},
            {"title": "Technology", "url": "https://www.reuters.com/technology/"},
        ],
    },
    {
        "rank": 33,
        "domain": "india.gov.in",
        "url": "https://www.india.gov.in/",
        "title": "National Portal of India",
        "description": "Official National Portal of the Government of India providing single-window access to information and services.",
        "sitelinks": [
            {"title": "Services", "url": "https://services.india.gov.in/"},
            {"title": "Government Directory", "url": "https://www.india.gov.in/my-government"},
        ],
    },
    {
        "rank": 34,
        "domain": "pmindia.gov.in",
        "url": "https://www.pmindia.gov.in/en/",
        "title": "Prime Minister of India | Official Portal",
        "description": "Official website of the Prime Minister's Office of India featuring speeches, initiatives, and news updates.",
        "sitelinks": [
            {"title": "News Updates", "url": "https://www.pmindia.gov.in/en/news-updates/"},
            {"title": "Know the PM", "url": "https://www.pmindia.gov.in/en/pms-profile/"},
        ],
    },
    {
        "rank": 35,
        "domain": "isro.gov.in",
        "url": "https://www.isro.gov.in/",
        "title": "ISRO - Indian Space Research Organisation",
        "description": "Official portal of the Indian Space Research Organisation covering Chandrayaan, Aditya-L1, Gaganyaan, and launch vehicles.",
        "sitelinks": [
            {"title": "Missions", "url": "https://www.isro.gov.in/Missions.html"},
        ],
    },
    {
        "rank": 36,
        "domain": "cloudflare.com",
        "url": "https://www.cloudflare.com/",
        "title": "Cloudflare - Connect, protect, and build everywhere",
        "description": "Cloudflare makes websites, apps, and networks faster and more secure with a global edge network.",
        "sitelinks": [
            {"title": "Docs", "url": "https://developers.cloudflare.com/"},
        ],
    },
    {
        "rank": 37,
        "domain": "docker.com",
        "url": "https://www.docker.com/",
        "title": "Docker: Accelerated Container Application Development",
        "description": "Docker helps developers build, share, run, and verify applications anywhere without environment configuration friction.",
        "sitelinks": [
            {"title": "Docker Hub", "url": "https://hub.docker.com/"},
            {"title": "Docs", "url": "https://docs.docker.com/"},
        ],
    },
    {
        "rank": 38,
        "domain": "kubernetes.io",
        "url": "https://kubernetes.io/",
        "title": "Kubernetes",
        "description": "Production-Grade Container Orchestration: automated deployment, scaling, and management of containerized applications.",
        "sitelinks": [
            {"title": "Documentation", "url": "https://kubernetes.io/docs/home/"},
        ],
    },
    {
        "rank": 39,
        "domain": "npmjs.com",
        "url": "https://www.npmjs.com/",
        "title": "npm | Home",
        "description": "Bring the best of open source to you, your team, and your company with the JavaScript package registry.",
        "sitelinks": [],
    },
    {
        "rank": 40,
        "domain": "pypi.org",
        "url": "https://pypi.org/",
        "title": "PyPI · The Python Package Index",
        "description": "The Python Package Index (PyPI) is a repository of software for the Python programming language.",
        "sitelinks": [],
    },
    {
        "rank": 41,
        "domain": "vercel.com",
        "url": "https://vercel.com/",
        "title": "Vercel: Build and deploy the best web experiences",
        "description": "Frontend cloud platform for Next.js, static sites, serverless functions, and instant previews.",
        "sitelinks": [
            {"title": "Docs", "url": "https://vercel.com/docs"},
        ],
    },
    {
        "rank": 42,
        "domain": "stripe.com",
        "url": "https://stripe.com/",
        "title": "Stripe | Financial Infrastructure to Grow Your Revenue",
        "description": "Online payment processing and financial infrastructure for internet businesses.",
        "sitelinks": [
            {"title": "API Docs", "url": "https://docs.stripe.com/"},
        ],
    },
    {
        "rank": 43,
        "domain": "shopify.com",
        "url": "https://www.shopify.com/",
        "title": "Shopify - Start and grow your e-commerce business",
        "description": "Build an online store and sell anywhere with Shopify's commerce platform.",
        "sitelinks": [],
    },
    {
        "rank": 44,
        "domain": "paypal.com",
        "url": "https://www.paypal.com/",
        "title": "PayPal: Digital Wallets, Money Management & Online Payments",
        "description": "Send money, pay online, and manage digital payments securely worldwide with PayPal.",
        "sitelinks": [],
    },
    {
        "rank": 45,
        "domain": "figma.com",
        "url": "https://www.figma.com/",
        "title": "Figma: The Collaborative Interface Design Tool",
        "description": "Design, prototype, and collaborate in real time with Figma.",
        "sitelinks": [],
    },
    {
        "rank": 46,
        "domain": "notion.so",
        "url": "https://www.notion.so/",
        "title": "Notion – Your connected workspace for wiki, docs & projects",
        "description": "Write, plan, organize, and collaborate with Notion.",
        "sitelinks": [],
    },
    {
        "rank": 47,
        "domain": "canva.com",
        "url": "https://www.canva.com/",
        "title": "Canva: Visual Suite for Everyone",
        "description": "Create presentations, social graphics, videos, and websites easily with Canva.",
        "sitelinks": [],
    },
    {
        "rank": 48,
        "domain": "zoom.us",
        "url": "https://zoom.us/",
        "title": "Zoom: One Platform to Connect",
        "description": "Video conferencing, online meetings, team chat, and cloud phone.",
        "sitelinks": [],
    },
    {
        "rank": 49,
        "domain": "slack.com",
        "url": "https://slack.com/",
        "title": "Slack is your productivity platform",
        "description": "Connect teams, tools, and workflows in real time with Slack.",
        "sitelinks": [],
    },
    {
        "rank": 50,
        "domain": "imdb.com",
        "url": "https://www.imdb.com/",
        "title": "IMDb: Ratings, Reviews, and Where to Watch the Best Movies & TV Shows",
        "description": "The world's most popular and authoritative source for movie, TV, and celebrity content.",
        "sitelinks": [
            {"title": "Top 250 Movies", "url": "https://www.imdb.com/chart/top/"},
        ],
    },
    {
        "rank": 51,
        "domain": "who.int",
        "url": "https://www.who.int/",
        "title": "World Health Organization (WHO)",
        "description": "Official portal of the World Health Organization with public health data, guidelines, and outbreak updates.",
        "sitelinks": [],
    },
    {
        "rank": 52,
        "domain": "coursera.org",
        "url": "https://www.coursera.org/",
        "title": "Coursera | Degrees, Certificates, & Free Online Courses",
        "description": "Learn new job skills in online courses from industry leaders and universities.",
        "sitelinks": [],
    },
    {
        "rank": 53,
        "domain": "khanacademy.org",
        "url": "https://www.khanacademy.org/",
        "title": "Khan Academy | Free Online Courses, Lessons & Practice",
        "description": "A nonprofit providing free, world-class education for anyone, anywhere.",
        "sitelinks": [],
    },
    {
        "rank": 54,
        "domain": "openrouter.ai",
        "url": "https://openrouter.ai/",
        "title": "OpenRouter | A unified interface for LLMs",
        "description": "Route requests across hundreds of AI models through a unified OpenAI-compatible API.",
        "sitelinks": [
            {"title": "Models", "url": "https://openrouter.ai/models"},
            {"title": "Docs", "url": "https://openrouter.ai/docs"},
        ],
    },
    {
        "rank": 55,
        "domain": "opensearch.org",
        "url": "https://opensearch.org/",
        "title": "OpenSearch - Open Source Search and Analytics Suite",
        "description": "Community-driven, Apache 2.0-licensed open source search and analytics suite.",
        "sitelinks": [
            {"title": "Documentation", "url": "https://opensearch.org/docs/latest/"},
        ],
    },
    {
        "rank": 56,
        "domain": "sqlite.org",
        "url": "https://www.sqlite.org/",
        "title": "SQLite Home Page",
        "description": "Self-contained, high-reliability, embedded, full-featured, public-domain SQL database engine with FTS5 BM25.",
        "sitelinks": [
            {"title": "FTS5 Extension", "url": "https://www.sqlite.org/fts5.html"},
        ],
    },
]

# High-value crawl frontier categories (tech, open source, science, education, reference, cloud, media)
ADDITIONAL_TRANCO_SEEDS: List[Tuple[int, str]] = [
    (57, "gitlab.com"), (58, "bitbucket.org"), (59, "w3.org"), (60, "ietf.org"),
    (61, "nodejs.org"), (62, "rust-lang.org"), (63, "go.dev"), (64, "typescriptlang.org"),
    (65, "react.dev"), (66, "nextjs.org"), (67, "vuejs.org"), (68, "angular.dev"),
    (69, "svelte.dev"), (70, "tailwindcss.com"), (71, "postgresql.org"), (72, "redis.io"),
    (73, "mongodb.com"), (74, "elastic.co"), (75, "pytorch.org"), (76, "tensorflow.org"),
    (77, "scikit-learn.org"), (78, "numpy.org"), (79, "pandas.pydata.org"), (80, "jupyter.org"),
    (81, "kaggle.com"), (82, "stanford.edu"), (83, "mit.edu"), (84, "harvard.edu"),
    (85, "berkeley.edu"), (86, "ox.ac.uk"), (87, "cam.ac.uk"), (88, "cern.ch"),
    (89, "nature.com"), (90, "science.org"), (91, "ieee.org"), (92, "acm.org"),
    (93, "pubmed.ncbi.nlm.nih.gov"), (94, "nih.gov"), (95, "cdc.gov"), (96, "un.org"),
    (97, "worldbank.org"), (98, "imf.org"), (99, "oecd.org"), (100, "britannica.com"),
    (101, "merriam-webster.com"), (102, "archive.org"), (103, "gutenberg.org"), (104, "openstreetmap.org"),
    (105, "mozilla.org"), (106, "linux.org"), (107, "kernel.org"), (108, "ubuntu.com"),
    (109, "debian.org"), (110, "fedoraproject.org"), (111, "archlinux.org"), (112, "gnu.org"),
    (113, "apache.org"), (114, "nginx.org"), (115, "caddyserver.com"), (116, "grafana.com"),
    (117, "prometheus.io"), (118, "terraform.io"), (119, "ansible.com"), (120, "jenkins.io"),
    (121, "railway.app"), (122, "render.com"), (123, "fly.io"), (124, "digitalocean.com"),
    (125, "linode.com"), (126, "heroku.com"), (127, "supabase.com"), (128, "firebase.google.com"),
    (129, "cloud.google.com"), (130, "aws.amazon.com"), (131, "azure.microsoft.com"), (132, "oracle.com"),
    (133, "ibm.com"), (134, "nvidia.com"), (135, "amd.com"), (136, "intel.com"),
    (137, "qualcomm.com"), (138, "arm.com"), (139, "samsung.com"), (140, "sony.com"),
    (141, "theguardian.com"), (142, "apnews.com"), (143, "npr.org"), (144, "economist.com"),
    (145, "bloomberg.com"), (146, "forbes.com"), (147, "techcrunch.com"), (148, "arstechnica.com"),
    (149, "theverge.com"), (150, "wired.com"), (151, "medium.com"), (152, "substack.com"),
    (153, "dev.to"), (154, "hashnode.com"), (155, "news.ycombinator.com"), (156, "lobste.rs"),
    (157, "producthunt.com"), (158, "dribbble.com"), (159, "behance.net"), (160, "unsplash.com"),
    (161, "pexels.com"), (162, "pixabay.com"), (163, "goodreads.com"), (164, "rottentomatoes.com"),
    (165, "espn.com"), (166, "nba.com"), (167, "fifa.com"), (168, "booking.com"),
    (169, "airbnb.com"), (170, "tripadvisor.com"), (171, "uber.com"), (172, "ebay.com"),
    (173, "etsy.com"), (174, "walmart.com"), (175, "target.com"), (176, "bestbuy.com"),
    (177, "flipkart.com"), (178, "zomato.com"), (179, "swiggy.com"), (180, "razorpay.com"),
    (181, "zerodha.com"), (182, "ndtv.com"), (183, "thehindu.com"), (184, "indianexpress.com"),
    (185, "rbi.org.in"), (186, "ugc.ac.in"), (187, "iitb.ac.in"), (188, "iitd.ac.in"),
    (189, "iisc.ac.in"), (190, "duolingo.com"), (191, "edx.org"), (192, "udemy.com"),
    (193, "codecademy.com"), (194, "freecodecamp.org"), (195, "leetcode.com"), (196, "hackerrank.com"),
    (197, "codeforces.com"), (198, "kaggle.com"), (199, "wolframalpha.com"), (200, "desmos.com"),
    (201, "realpython.com"), (202, "w3schools.com"), (203, "geeksforgeeks.org"), (204, "tutorialspoint.com"),
    (205, "programiz.com"), (206, "javatpoint.com"), (207, "baeldung.com"), (208, "digitalocean.com"),
]

TRANCO_LIST_ZIP_URL = "https://tranco-list.eu/top-1m.csv.zip"
LOCAL_SEEDS_FILE = os.path.join(os.path.dirname(__file__), "seeds_tranco_10k.csv")


def fetch_tranco_top_n(limit: int = 10000, timeout: int = 15) -> List[Tuple[int, str]]:
    """Attempts to download live Top 10,000 Tranco domains from tranco-list.eu."""
    req = urllib.request.Request(
        TRANCO_LIST_ZIP_URL,
        headers={"User-Agent": "NEXUS-Spider/3.0 (+https://nexus.search/bot)"},
    )
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        data = resp.read()
    with zipfile.ZipFile(io.BytesIO(data)) as zf:
        csv_name = zf.namelist()[0]
        with zf.open(csv_name) as f:
            text = io.TextIOWrapper(f, encoding="utf-8", errors="ignore")
            reader = csv.reader(text)
            rows: List[Tuple[int, str]] = []
            for row in reader:
                if len(row) >= 2:
                    try:
                        rank = int(row[0].strip())
                        domain = row[1].strip().lower()
                        if domain and "." in domain:
                            rows.append((rank, domain))
                        if len(rows) >= limit:
                            break
                    except ValueError:
                        continue
            return rows


def save_seeds_csv(rows: List[Tuple[int, str]], path: str = LOCAL_SEEDS_FILE) -> None:
    with open(path, "w", encoding="utf-8", newline="") as f:
        writer = csv.writer(f)
        for rank, domain in rows:
            writer.writerow([rank, domain])


def load_or_build_seed_list(fetch_live: bool = False, limit: int = 10000) -> List[Tuple[int, str]]:
    if fetch_live:
        try:
            rows = fetch_tranco_top_n(limit=limit)
            if len(rows) >= 100:
                save_seeds_csv(rows)
                return rows
        except Exception as e:
            print(f"[Tranco Seed] Live Tranco download skipped ({e}); using bundled seeds.")

    if os.path.exists(LOCAL_SEEDS_FILE):
        rows = []
        with open(LOCAL_SEEDS_FILE, "r", encoding="utf-8") as f:
            reader = csv.reader(f)
            for row in reader:
                if len(row) >= 2:
                    try:
                        rows.append((int(row[0]), row[1].strip().lower()))
                    except ValueError:
                        continue
        if rows:
            return rows[:limit]

    rows = [(s["rank"], s["domain"]) for s in VERIFIED_FLAGSHIP_SITES] + ADDITIONAL_TRANCO_SEEDS
    save_seeds_csv(rows)
    return rows


def bootstrap_database(db_path: str = "", fetch_live: bool = False) -> Dict[str, int]:
    actual_path = init_db(db_path or None)
    conn = connect_sync(actual_path)
    now_iso = datetime.utcnow().isoformat()
    now_ms = int(time.time() * 1000)

    docs_indexed = 0
    queued = 0
    try:
        conn.execute("BEGIN")
        for site in VERIFIED_FLAGSHIP_SITES:
            domain = site["domain"]
            url = site["url"]
            body_text = f"{site['title']} {site['description']} Official website {domain}"
            content_hash = hashlib.sha256(body_text.encode("utf-8")).hexdigest()
            is_wiki = "wikipedia.org" in domain or "wikimedia.org" in domain
            res = upsert_document(
                conn,
                {
                    "id": f"tranco_{site['rank']}_{domain.replace('.', '_')}",
                    "url": url,
                    "canonical_url": url,
                    "domain": domain,
                    "title": site["title"],
                    "description": site["description"],
                    "headings": site["title"],
                    "body_text": body_text,
                    "favicon_url": f"https://www.google.com/s2/favicons?sz=64&domain={domain}",
                    "site_name": site["title"].split(" - ")[0].split(" | ")[0].strip(),
                    "language": "en",
                    "content_hash": content_hash,
                    "http_status": 200,
                    "tranco_rank": site["rank"],
                    "pagerank": 0.5 if is_wiki else max(1.5, round(10.0 - site["rank"] * 0.12, 2)),
                    "inbound_links": 5 if is_wiki else max(5, 120 - site["rank"] * 2),
                    "is_spam": 0,
                    "sitelinks": site.get("sitelinks", []),
                    "crawled_at": now_iso,
                },
            )
            if res in ("INDEXED", "UPDATED"):
                docs_indexed += 1

        seed_rows = load_or_build_seed_list(fetch_live=fetch_live, limit=10000)
        for rank, domain in seed_rows:
            url = f"https://www.{domain}/" if domain.count(".") == 1 and not domain.startswith("www.") else f"https://{domain}/"
            priority = max(1.0, round(100.0 - (rank ** 0.35), 2))
            cur = conn.execute(
                """
                INSERT OR IGNORE INTO crawl_queue (
                    url, domain, priority, depth, status, retries, next_retry_at,
                    source, discovered_at, updated_at
                ) VALUES (?, ?, ?, 0, 'PENDING', 0, 0, 'tranco_seed', ?, ?)
                """,
                (url, domain, priority, now_ms, now_ms),
            )
            if cur.rowcount:
                queued += 1

        set_stat(conn, "tranco_seed_count", len(seed_rows))
        set_stat(conn, "last_seed_at", now_iso)
        conn.execute("COMMIT")
    except Exception:
        conn.execute("ROLLBACK")
        raise
    finally:
        conn.close()

    return {"documents_upserted": docs_indexed, "queue_added": queued}


if __name__ == "__main__":
    import argparse

    parser = argparse.ArgumentParser(description="NEXUS Tranco Top 10k Database Seeder")
    parser.add_argument("--fetch-live", action="store_true", help="Download live Top 10,000 list from tranco-list.eu")
    args = parser.parse_args()
    summary = bootstrap_database(fetch_live=args.fetch_live)
    print(f"[Tranco Seed] Complete: {summary}")
