import crypto from "crypto";
import fs from "fs";
import path from "path";

export interface OrbitUser {
  id: string;
  email: string;
  displayName: string;
  photoUrl: string;
  role: "USER" | "ADMIN";
  authProvider: "PASSWORD" | "GOOGLE";
  passwordHash?: string;
  salt?: string;
  emailVerified: boolean;
  mustSetNewPassword?: boolean;
  createdAt: number;
  lastActive: number;
}

export interface OrbitSession {
  sessionId: string;
  userId: string;
  appName: "Dino" | "Prime Browser" | "My Lab" | "NEXUS";
  packageName: string;
  deviceId: string;
  deviceName: string;
  accessToken: string;
  refreshTokenHash: string;
  expiresAt: number;
  revoked: boolean;
  createdAt: number;
  updatedAt: number;
}

export interface PkceAuthCode {
  code: string;
  userId: string;
  appName: string;
  packageName: string;
  codeChallenge: string;
  codeChallengeMethod: "S256" | "plain";
  scope: string;
  createdAt: number;
  expiresAt: number; // 60 seconds TTL
  used: boolean;
}

export interface RegisteredOrbitApp {
  name: "Dino" | "Prime Browser" | "My Lab" | "NEXUS";
  packageName: string;
  allowedCertFingerprints: string[]; // SHA-256 uppercase colon-delimited
  description: string;
}

export class OrbitConnectAuthService {
  private users: Map<string, OrbitUser> = new Map();
  private sessions: Map<string, OrbitSession> = new Map();
  private authCodes: Map<string, PkceAuthCode> = new Map();
  private appRequestCounts: Map<string, { count: number; windowStart: number }> = new Map();
  private dataDir: string;
  private usersFile: string;
  private sessionsFile: string;

  // Registered companion applications in the Orbit Connect ecosystem
  public readonly registeredApps: Map<string, RegisteredOrbitApp> = new Map([
    [
      "com.orbitconnect.dino",
      {
        name: "Dino",
        packageName: "com.orbitconnect.dino",
        allowedCertFingerprints: [
          "C4:12:49:1E:34:8C:56:2C:F6:B1:4D:DE:B4:FF:85:55:35:17:32:FB:2C:09:4B:29:16:8C:F8:08:72:55:46:2F"
        ],
        description: "Dino Intelligence AI Chat & Voice Assistant"
      }
    ],
    [
      "com.orbitconnect.primebrowser",
      {
        name: "Prime Browser",
        packageName: "com.orbitconnect.primebrowser",
        allowedCertFingerprints: [
          "C4:12:49:1E:34:8C:56:2C:F6:B1:4D:DE:B4:FF:85:55:35:17:32:FB:2C:09:4B:29:16:8C:F8:08:72:55:46:2F"
        ],
        description: "Prime Browser Fast Privacy Web Client"
      }
    ],
    [
      "com.orbitconnect.mylab",
      {
        name: "My Lab",
        packageName: "com.orbitconnect.mylab",
        allowedCertFingerprints: [
          "C4:12:49:1E:34:8C:56:2C:F6:B1:4D:DE:B4:FF:85:55:35:17:32:FB:2C:09:4B:29:16:8C:F8:08:72:55:46:2F"
        ],
        description: "My Lab Notes & Deep Research Vault"
      }
    ],
    [
      "com.shivonex.shivonexsearch",
      {
        name: "NEXUS",
        packageName: "com.shivonex.shivonexsearch",
        allowedCertFingerprints: [
          "C4:12:49:1E:34:8C:56:2C:F6:B1:4D:DE:B4:FF:85:55:35:17:32:FB:2C:09:4B:29:16:8C:F8:08:72:55:46:2F"
        ],
        description: "NEXUS Ecosystem Account & Search App"
      }
    ]
  ]);

  constructor() {
    this.dataDir = path.resolve(__dirname, "../../data");
    if (!fs.existsSync(this.dataDir)) {
      try {
        fs.mkdirSync(this.dataDir, { recursive: true });
      } catch (err) {
        console.warn("Could not create data dir:", err);
      }
    }
    this.usersFile = path.join(this.dataDir, "orbit_users.json");
    this.sessionsFile = path.join(this.dataDir, "orbit_sessions.json");

    this.loadState();
    this.performOneTimeImport();

    // Clean expired codes and sessions every 30 seconds
    setInterval(() => this.cleanupExpired(), 30 * 1000);
  }

