import crypto from "crypto";
import fs from "fs";
import path from "path";
import { DatabaseSync } from "node:sqlite";
import {
  KnowledgePanelPerson,
  PersonaDiscussionItem,
  PersonaNewsItem,
  PersonaPhoto,
  RelatedPersonItem
} from "../providers/types";
import { SqliteFts5Index } from "../db/sqliteIndex";
import { NewsSearchProvider } from "../providers/newsProvider";
import { isUnsafeFetchHost } from "../providers/productProvider";
import { decodeHtmlEntities } from "../db/brandRegistry";

const UPLOAD_DIR = path.resolve(__dirname, "../../uploads/personas");
const COPYRIGHTED_CREDIT_REGEX = /\b(getty|alamy|shutterstock|istock|reuters|afp|associated press|corbis)\b/i;

export function computeAgeYears(dob: string, isDeceased: boolean, dod: string): number | undefined {
  if (!dob || dob.trim().length < 4) return undefined;
  const birth = new Date(dob.trim());
  if (Number.isNaN(birth.getTime())) {
    const yr = parseInt(dob.slice(0, 4), 10);
    if (!Number.isFinite(yr)) return undefined;
    const endYr = isDeceased && dod.length >= 4 ? parseInt(dod.slice(0, 4), 10) : new Date().getUTCFullYear();
    return Math.max(0, endYr - yr);
  }
  const end = isDeceased && dod ? new Date(dod.trim()) : new Date();
  const ref = Number.isNaN(end.getTime()) ? new Date() : end;
  let age = ref.getUTCFullYear() - birth.getUTCFullYear();
  const mDiff = ref.getUTCMonth() - birth.getUTCMonth();
  if (mDiff < 0 || (mDiff === 0 && ref.getUTCDate() < birth.getUTCDate())) {
    age--;
  }
  return age >= 0 && age < 140 ? age : undefined;
}

function slugifyName(name: string): string {
  return name
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 64) || `person-${Date.now()}`;
}

export class PersonaService {
  private db: DatabaseSync;
  private newsProvider = new NewsSearchProvider();

  constructor(private sqliteIndex: SqliteFts5Index) {
    this.db = sqliteIndex.getDatabase();
    if (!fs.existsSync(UPLOAD_DIR)) {
      fs.mkdirSync(UPLOAD_DIR, { recursive: true });
    }
    this.seedInitialNotables();
  }

  public getUploadDir(): string {
    return UPLOAD_DIR;
  }

