export interface Sitelink {
  title: string;
  url: string;
}

export interface ProductItem {
  id: string;
  title: string;
  priceText: string;
  priceAmount?: number;
  currency?: string;
  imageUrl: string;
  productUrl: string;
  storeName: string;
  storeDomain: string;
  storeLogoUrl: string;
  rating?: number;
  reviewCount?: number;
  deliveryInfo?: string;
  inStock?: boolean;
}

export interface PersonaPhoto {
  url: string;
  credit: string;
  license: string;
  sourcePage?: string;
}

export interface PersonaNewsItem {
  title: string;
  url: string;
  publisher: string;
  source?: string;
  publishedAt: string;
  thumbnailUrl?: string;
}

export interface PersonaDiscussionItem {
  title?: string;
  snippet: string;
  source: string;
  domain?: string;
  url: string;
}

export interface RelatedPersonItem {
  id: string;
  name: string;
  subtitle: string;
  query?: string;
  imageUrl: string;
  photoUrl?: string;
}

export interface KnowledgePanelPerson {
  id: string;
  slug: string;
  fullName: string;
  subtitle: string;
  category: string;
  verified: boolean;
  emailVerified: boolean;
  claimed: boolean;
  verificationSource: string;
  verificationToken?: string;
  ownerUserId?: string;
  ownerEmail?: string;
  photos: PersonaPhoto[];
  dateOfBirth: string;
  dob?: string;
  isDeceased: boolean;
  dateOfDeath: string;
  dod?: string;
  ageYears?: number;
  age?: number;
  city: string;
  nationality: string;
  spouseOrFamily: string;
  height: string;
  knownFor: string;
  bio: string;
  website: string;
  sourceLabel: string;
  sourceUrl: string;
  socialLinks: Record<string, string>;
  discussions: PersonaDiscussionItem[];
  latestNews: PersonaNewsItem[];
  relatedPeople: RelatedPersonItem[];
  moderationStatus?: string;
  lastUpdated: string;
  updatedAt?: number;
  canClaim: boolean;
}

export interface ProviderDocument {
  id: string;
  url: string;
  canonicalUrl: string;
  title: string;
  snippet: string;
  domain: string;
  score: number;
  crawledAt: string;
  category: "All" | "Images" | "News" | "Videos" | "Websites";
  language: string;
  source: string;
  isExternallySourced: boolean;
  metadataBadge?: string;
  faviconUrl?: string;
  imageUrl?: string;
  thumbnailUrl?: string;
  width?: number;
  height?: number;
  altText?: string;
  license?: string;
  credit?: string;
  duration?: string;
  channel?: string;
  views?: string;
  publisher?: string;
  publishedAt?: string;
  isNavigational?: boolean;
  sitelinks?: Sitelink[];
}

export interface SearchProvider {
  name: string;
  category: "All" | "Images" | "News" | "Videos" | "Websites";
  isConfigured(): boolean;
  search(query: string, page?: number, limit?: number): Promise<ProviderDocument[]>;
}