  private loadState() {
    try {
      if (fs.existsSync(this.usersFile)) {
        const raw = fs.readFileSync(this.usersFile, "utf-8");
        const list: OrbitUser[] = JSON.parse(raw);
        for (const u of list) this.users.set(u.id, u);
      }
      if (fs.existsSync(this.sessionsFile)) {
        const raw = fs.readFileSync(this.sessionsFile, "utf-8");
        const list: OrbitSession[] = JSON.parse(raw);
        for (const s of list) this.sessions.set(s.sessionId, s);
      }
    } catch (err) {
      console.warn("Failed loading orbit auth state:", err);
    }

    if (this.users.size === 0) {
      this.bootstrapDefaultUser();
    }
  }

  public saveState() {
    try {
      fs.writeFileSync(this.usersFile, JSON.stringify(Array.from(this.users.values()), null, 2));
      fs.writeFileSync(this.sessionsFile, JSON.stringify(Array.from(this.sessions.values()), null, 2));
    } catch (err) {
      console.error("Error saving orbit auth state:", err);
    }
  }

  private bootstrapDefaultUser() {
    const salt = crypto.randomBytes(16).toString("hex");
    const passwordHash = crypto.pbkdf2Sync("NexusAdmin123!", salt, 1000, 64, "sha512").toString("hex");
    const defaultUser: OrbitUser = {
      id: "usr_orbit_admin_01",
      email: "admin@nexus.search",
      displayName: "Orbit Pioneer",
      photoUrl: "https://api.dicebear.com/7.x/bottts/svg?seed=OrbitPioneer",
      role: "ADMIN",
      authProvider: "PASSWORD",
      passwordHash,
      salt,
      emailVerified: true,
      createdAt: Date.now(),
      lastActive: Date.now()
    };
    this.users.set(defaultUser.id, defaultUser);
    this.saveState();
  }

  // One-time import for any old accounts: sets mustSetNewPassword = true (never copies old passwords)
  private performOneTimeImport() {
    const oldIdentityFile = path.join(this.dataDir, "shivonex_identity.json");
    if (!fs.existsSync(oldIdentityFile)) return;

    try {
      const raw = fs.readFileSync(oldIdentityFile, "utf-8");
      const oldData = JSON.parse(raw);
      if (Array.isArray(oldData.accounts)) {
        let imported = 0;
        for (const acc of oldData.accounts) {
          if (!acc.email || this.getUserByEmail(acc.email)) continue;
          const user: OrbitUser = {
            id: acc.id || `usr_${crypto.randomBytes(8).toString("hex")}`,
            email: acc.email,
            displayName: acc.displayName || "Ecosystem User",
            photoUrl: acc.avatarUrl || "https://api.dicebear.com/7.x/bottts/svg?seed=" + encodeURIComponent(acc.email),
            role: "USER",
            authProvider: "PASSWORD",
            emailVerified: Boolean(acc.emailVerified),
            mustSetNewPassword: true, // Forces new password setup
            createdAt: acc.createdAt || Date.now(),
            lastActive: Date.now()
          };
          this.users.set(user.id, user);
          imported++;
        }
        if (imported > 0) {
          console.log(`[Orbit Connect] Imported ${imported} user records from legacy system (passwords purged; new password required).`);
          this.saveState();
        }
      }
    } catch (err) {
      console.warn("Legacy import failed cleanly:", err);
    }
  }

  public getUserByEmail(email: string): OrbitUser | undefined {
    const target = email.toLowerCase().trim();
    for (const u of this.users.values()) {
      if (u.email.toLowerCase() === target) return u;
    }
    return undefined;
  }

  public getUserById(id: string): OrbitUser | undefined {
    return this.users.get(id);
  }