  private seedInitialNotables() {
    // Seed key India-first & global notable profiles backed by Wikimedia Commons CC photos
    // (crawler/wikidata_personas.py also expands this catalog continuously via Wikidata SPARQL)
    const verifiedThumbById: Record<string, string> = {
      "person-virat-kohli":
        "https://thumb.wikimedia.org/wikipedia/commons/thumb/e/ef/Virat_Kohli_during_the_India_vs_Aus_4th_Test_match_at_Narendra_Modi_Stadium_on_09_March_2023.jpg/500px-Virat_Kohli_during_the_India_vs_Aus_4th_Test_match_at_Narendra_Modi_Stadium_on_09_March_2023.jpg",
      "person-narendra-modi":
        "https://thumb.wikimedia.org/wikipedia/commons/thumb/5/5f/The_official_portrait_of_Shri_Narendra_Modi%2C_the_Prime_Minister_of_the_Republic_of_India.jpg/500px-The_official_portrait_of_Shri_Narendra_Modi%2C_the_Prime_Minister_of_the_Republic_of_India.jpg",
      "person-sachin-tendulkar":
        "https://thumb.wikimedia.org/wikipedia/commons/thumb/3/3e/The_cricket_legend_Sachin_Tendulkar_at_the_Oval_Maidan_in_Mumbai_During_the_Duke_and_Duchess_of_Cambridge_Visit%2826271019082%29.jpg/500px-The_cricket_legend_Sachin_Tendulkar_at_the_Oval_Maidan_in_Mumbai_During_the_Duke_and_Duchess_of_Cambridge_Visit%2826271019082%29.jpg",
      "person-sundar-pichai":
        "https://thumb.wikimedia.org/wikipedia/commons/thumb/c/c3/Sundar_Pichai_-_2023_%28cropped%29.jpg/500px-Sundar_Pichai_-_2023_%28cropped%29.jpg",
      "person-apj-abdul-kalam":
        "https://thumb.wikimedia.org/wikipedia/commons/thumb/6/6e/A._P._J._Abdul_Kalam.jpg/500px-A._P._J._Abdul_Kalam.jpg",
      "person-rohit-sharma":
        "https://thumb.wikimedia.org/wikipedia/commons/thumb/1/1e/Prime_Minister_Of_Bharat_Shri_Narendra_Damodardas_Modi_with_Shri_Rohit_Gurunath_Sharma_%28Cropped%29.jpg/500px-Prime_Minister_Of_Bharat_Shri_Narendra_Damodardas_Modi_with_Shri_Rohit_Gurunath_Sharma_%28Cropped%29.jpg",
      "person-ms-dhoni":
        "https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d5/MS_Dhoni_%28Prabhav_%2723_-_RiGI_2023%29.jpg/500px-MS_Dhoni_%28Prabhav_%2723_-_RiGI_2023%29.jpg",
      "person-shah-rukh-khan":
        "https://thumb.wikimedia.org/wikipedia/commons/thumb/6/6e/Shah_Rukh_Khan_graces_the_launch_of_the_new_Santro.jpg/500px-Shah_Rukh_Khan_graces_the_launch_of_the_new_Santro.jpg",
      "person-ratan-tata":
        "https://thumb.wikimedia.org/wikipedia/commons/thumb/1/18/Shri_Ratan_Naval_Tata.jpg/500px-Shri_Ratan_Naval_Tata.jpg",
      "person-elon-musk":
        "https://thumb.wikimedia.org/wikipedia/commons/thumb/6/69/Elon_Musk_-_54820081119_%283x4_cropped%2C_Rule_of_thirds%29.jpg/500px-Elon_Musk_-_54820081119_%283x4_cropped%2C_Rule_of_thirds%29.jpg"
    };

    const countRow = this.db.prepare("SELECT COUNT(*) as cnt FROM persons").get() as any;
    if (Number(countRow?.cnt || 0) > 0) {
      // Auto-heal unclaimed seeded rows carrying broken or unresized Wikimedia URLs
      const existingRows = this.db
        .prepare("SELECT id, photos_json FROM persons WHERE claimed = 0")
        .all() as any[];
      const updateStmt = this.db.prepare("UPDATE persons SET photos_json = ? WHERE id = ?");
      for (const r of existingRows) {
        const replacementUrl = verifiedThumbById[String(r.id)];
        if (!replacementUrl) continue;
        const pj = String(r.photos_json || "");
        if (
          !pj ||
          pj === "[]" ||
          pj.includes("Shah_Rukh_Khan_grace_the_launch") ||
          pj.includes("Special:FilePath/") ||
          (pj.includes("upload.wikimedia.org") && !pj.includes("/thumb/"))
        ) {
          updateStmt.run(
            JSON.stringify([
              {
                url: replacementUrl,
                credit: "Wikimedia Commons",
                license: "CC / Wikimedia Commons"
              }
            ]),
            String(r.id)
          );
        }
      }
      return;
    }

    const now = Date.now();
    const seeds = [
      {
        id: "person-virat-kohli",
        slug: "virat-kohli",
        fullName: "Virat Kohli",
        subtitle: "Indian cricketer",
        category: "Athlete",
        wikidataQid: "Q213854",
        dob: "1988-11-05",
        city: "New Delhi",
        nationality: "India",
        spouseOrFamily: "Anushka Sharma (m. 2017)",
        height: "1.75 m (5 ft 9 in)",
        knownFor: "Indian international cricketer and former all-format captain",
        bio: "Virat Kohli is an Indian international cricketer and former all-format captain of the Indian national team. He is a right-handed batter and one of the leading run-scorers in international cricket.",
        website: "https://en.wikipedia.org/wiki/Virat_Kohli",
        sourceLabel: "Wikipedia (CC BY-SA)",
        sourceUrl: "https://en.wikipedia.org/wiki/Virat_Kohli",
        photos: [
          {
            url: verifiedThumbById["person-virat-kohli"],
            credit: "Wikimedia Commons",
            license: "CC BY 4.0",
            sourcePage: "https://commons.wikimedia.org/wiki/File:Virat_Kohli_during_the_India_vs_Aus_4th_Test_match_at_Narendra_Modi_Stadium_on_09_March_2023.jpg"
          }
        ],
        socialLinks: {
          Instagram: "https://www.instagram.com/virat.kohli/",
          X: "https://x.com/imVkohli"
        }
      },
      {
        id: "person-narendra-modi",
        slug: "narendra-modi",
        fullName: "Narendra Modi",
        subtitle: "Prime Minister of India",
        category: "Politician",
        wikidataQid: "Q1058",
        dob: "1950-09-17",
        city: "New Delhi",
        nationality: "India",
        spouseOrFamily: "Jashodaben Modi",
        height: "1.70 m",
        knownFor: "14th Prime Minister of India",
        bio: "Narendra Damodardas Modi is an Indian politician who has served as the Prime Minister of India since May 2014 and Member of Parliament for Varanasi.",
        website: "https://www.pmindia.gov.in/",
        sourceLabel: "Wikipedia (CC BY-SA)",
        sourceUrl: "https://en.wikipedia.org/wiki/Narendra_Modi",
        photos: [
          {
            url: verifiedThumbById["person-narendra-modi"],
            credit: "Prime Minister's Office, India",
            license: "GODL-India / Wikimedia Commons",
            sourcePage: "https://commons.wikimedia.org/wiki/File:The_official_portrait_of_Shri_Narendra_Modi,_the_Prime_Minister_of_the_Republic_of_India.jpg"
          }
        ],
        socialLinks: {
          X: "https://x.com/narendramodi",
          YouTube: "https://www.youtube.com/@NarendraModi"
        }
      },
      {
        id: "person-sachin-tendulkar",
        slug: "sachin-tendulkar",
        fullName: "Sachin Tendulkar",
        subtitle: "Former Indian cricketer",
        category: "Athlete",
        wikidataQid: "Q9488",
        dob: "1973-04-24",
        city: "Mumbai",
        nationality: "India",
        spouseOrFamily: "Anjali Tendulkar",
        height: "1.65 m",
        knownFor: "All-time leading international cricket run scorer",
        bio: "Sachin Ramesh Tendulkar is an Indian former international cricketer who captained the Indian national team and holds numerous batting records.",
        website: "https://en.wikipedia.org/wiki/Sachin_Tendulkar",
        sourceLabel: "Wikipedia (CC BY-SA)",
        sourceUrl: "https://en.wikipedia.org/wiki/Sachin_Tendulkar",
        photos: [
          {
            url: verifiedThumbById["person-sachin-tendulkar"],
            credit: "Wikimedia Commons Contributor",
            license: "CC BY-SA",
            sourcePage: "https://commons.wikimedia.org/wiki/File:Sachin-Tendulkar.jpg"
          }
        ],
        socialLinks: {
          X: "https://x.com/sachin_rt",
          Instagram: "https://www.instagram.com/sachintendulkar/"
        }
      },
      {
        id: "person-sundar-pichai",
        slug: "sundar-pichai",
        fullName: "Sundar Pichai",
        subtitle: "Chief Executive Officer of Alphabet and Google",
        category: "Business",
        wikidataQid: "Q3503829",
        dob: "1972-06-10",
        city: "Mountain View",
        nationality: "United States, India",
        spouseOrFamily: "Anjali Pichai",
        height: "1.80 m",
        knownFor: "CEO of Google and Alphabet Inc.",
        bio: "Pichai Sundararajan, better known as Sundar Pichai, is an Indian-born American business executive serving as the CEO of Alphabet Inc. and Google.",
        website: "https://blog.google/",
        sourceLabel: "Wikipedia (CC BY-SA)",
        sourceUrl: "https://en.wikipedia.org/wiki/Sundar_Pichai",
        photos: [
          {
            url: verifiedThumbById["person-sundar-pichai"],
            credit: "Wikimedia Commons",
            license: "Public Domain / Wikimedia Commons",
            sourcePage: "https://commons.wikimedia.org/wiki/File:Sundar_Pichai_-_2023_(cropped).jpg"
          }
        ],
        socialLinks: {
          X: "https://x.com/sundarpichai"
        }
      },
      {
        id: "person-apj-abdul-kalam",
        slug: "a-p-j-abdul-kalam",
        fullName: "A. P. J. Abdul Kalam",
        subtitle: "11th President of India & aerospace scientist",
        category: "Scientist",
        wikidataQid: "Q9513",
        dob: "1931-10-15",
        isDeceased: true,
        dod: "2015-07-27",
        city: "Rameswaram",
        nationality: "India",
        spouseOrFamily: "",
        height: "",
        knownFor: "Aerospace scientist, Missile Man of India, 11th President",
        bio: "Avul Pakir Jainulabdeen Abdul Kalam was an Indian aerospace scientist and statesman who served as the 11th President of India from 2002 to 2007.",
        website: "https://en.wikipedia.org/wiki/A._P._J._Abdul_Kalam",
        sourceLabel: "Wikipedia (CC BY-SA)",
        sourceUrl: "https://en.wikipedia.org/wiki/A._P._J._Abdul_Kalam",
        photos: [
          {
            url: verifiedThumbById["person-apj-abdul-kalam"],
            credit: "Press Information Bureau",
            license: "GODL-India / Wikimedia Commons",
            sourcePage: "https://commons.wikimedia.org/wiki/File:A._P._J._Abdul_Kalam.jpg"
          }
        ],
        socialLinks: {}
      },
      {
        id: "person-rohit-sharma",
        slug: "rohit-sharma",
        fullName: "Rohit Sharma",
        subtitle: "Indian cricketer",
        category: "Athlete",
        wikidataQid: "Q3522427",
        dob: "1987-04-30",
        city: "Mumbai",
        nationality: "India",
        spouseOrFamily: "Ritika Sajdeh",
        height: "1.73 m",
        knownFor: "Indian international cricketer and ODI/Test captain",
        bio: "Rohit Gurunath Sharma is an Indian international cricketer known for holding the record for the highest individual score in One Day Internationals.",
        website: "https://en.wikipedia.org/wiki/Rohit_Sharma",
        sourceLabel: "Wikipedia (CC BY-SA)",
        sourceUrl: "https://en.wikipedia.org/wiki/Rohit_Sharma",
        photos: [
          {
            url: verifiedThumbById["person-rohit-sharma"],
            credit: "Prime Minister's Office, India",
            license: "GODL-India / Wikimedia Commons",
            sourcePage: "https://commons.wikimedia.org/wiki/File:Prime_Minister_Of_Bharat_Shri_Narendra_Damodardas_Modi_with_Shri_Rohit_Gurunath_Sharma_(Cropped).jpg"
          }
        ],
        socialLinks: {
          Instagram: "https://www.instagram.com/rohitsharma45/",
          X: "https://x.com/ImRo45"
        }
      },
      {
        id: "person-ms-dhoni",
        slug: "ms-dhoni",
        fullName: "MS Dhoni",
        subtitle: "Indian cricketer",
        category: "Athlete",
        wikidataQid: "Q470774",
        dob: "1981-07-07",
        city: "Ranchi",
        nationality: "India",
        spouseOrFamily: "Sakshi Dhoni",
        height: "1.75 m",
        knownFor: "Former Indian cricket captain & wicket-keeper",
        bio: "Mahendra Singh Dhoni is a former Indian cricketer and captain of the Indian national cricket team across all formats.",
        website: "https://en.wikipedia.org/wiki/MS_Dhoni",
        sourceLabel: "Wikipedia (CC BY-SA)",
        sourceUrl: "https://en.wikipedia.org/wiki/MS_Dhoni",
        photos: [
          {
            url: verifiedThumbById["person-ms-dhoni"],
            credit: "Wikimedia Commons",
            license: "CC BY-SA 4.0",
            sourcePage: "https://commons.wikimedia.org/wiki/File:MS_Dhoni_(Prabhav_%2723_-_RiGI_2023).jpg"
          }
        ],
        socialLinks: {}
      },
      {
        id: "person-shah-rukh-khan",
        slug: "shah-rukh-khan",
        fullName: "Shah Rukh Khan",
        subtitle: "Indian actor and film producer",
        category: "Actor",
        wikidataQid: "Q9535",
        dob: "1965-11-02",
        city: "Mumbai",
        nationality: "India",
        spouseOrFamily: "Gauri Khan",
        height: "1.73 m",
        knownFor: "Hindi cinema actor and film producer",
        bio: "Shah Rukh Khan is an Indian actor and film producer who works in Hindi cinema, having appeared in over 100 films.",
        website: "https://en.wikipedia.org/wiki/Shah_Rukh_Khan",
        sourceLabel: "Wikipedia (CC BY-SA)",
        sourceUrl: "https://en.wikipedia.org/wiki/Shah_Rukh_Khan",
        photos: [
          {
            url: verifiedThumbById["person-shah-rukh-khan"],
            credit: "Bollywood Hungama",
            license: "CC BY 3.0",
            sourcePage: "https://commons.wikimedia.org/wiki/File:Shah_Rukh_Khan_graces_the_launch_of_the_new_Santro.jpg"
          }
        ],
        socialLinks: {
          X: "https://x.com/iamsrk"
        }
      },
      {
        id: "person-ratan-tata",
        slug: "ratan-tata",
        fullName: "Ratan Tata",
        subtitle: "Indian industrialist & philanthropist",
        category: "Business",
        wikidataQid: "Q362834",
        dob: "1937-12-28",
        isDeceased: true,
        dod: "2024-10-09",
        city: "Mumbai",
        nationality: "India",
        spouseOrFamily: "",
        height: "",
        knownFor: "Former Chairman of Tata Sons & Tata Group",
        bio: "Ratan Naval Tata was an Indian industrialist and philanthropist who served as chairman of Tata Group and Tata Sons.",
        website: "https://en.wikipedia.org/wiki/Ratan_Tata",
        sourceLabel: "Wikipedia (CC BY-SA)",
        sourceUrl: "https://en.wikipedia.org/wiki/Ratan_Tata",
        photos: [
          {
            url: verifiedThumbById["person-ratan-tata"],
            credit: "Wikimedia Commons",
            license: "CC BY-SA 2.0",
            sourcePage: "https://commons.wikimedia.org/wiki/File:Shri_Ratan_Naval_Tata.jpg"
          }
        ],
        socialLinks: {}
      },
      {
        id: "person-elon-musk",
        slug: "elon-musk",
        fullName: "Elon Musk",
        subtitle: "Businessperson, CEO of Tesla and SpaceX",
        category: "Business",
        wikidataQid: "Q317521",
        dob: "1971-06-28",
        city: "Austin",
        nationality: "United States, Canada, South Africa",
        spouseOrFamily: "",
        height: "1.88 m",
        knownFor: "CEO of Tesla, SpaceX, and founder of xAI",
        bio: "Elon Reeve Musk is a businessman known for his leadership of Tesla, SpaceX, and X.",
        website: "https://en.wikipedia.org/wiki/Elon_Musk",
        sourceLabel: "Wikipedia (CC BY-SA)",
        sourceUrl: "https://en.wikipedia.org/wiki/Elon_Musk",
        photos: [
          {
            url: verifiedThumbById["person-elon-musk"],
            credit: "Duncan.hull / Royal Society",
            license: "CC BY-SA 3.0",
            sourcePage: "https://commons.wikimedia.org/wiki/File:Elon_Musk_-_54820081119_(3x4_cropped,_Rule_of_thirds).jpg"
          }
        ],
        socialLinks: { X: "https://x.com/elonmusk" }
      }
    ];

    const stmt = this.db.prepare(`
      INSERT OR IGNORE INTO persons (
        id, slug, full_name, subtitle, category, owner_email, owner_user_id,
        email_verified, verified, claimed, verification_source, verification_token,
        wikidata_qid, photos_json, dob, is_deceased, dod, city, nationality,
        spouse_or_family, height, known_for, bio, website, source_label, source_url,
        social_links_json, consent_accepted, created_at, updated_at
      ) VALUES (?, ?, ?, ?, ?, '', '', 0, 1, 0, 'wikidata_verified', '', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?)
    `);

    for (const s of seeds) {
      stmt.run(
        s.id,
        s.slug,
        s.fullName,
        s.subtitle,
        s.category,
        s.wikidataQid,
        JSON.stringify(s.photos),
        s.dob,
        s.isDeceased ? 1 : 0,
        s.dod || "",
        s.city,
        s.nationality,
        s.spouseOrFamily,
        s.height,
        s.knownFor,
        s.bio,
        s.website,
        s.sourceLabel,
        s.sourceUrl,
        JSON.stringify(s.socialLinks),
        now,
        now
      );
    }
  }