  public registerUser(email: string, password: string, displayName: string): { user: OrbitUser; token: string } {
    if (this.getUserByEmail(email)) {
      throw new Error("An account with this email already exists in NEXUS.");
    }
    const salt = crypto.randomBytes(16).toString("hex");
    const passwordHash = crypto.pbkdf2Sync(password, salt, 1000, 64, "sha512").toString("hex");
    const id = `usr_${crypto.randomBytes(12).toString("hex")}`;
    const user: OrbitUser = {
      id,
      email: email.toLowerCase().trim(),
      displayName: displayName.trim() || email.split("@")[0],
      photoUrl: `https://api.dicebear.com/7.x/bottts/svg?seed=${encodeURIComponent(email)}`,
      role: "USER",
      authProvider: "PASSWORD",
      passwordHash,
      salt,
      emailVerified: true,
      createdAt: Date.now(),
      lastActive: Date.now()
    };
    this.users.set(user.id, user);
    this.saveState();

    const session = this.createSession(user.id, "NEXUS", "com.shivonex.shivonexsearch", "device_internal", "Android Device");
    return { user, token: session.accessToken };
  }

  public authenticateWithPassword(email: string, password: string): { user: OrbitUser; token: string } {
    const user = this.getUserByEmail(email);
    if (!user) throw new Error("Invalid email or password.");
    if (user.mustSetNewPassword) {
      throw new Error("Account imported from previous system. Please use 'Reset Password' to set a new password.");
    }
    if (!user.salt || !user.passwordHash) {
      throw new Error("This account uses Google Sign-In. Please sign in with Google.");
    }
    const hash = crypto.pbkdf2Sync(password, user.salt, 1000, 64, "sha512").toString("hex");
    if (hash !== user.passwordHash) {
      throw new Error("Invalid email or password.");
    }
    user.lastActive = Date.now();
    this.saveState();
    const session = this.createSession(user.id, "NEXUS", "com.shivonex.shivonexsearch", "device_internal", "Android Device");
    return { user, token: session.accessToken };
  }

  public authenticateWithGoogle(email: string, displayName: string, photoUrl: string, googleUid: string): { user: OrbitUser; token: string } {
    let user = this.getUserByEmail(email);
    if (!user) {
      user = {
        id: `usr_g_${googleUid || crypto.randomBytes(8).toString("hex")}`,
        email: email.toLowerCase().trim(),
        displayName: displayName || email.split("@")[0],
        photoUrl: photoUrl || `https://api.dicebear.com/7.x/bottts/svg?seed=${encodeURIComponent(email)}`,
        role: "USER",
        authProvider: "GOOGLE",
        emailVerified: true,
        createdAt: Date.now(),
        lastActive: Date.now()
      };
      this.users.set(user.id, user);
    } else {
      user.lastActive = Date.now();
      if (displayName) user.displayName = displayName;
      if (photoUrl) user.photoUrl = photoUrl;
    }
    this.saveState();
    const session = this.createSession(user.id, "NEXUS", "com.shivonex.shivonexsearch", "device_internal", "Android Device");
    return { user, token: session.accessToken };
  }

  // Rate limit: 5 auth requests/min per app
  public checkRateLimit(packageName: string): boolean {
    const now = Date.now();
    const rec = this.appRequestCounts.get(packageName) || { count: 0, windowStart: now };
    if (now - rec.windowStart > 60000) {
      rec.count = 1;
      rec.windowStart = now;
      this.appRequestCounts.set(packageName, rec);
      return true;
    }
    if (rec.count >= 5) {
      return false;
    }
    rec.count++;
    this.appRequestCounts.set(packageName, rec);
    return true;
  }

  // Verifies caller package and cert fingerprint
  public verifyCaller(packageName: string, certFingerprint: string): { verified: boolean; appName: string } {
    const app = this.registeredApps.get(packageName);
    if (!app) {
      return { verified: false, appName: "Unknown App" };
    }
    const cleanFingerprint = certFingerprint.toUpperCase().trim();
    const matched = app.allowedCertFingerprints.some(f => f.toUpperCase().trim() === cleanFingerprint);
    return { verified: matched, appName: app.name };
  }