  private rowToPerson(row: any, extras?: {
    discussions?: PersonaDiscussionItem[];
    latestNews?: PersonaNewsItem[];
    relatedPeople?: RelatedPersonItem[];
  }): KnowledgePanelPerson {
    let photos: PersonaPhoto[] = [];
    try {
      const parsed = JSON.parse(String(row.photos_json || "[]"));
      if (Array.isArray(parsed)) {
        photos = parsed.filter((p) => p && typeof p.url === "string" && !COPYRIGHTED_CREDIT_REGEX.test(p.credit || ""));
      }
    } catch {}

    let socialLinks: Record<string, string> = {};
    try {
      const parsed = JSON.parse(String(row.social_links_json || "{}"));
      if (parsed && typeof parsed === "object") socialLinks = parsed;
    } catch {}

    const dob = String(row.dob || "");
    const dod = String(row.dod || "");
    const isDeceased = Number(row.is_deceased) === 1;
    const verified = Number(row.verified) === 1;
    const claimed = Number(row.claimed) === 1;
    const age = computeAgeYears(dob, isDeceased, dod);
    const verSource = String(row.verification_source || (verified ? "verified" : "community"));

    return {
      id: String(row.id),
      slug: String(row.slug),
      fullName: decodeHtmlEntities(String(row.full_name)),
      subtitle: decodeHtmlEntities(String(row.subtitle || row.category || "")),
      category: String(row.category || "Public Figure"),
      verified,
      emailVerified: Number(row.email_verified) === 1,
      claimed,
      verificationSource: verSource,
      verificationToken: String(row.verification_token || ""),
      ownerUserId: String(row.owner_user_id || ""),
      ownerEmail: String(row.owner_email || ""),
      photos,
      dateOfBirth: dob,
      dob,
      isDeceased,
      dateOfDeath: dod,
      dod,
      ageYears: age,
      age,
      city: decodeHtmlEntities(String(row.city || "")),
      nationality: decodeHtmlEntities(String(row.nationality || "")),
      spouseOrFamily: decodeHtmlEntities(String(row.spouse_or_family || "")),
      height: String(row.height || ""),
      knownFor: decodeHtmlEntities(String(row.known_for || "")),
      bio: decodeHtmlEntities(String(row.bio || "")),
      website: String(row.website || ""),
      sourceLabel: String(row.source_label || "NEXUS Persona"),
      sourceUrl: String(row.source_url || row.website || "https://personality.shivonex.com"),
      socialLinks,
      discussions: extras?.discussions || [],
      latestNews: extras?.latestNews || [],
      relatedPeople: extras?.relatedPeople || [],
      moderationStatus: verSource.startsWith("rejected:") ? "REJECTED" : verified ? "APPROVED" : "PENDING",
      lastUpdated: new Date(Number(row.updated_at || Date.now())).toISOString().split("T")[0],
      updatedAt: Number(row.updated_at || Date.now()),
      canClaim: !claimed || !row.owner_user_id
    };
  }

  public saveUploadedPhoto(base64Data: string, mimeType: string = "image/jpeg"): { url: string; filename: string } {
    const cleanBase64 = base64Data.replace(/^data:image\/[a-zA-Z0-9+.-]+;base64,/, "").trim();
    const buf = Buffer.from(cleanBase64, "base64");
    if (buf.length === 0 || buf.length > 5 * 1024 * 1024) {
      throw new Error("Photo size must be between 1 byte and 5 MB.");
    }
    const ext = mimeType.includes("png") ? "png" : mimeType.includes("webp") ? "webp" : "jpg";
    const filename = `persona_${Date.now()}_${crypto.randomBytes(6).toString("hex")}.${ext}`;
    const safePath = path.resolve(UPLOAD_DIR, filename);
    if (!safePath.startsWith(UPLOAD_DIR + path.sep)) {
      throw new Error("Invalid file path.");
    }
    fs.writeFileSync(safePath, buf);
    return { filename, url: `/media/personas/${filename}` };
  }

  public listPersonas(query: string = "", limit: number = 30, ownerUserId: string = ""): KnowledgePanelPerson[] {
    const clean = query.trim().toLowerCase();
    const owner = ownerUserId.trim();
    try {
      if (owner && !clean) {
        const rows = this.db
          .prepare("SELECT * FROM persons WHERE owner_user_id = ? ORDER BY updated_at DESC LIMIT ?")
          .all(owner, limit) as any[];
        return rows.map((r) => this.rowToPerson(r));
      }

      if (!clean) {
        const rows = this.db
          .prepare("SELECT * FROM persons ORDER BY claimed DESC, updated_at DESC, verified DESC LIMIT ?")
          .all(limit) as any[];
        return rows.map((r) => this.rowToPerson(r));
      }

      const tokens = clean.replace(/[^a-z0-9\s]/g, " ").split(/\s+/).filter(Boolean);
      let rows: any[] = [];
      if (tokens.length > 0) {
        const fts = tokens.map((t) => `"${t}"*`).join(" OR ");
        rows = this.db
          .prepare(`
            SELECT p.*, -bm25(persons_fts, 10.0, 5.0, 4.0, 2.0, 2.0, 1.0) AS score
            FROM persons_fts
            JOIN persons p ON p.id = persons_fts.person_id
            WHERE persons_fts MATCH ? ${owner ? "AND p.owner_user_id = ?" : ""}
            ORDER BY p.claimed DESC, p.updated_at DESC, p.verified DESC, score DESC
            LIMIT ?
          `)
          .all(...(owner ? [fts, owner, limit] : [fts, limit])) as any[];
      }
      if (rows.length === 0) {
        rows = this.db
          .prepare(`
            SELECT * FROM persons
            WHERE (lower(full_name) LIKE ? OR lower(known_for) LIKE ? OR lower(category) LIKE ?)
            ${owner ? "AND owner_user_id = ?" : ""}
            ORDER BY claimed DESC, updated_at DESC, verified DESC
            LIMIT ?
          `)
          .all(...(owner ? [`%${clean}%`, `%${clean}%`, `%${clean}%`, owner, limit] : [`%${clean}%`, `%${clean}%`, `%${clean}%`, limit])) as any[];
      }
      return rows.map((r) => this.rowToPerson(r));
    } catch {
      return [];
    }
  }