  // Issue a 60-second single-use authorization code with PKCE
  public issueAuthCode(userId: string, packageName: string, codeChallenge: string, codeChallengeMethod: "S256" | "plain", scope: string): string {
    const user = this.users.get(userId);
    if (!user) throw new Error("User does not exist.");
    const app = this.registeredApps.get(packageName);
    if (!app) throw new Error("Calling application is not registered.");

    const code = `orb_code_${crypto.randomBytes(24).toString("hex")}`;
    const authCode: PkceAuthCode = {
      code,
      userId,
      appName: app.name,
      packageName,
      codeChallenge,
      codeChallengeMethod: codeChallengeMethod || "S256",
      scope: scope || "profile email",
      createdAt: Date.now(),
      expiresAt: Date.now() + 60000, // 60 seconds TTL
      used: false
    };
    this.authCodes.set(code, authCode);
    return code;
  }

  // Exchange auth code + code_verifier for access and refresh tokens
  public exchangeAuthCode(code: string, codeVerifier: string, packageName: string): { accessToken: string; refreshToken: string; user: OrbitUser; appName: string } {
    const authCode = this.authCodes.get(code);
    if (!authCode) throw new Error("Invalid or expired authorization code.");
    if (authCode.used) throw new Error("Authorization code has already been consumed.");
    if (Date.now() > authCode.expiresAt) throw new Error("Authorization code expired. Must be used within 60 seconds.");
    if (authCode.packageName !== packageName) throw new Error("Calling package does not match issued authorization code.");

    // Verify PKCE
    if (authCode.codeChallengeMethod === "S256") {
      const computedChallenge = crypto.createHash("sha256").update(codeVerifier).digest("base64url");
      if (computedChallenge !== authCode.codeChallenge) {
        throw new Error("PKCE code verification failed: Invalid code_verifier.");
      }
    } else {
      if (codeVerifier !== authCode.codeChallenge) {
        throw new Error("PKCE code verification failed: Invalid code_verifier.");
      }
    }

    authCode.used = true;
    const user = this.users.get(authCode.userId);
    if (!user) throw new Error("User associated with auth code not found.");

    const session = this.createSession(
      user.id,
      authCode.appName as any,
      authCode.packageName,
      `device_${crypto.randomBytes(4).toString("hex")}`,
      `${authCode.appName} Client`
    );

    const refreshToken = `orb_rt_${crypto.randomBytes(32).toString("hex")}`;
    session.refreshTokenHash = crypto.createHash("sha256").update(refreshToken).digest("hex");
    this.saveState();

    return {
      accessToken: session.accessToken,
      refreshToken,
      user,
      appName: authCode.appName
    };
  }

  public createSession(userId: string, appName: any, packageName: string, deviceId: string, deviceName: string): OrbitSession {
    const sessionId = `ses_${crypto.randomBytes(16).toString("hex")}`;
    const accessToken = `orb_at_${crypto.randomBytes(32).toString("hex")}`;
    const session: OrbitSession = {
      sessionId,
      userId,
      appName,
      packageName,
      deviceId: deviceId || "device_unknown",
      deviceName: deviceName || "Android App",
      accessToken,
      refreshTokenHash: "",
      expiresAt: Date.now() + 30 * 24 * 60 * 60 * 1000, // 30 days
      revoked: false,
      createdAt: Date.now(),
      updatedAt: Date.now()
    };
    this.sessions.set(sessionId, session);
    this.saveState();
    return session;
  }

  // Revoke a session immediately
  public revokeSession(sessionId: string): boolean {
    const session = this.sessions.get(sessionId);
    if (!session) return false;
    session.revoked = true;
    session.updatedAt = Date.now();
    this.saveState();
    return true;
  }

  // Revoke all sessions for an app
  public revokeAllForApp(userId: string, appName: string): number {
    let count = 0;
    for (const s of this.sessions.values()) {
      if (s.userId === userId && s.appName === appName && !s.revoked) {
        s.revoked = true;
        s.updatedAt = Date.now();
        count++;
      }
    }
    this.saveState();
    return count;
  }

  public getSessionsForUser(userId: string): OrbitSession[] {
    const list: OrbitSession[] = [];
    for (const s of this.sessions.values()) {
      if (s.userId === userId && !s.revoked && s.expiresAt > Date.now()) {
        list.push(s);
      }
    }
    return list;
  }

  private cleanupExpired() {
    const now = Date.now();
    for (const [code, item] of this.authCodes.entries()) {
      if (now > item.expiresAt || item.used) {
        this.authCodes.delete(code);
      }
    }
  }
}