  public getPersonaByIdOrSlug(idOrSlug: string): KnowledgePanelPerson | null {
    const clean = idOrSlug.trim();
    if (!clean) return null;
    try {
      const row = this.db
        .prepare("SELECT * FROM persons WHERE id = ? OR slug = ? LIMIT 1")
        .get(clean, clean) as any;
      if (!row) return null;
      return this.rowToPerson(row);
    } catch {
      return null;
    }
  }

  /**
   * Keyless live lookup on Wikipedia + Wikidata when a user searches for a person
   * not yet cached in local `persons`. Never uses paid APIs or copyrighted photos.
   */
  private async fetchKeylessPersonFromWikidata(query: string): Promise<KnowledgePanelPerson | null> {
    const clean = query.trim();
    if (clean.split(/\s+/).length > 5 || clean.length < 3) return null;
    // Skip clearly non-person technical/shopping queries
    if (/\b(best|under|buy|price|tutorial|download|install|error|code|missile|shoes|laptop|phone)\b/i.test(clean)) {
      return null;
    }
    const ua = { "User-Agent": "NEXUS-Persona/4.0 (https://nexus.search)" };
    try {
      const wdUrl =
        `https://www.wikidata.org/w/api.php?action=wbsearchentities&search=${encodeURIComponent(clean)}` +
        `&language=en&limit=3&format=json`;
      const wdRes = await fetch(wdUrl, { headers: ua, signal: AbortSignal.timeout(2800) });
      if (!wdRes.ok) return null;
      const wdData: any = await wdRes.json();
      const hit = wdData?.search?.[0];
      if (!hit?.id) return null;

      const qid = String(hit.id);
      const entRes = await fetch(
        `https://www.wikidata.org/w/api.php?action=wbgetentities&ids=${encodeURIComponent(qid)}&props=claims|labels|descriptions|sitelinks&languages=en&format=json`,
        { headers: ua, signal: AbortSignal.timeout(2800) }
      );
      if (!entRes.ok) return null;
      const entJson: any = await entRes.json();
      const ent = entJson?.entities?.[qid];
      if (!ent) return null;

      // Verify entity is a human (P31 = Q5)
      const instanceClaims: any[] = ent?.claims?.P31 || [];
      const isHuman = instanceClaims.some((c) => c?.mainsnak?.datavalue?.value?.id === "Q5");
      if (!isHuman) return null;

      const label = String(ent?.labels?.en?.value || clean);
      const desc = String(ent?.descriptions?.en?.value || "Public figure");
      const wikiTitle = String(ent?.sitelinks?.enwiki?.title || label);

      // Wikipedia REST summary (CC BY-SA)
      let bio = desc;
      let sourceUrl = `https://en.wikipedia.org/wiki/${encodeURIComponent(wikiTitle.replace(/ /g, "_"))}`;
      let wpThumb = "";
      try {
        const sumRes = await fetch(
          `https://en.wikipedia.org/api/rest_v1/page/summary/${encodeURIComponent(wikiTitle.replace(/ /g, "_"))}`,
          { headers: ua, signal: AbortSignal.timeout(2500) }
        );
        if (sumRes.ok) {
          const sumJson: any = await sumRes.json();
          if (sumJson.extract) bio = String(sumJson.extract);
          if (sumJson.content_urls?.mobile?.page || sumJson.content_urls?.desktop?.page) {
            sourceUrl = String(sumJson.content_urls?.mobile?.page || sumJson.content_urls?.desktop?.page);
          }
          if (sumJson.originalimage?.source || sumJson.thumbnail?.source) {
            wpThumb = String(sumJson.thumbnail?.source || sumJson.originalimage?.source);
          }
        }
      } catch {}

      const p569 = ent?.claims?.P569?.[0]?.mainsnak?.datavalue?.value?.time;
      const dob = typeof p569 === "string" ? p569.replace(/^\+/, "").slice(0, 10) : "";
      const p570 = ent?.claims?.P570?.[0]?.mainsnak?.datavalue?.value?.time;
      const dod = typeof p570 === "string" ? p570.replace(/^\+/, "").slice(0, 10) : "";
      const p18 = ent?.claims?.P18?.[0]?.mainsnak?.datavalue?.value;
      const officialWebsite = String(ent?.claims?.P856?.[0]?.mainsnak?.datavalue?.value || "");

      const photos: PersonaPhoto[] = [];
      if (typeof p18 === "string" && p18.trim() && !p18.toLowerCase().endsWith(".svg")) {
        photos.push({
          url: `https://commons.wikimedia.org/wiki/Special:FilePath/${encodeURIComponent(p18.replace(/ /g, "_"))}?width=720`,
          credit: "Wikimedia Commons",
          license: "Wikimedia Commons",
          sourcePage: `https://commons.wikimedia.org/wiki/File:${encodeURIComponent(p18.replace(/ /g, "_"))}`
        });
      } else if (wpThumb && !wpThumb.toLowerCase().endsWith(".svg")) {
        photos.push({
          url: wpThumb,
          credit: "Wikipedia / Wikimedia Commons",
          license: "CC BY-SA",
          sourcePage: sourceUrl
        });
      }

      const id = `person-wd-${qid.toLowerCase()}`;
      const slug = slugifyName(label);
      const now = Date.now();
      this.db
        .prepare(`
          INSERT OR IGNORE INTO persons (
            id, slug, full_name, subtitle, category, owner_email, owner_user_id,
            email_verified, verified, claimed, verification_source, verification_token,
            wikidata_qid, photos_json, dob, is_deceased, dod, city, nationality,
            spouse_or_family, height, known_for, bio, website, source_label, source_url,
            social_links_json, consent_accepted, created_at, updated_at
          ) VALUES (?, ?, ?, ?, 'Public Figure', '', '', 0, 1, 0, 'wikidata_verified', '', ?, ?, ?, ?, ?, '', '', '', '', ?, ?, ?, 'Wikipedia (CC BY-SA)', ?, '{}', 1, ?, ?)
        `)
        .run(
          id,
          slug,
          label,
          desc,
          qid,
          JSON.stringify(photos),
          dob,
          dod ? 1 : 0,
          dod,
          desc,
          bio,
          officialWebsite || sourceUrl,
          sourceUrl,
          now,
          now
        );

      return this.getPersonaByIdOrSlug(id);
    } catch {
      return null;
    }
  }

  public async matchKnowledgePanel(query: string): Promise<KnowledgePanelPerson | null> {
    const clean = query.trim();
    if (!clean || clean.length < 3 || clean.length > 64) return null;
    if (/^https?:\/\//i.test(clean) || clean.includes(".shivonex.com")) return null;

    const low = clean.toLowerCase();
    // Direct exact / FTS match first, prioritizing user-claimed / freshly edited profiles above static seeds
    let row = this.db
      .prepare(`
        SELECT * FROM persons
        WHERE lower(full_name) = ? OR lower(slug) = ?
        ORDER BY claimed DESC, updated_at DESC, verified DESC
        LIMIT 1
      `)
      .get(low, slugifyName(clean)) as any;

    if (!row) {
      const ftsTokens = low.replace(/[^a-z0-9\s]/g, " ").split(/\s+/).filter((t) => t.length > 1);
      if (ftsTokens.length >= 1 && ftsTokens.length <= 4) {
        try {
          const expr = ftsTokens.map((t) => `"${t}"*`).join(" AND ");
          row = this.db
            .prepare(`
              SELECT p.* FROM persons_fts
              JOIN persons p ON p.id = persons_fts.person_id
              WHERE persons_fts MATCH ?
              ORDER BY p.claimed DESC, p.updated_at DESC, p.verified DESC
              LIMIT 1
            `)
            .get(expr) as any;
        } catch {}
      }
      if (!row && ftsTokens.length >= 1) {
        try {
          const firstTok = ftsTokens[0];
          if (firstTok.length >= 3) {
            row = this.db
              .prepare(`
                SELECT * FROM persons
                WHERE (claimed = 1 OR owner_email != '')
                  AND (lower(full_name) = ? OR lower(full_name) LIKE ?)
                ORDER BY updated_at DESC
                LIMIT 1
              `)
              .get(low, `%${firstTok}%`) as any;
          }
        } catch {}
      }
    }

    let person = row ? this.rowToPerson(row) : await this.fetchKeylessPersonFromWikidata(clean);
    if (!person) return null;

    // Enrich with Latest News RSS + What People Are Saying + Related People
    const [latestNews, webMentions] = await Promise.all([
      this.newsProvider.search(person.fullName, 1, 4).catch(() => []),
      Promise.resolve(this.sqliteIndex.search(person.fullName, 1, 4))
    ]);

    const newsItems: PersonaNewsItem[] = latestNews.slice(0, 4).map((n) => ({
      title: n.title,
      url: n.url,
      publisher: n.publisher || n.domain,
      source: n.publisher || n.domain,
      publishedAt: n.publishedAt || "Recent",
      thumbnailUrl: n.thumbnailUrl || n.imageUrl
    }));

    const discussions: PersonaDiscussionItem[] = webMentions
      .filter((d) => !d.domain.includes("wikipedia.org") && d.snippet.length > 25)
      .slice(0, 3)
      .map((d) => ({
        title: d.title,
        snippet: d.snippet,
        source: d.source || d.domain,
        domain: d.domain,
        url: d.url
      }));

    const relatedRows = this.db
      .prepare(`
        SELECT id, full_name, subtitle, photos_json
        FROM persons
        WHERE id != ? AND (category = ? OR verified = 1)
        ORDER BY CASE WHEN category = ? THEN 0 ELSE 1 END, verified DESC, updated_at DESC
        LIMIT 6
      `)
      .all(person.id, person.category, person.category) as any[];

    const relatedPeople: RelatedPersonItem[] = relatedRows.map((r) => {
      let thumb = "";
      try {
        const arr = JSON.parse(String(r.photos_json || "[]"));
        thumb = arr?.[0]?.url || "";
      } catch {}
      const relName = decodeHtmlEntities(String(r.full_name));
      return {
        id: String(r.id),
        name: relName,
        subtitle: decodeHtmlEntities(String(r.subtitle || "")),
        query: relName,
        imageUrl: thumb,
        photoUrl: thumb
      };
    });

    return {
      ...person,
      latestNews: newsItems,
      discussions,
      relatedPeople
    };
  }

  public createOrUpdatePersona(input: {
    id?: string;
    fullName: string;
    subtitle?: string;
    category?: string;
    ownerEmail?: string;
    ownerUserId?: string;
    emailVerified?: boolean;
    photoUrl?: string;
    photos?: PersonaPhoto[];
    dob?: string;
    isDeceased?: boolean;
    dod?: string;
    city?: string;
    nationality?: string;
    spouseOrFamily?: string;
    height?: string;
    knownFor?: string;
    bio?: string;
    website?: string;
    socialLinks?: Record<string, string>;
    consentAccepted?: boolean;
  }): KnowledgePanelPerson {
    const fullName = (input.fullName || "").trim();
    if (!fullName || fullName.length < 2) {
      throw new Error("Full name is required.");
    }
    if (input.consentAccepted === false) {
      throw new Error("Privacy and data consent is required under DPDP / GDPR rules.");
    }

    const now = Date.now();
    const ownerUid = (input.ownerUserId || "").trim();
    let resolvedId = input.id?.trim() || "";
    if (!resolvedId) {
      const claimableByName = this.db
        .prepare("SELECT id FROM persons WHERE lower(full_name) = ? AND (claimed = 0 OR owner_user_id = ?) LIMIT 1")
        .get(fullName.toLowerCase(), ownerUid) as any;
      resolvedId = claimableByName?.id ? String(claimableByName.id) : `person-usr-${crypto.randomBytes(6).toString("hex")}`;
    }

    const id = resolvedId;
    const existing = this.db.prepare("SELECT * FROM persons WHERE id = ?").get(id) as any;
    const baseSlug = slugifyName(fullName);
    const slugRow = this.db.prepare("SELECT id FROM persons WHERE slug = ? AND id != ?").get(baseSlug, id) as any;
    const finalSlug = slugRow ? `${baseSlug}-${id.slice(-4)}` : baseSlug;
    const token = existing?.verification_token || `nexus-verify=${crypto.randomBytes(10).toString("hex")}`;

    const photos: PersonaPhoto[] = [];
    if (Array.isArray(input.photos) && input.photos.length > 0) {
      for (const ph of input.photos) {
        if (ph && typeof ph.url === "string" && ph.url.trim()) {
          photos.push({
            url: ph.url.trim(),
            credit: ph.credit || `Submitted by ${fullName}`,
            license: ph.license || "Owner licensed",
            sourcePage: ph.sourcePage
          });
        }
      }
    } else if (input.photoUrl?.trim()) {
      photos.push({
        url: input.photoUrl.trim(),
        credit: `Submitted by ${fullName}`,
        license: "Self-uploaded / Owner licensed"
      });
    } else if (existing?.photos_json) {
      try {
        const oldPhotos = JSON.parse(String(existing.photos_json));
        if (Array.isArray(oldPhotos)) photos.push(...oldPhotos);
      } catch {}
    }

    const website = (input.website || "").trim();
    const sourceUrl = website || String(existing?.source_url || "") || `https://personality.shivonex.com/${finalSlug}`;
    let sourceLabel = String(existing?.source_label || "NEXUS Persona Profile");
    if (website) {
      try {
        sourceLabel = new URL(website.startsWith("http") ? website : `https://${website}`).hostname.replace(/^www\./, "");
      } catch {}
    }
    const verified = existing ? Number(existing.verified) : 0;

    this.db
      .prepare(`
        INSERT INTO persons (
          id, slug, full_name, subtitle, category, owner_email, owner_user_id,
          email_verified, verified, claimed, verification_source, verification_token,
          wikidata_qid, photos_json, dob, is_deceased, dod, city, nationality,
          spouse_or_family, height, known_for, bio, website, source_label, source_url,
          social_links_json, consent_accepted, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?, '', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?)
        ON CONFLICT(id) DO UPDATE SET
          full_name = excluded.full_name,
          subtitle = excluded.subtitle,
          category = excluded.category,
          owner_email = CASE WHEN excluded.owner_email != '' THEN excluded.owner_email ELSE persons.owner_email END,
          owner_user_id = CASE WHEN excluded.owner_user_id != '' THEN excluded.owner_user_id ELSE persons.owner_user_id END,
          email_verified = MAX(persons.email_verified, excluded.email_verified),
          claimed = 1,
          photos_json = excluded.photos_json,
          dob = excluded.dob,
          is_deceased = excluded.is_deceased,
          dod = excluded.dod,
          city = excluded.city,
          nationality = excluded.nationality,
          spouse_or_family = excluded.spouse_or_family,
          height = excluded.height,
          known_for = excluded.known_for,
          bio = excluded.bio,
          website = excluded.website,
          source_label = excluded.source_label,
          source_url = excluded.source_url,
          social_links_json = excluded.social_links_json,
          updated_at = excluded.updated_at
      `)
      .run(
        id,
        finalSlug,
        fullName,
        (input.subtitle || input.category || "Creator").trim(),
        (input.category || "Public Figure").trim() || "Public Figure",
        (input.ownerEmail || "").trim(),
        ownerUid,
        input.emailVerified ? 1 : 0,
        verified,
        verified ? String(existing?.verification_source || "verified") : "email_pending_review",
        token,
        JSON.stringify(photos),
        (input.dob || "").trim(),
        input.isDeceased ? 1 : 0,
        (input.dod || "").trim(),
        (input.city || "").trim(),
        (input.nationality || "").trim(),
        (input.spouseOrFamily || "").trim(),
        (input.height || "").trim(),
        (input.knownFor || "").trim(),
        (input.bio || "").trim(),
        website,
        sourceLabel,
        sourceUrl,
        JSON.stringify(input.socialLinks || {}),
        existing ? Number(existing.created_at) : now,
        now
      );

    return this.getPersonaByIdOrSlug(id)!;
  }

  public getVerificationToken(personId: string): string | null {
    const row = this.db.prepare("SELECT verification_token FROM persons WHERE id = ?").get(personId) as any;
    if (!row) return null;
    let token = String(row.verification_token || "");
    if (!token) {
      token = `nexus-verify=${crypto.randomBytes(10).toString("hex")}`;
      this.db.prepare("UPDATE persons SET verification_token = ? WHERE id = ?").run(token, personId);
    }
    return token;
  }

  public async verifyWebsiteProof(
    personId: string,
    proofUrl: string
  ): Promise<{ verified: boolean; message: string; person: KnowledgePanelPerson | null }> {
    const row = this.db.prepare("SELECT * FROM persons WHERE id = ?").get(personId) as any;
    if (!row) return { verified: false, message: "Profile not found.", person: null };
    const cleanUrl = proofUrl.trim();
    if (!cleanUrl || isUnsafeFetchHost(cleanUrl)) {
      return { verified: false, message: "Invalid or restricted URL (SSRF blocked).", person: this.rowToPerson(row) };
    }
    const token = this.getVerificationToken(personId)!;
    try {
      const res = await fetch(cleanUrl, {
        headers: { "User-Agent": "NEXUS-PersonaVerifier/4.0" },
        signal: AbortSignal.timeout(5000)
      });
      if (!res.ok) return { verified: false, message: `Website returned HTTP ${res.status}.`, person: this.rowToPerson(row) };
      const body = (await res.text()).slice(0, 300_000);
      if (body.includes(token)) {
        this.db
          .prepare("UPDATE persons SET verified = 1, claimed = 1, verification_source = 'website_token', updated_at = ? WHERE id = ?")
          .run(Date.now(), personId);
        return { verified: true, message: "Verified via ownership token on public page.", person: this.getPersonaByIdOrSlug(personId) };
      }
      return { verified: false, message: `Token '${token}' was not found on ${cleanUrl}.`, person: this.rowToPerson(row) };
    } catch (err: any) {
      return { verified: false, message: `Could not reach ${cleanUrl}: ${err.message}`, person: this.rowToPerson(row) };
    }
  }

  public exportPersonaData(personId: string) {
    const person = this.getPersonaByIdOrSlug(personId);
    if (!person) return null;
    const reports = this.db
      .prepare("SELECT id, report_type, reason, status, created_at FROM persona_reports WHERE person_id = ?")
      .all(personId);
    return {
      exportedAt: new Date().toISOString(),
      compliance: "DPDP Act & GDPR Data Portability Export",
      profile: person,
      reports
    };
  }

  public deletePersona(personId: string, ownerEmail?: string, ownerUserId?: string): boolean {
    const row = this.db.prepare("SELECT owner_email, owner_user_id FROM persons WHERE id = ?").get(personId) as any;
    if (!row) return false;
    if (
      row.owner_user_id &&
      ownerUserId &&
      row.owner_user_id !== ownerUserId &&
      row.owner_email !== ownerEmail
    ) {
      return false;
    }
    const res = this.db.prepare("DELETE FROM persons WHERE id = ?").run(personId);
    return Number(res.changes || 0) > 0;
  }

  public submitReport(input: {
    personId: string;
    reportType: "CLAIM" | "EDIT" | "REMOVAL" | "ERROR";
    reporterEmail?: string;
    reason: string;
    details?: string;
    proofUrl?: string;
  }) {
    const now = Date.now();
    const id = `rep-${crypto.randomBytes(6).toString("hex")}`;
    this.db
      .prepare(`
        INSERT INTO persona_reports (id, person_id, report_type, reporter_email, reason, details, proof_url, status, admin_note, created_at, updated_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', '', ?, ?)
      `)
      .run(
        id,
        input.personId,
        input.reportType,
        (input.reporterEmail || "").trim(),
        input.reason.trim().slice(0, 240),
        (input.details || "").trim().slice(0, 1200),
        (input.proofUrl || "").trim().slice(0, 400),
        now,
        now
      );
    return { id, status: "PENDING", createdAt: now };
  }

  public listPendingModeration() {
    const unverifiedProfiles = this.db
      .prepare("SELECT * FROM persons WHERE verified = 0 ORDER BY updated_at DESC LIMIT 50")
      .all()
      .map((r) => this.rowToPerson(r));
    const rawReports = this.db
      .prepare(`
        SELECT r.*, p.full_name AS person_name
        FROM persona_reports r
        LEFT JOIN persons p ON p.id = r.person_id
        ORDER BY CASE WHEN r.status = 'PENDING' THEN 0 ELSE 1 END, r.created_at DESC
        LIMIT 60
      `)
      .all() as any[];

    const reports = rawReports.map((r) => ({
      ...r,
      fullName: r.person_name || r.person_id,
      type: r.report_type || "ERROR"
    }));
    return {
      pendingPersonas: unverifiedProfiles,
      openReports: reports,
      unverifiedProfiles,
      reports
    };
  }

  public moderatePersona(personId: string, action: "APPROVE" | "APPROVED" | "REJECT" | "REJECTED", adminNote: string = "") {
    const now = Date.now();
    const normalized = action === "REJECT" || action === "REJECTED" ? "REJECT" : "APPROVE";
    if (normalized === "APPROVE") {
      this.db
        .prepare("UPDATE persons SET verified = 1, verification_source = 'admin_approved', updated_at = ? WHERE id = ?")
        .run(now, personId);
      return { success: true, verified: true };
    } else {
      this.db
        .prepare("UPDATE persons SET verified = 0, verification_source = ?, updated_at = ? WHERE id = ?")
        .run(`rejected:${adminNote.slice(0, 60)}`, now, personId);
      return { success: true, verified: false };
    }
  }

  public moderateReport(reportId: string, action: "APPROVE" | "REJECT", adminNote: string = "") {
    const rep = this.db.prepare("SELECT * FROM persona_reports WHERE id = ?").get(reportId) as any;
    if (!rep) return false;
    const now = Date.now();
    const newStatus = action === "APPROVE" ? "APPROVED" : "REJECTED";
    this.db
      .prepare("UPDATE persona_reports SET status = ?, admin_note = ?, updated_at = ? WHERE id = ?")
      .run(newStatus, adminNote.slice(0, 240), now, reportId);

    if (action === "APPROVE") {
      if (rep.report_type === "REMOVAL") {
        this.db.prepare("DELETE FROM persons WHERE id = ?").run(rep.person_id);
      } else if (rep.report_type === "CLAIM") {
        this.db
          .prepare("UPDATE persons SET claimed = 1, verified = 1, owner_email = ?, verification_source = 'claim_approved', updated_at = ? WHERE id = ?")
          .run(rep.reporter_email || "", now, rep.person_id);
      }
    }
    return true;
  }
}
