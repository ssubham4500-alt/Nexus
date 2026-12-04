package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

data class PkceAuthRequest(
    val callingPackage: String,
    val appInfo: OrbitAppInfo,
    val codeChallenge: String,
    val codeChallengeMethod: String,
    val scope: String,
    val state: String?
)

data class IssuedAuthCode(
    val code: String,
    val userId: String,
    val packageName: String,
    val codeChallenge: String,
    val codeChallengeMethod: String,
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 60_000L, // 60 seconds TTL
    var isUsed: Boolean = false
)

object SsoHandoffManager {

    private val authCodes = ConcurrentHashMap<String, IssuedAuthCode>()
    private val appRequestTimestamps = ConcurrentHashMap<String, MutableList<Long>>()

    /**
     * Rate limit: Maximum 5 auth requests/minute per app.
     */
    fun checkRateLimit(packageName: String): Boolean {
        val now = System.currentTimeMillis()
        val list = appRequestTimestamps.getOrPut(packageName) { mutableListOf() }
        synchronized(list) {
            list.removeAll { now - it > 60_000L }
            if (list.size >= 5) {
                return false
            }
            list.add(now)
            return true
        }
    }

    /**
     * Parses and validates an incoming handoff intent from a companion app.
     */
    fun parseHandoffIntent(context: Context, intent: Intent?, callingPackage: String?): Result<PkceAuthRequest> {
        if (intent == null) return Result.failure(IllegalArgumentException("Intent is null"))
        if (callingPackage.isNullOrBlank()) {
            return Result.failure(SecurityException("Calling package is null. Handshake must use startActivityForResult."))
        }

        if (!checkRateLimit(callingPackage)) {
            return Result.failure(SecurityException("Rate limit exceeded for $callingPackage (max 5 requests/minute)."))
        }

        val verification = OrbitAppRegistry.verifyCaller(context, callingPackage)
        if (!verification.isVerified || verification.appInfo == null) {
            return Result.failure(SecurityException(verification.failureReason ?: "Unauthorized caller application"))
        }

        val codeChallenge = intent.getStringExtra("code_challenge")
            ?: return Result.failure(IllegalArgumentException("Missing required parameter: 'code_challenge'"))
        val codeChallengeMethod = intent.getStringExtra("code_challenge_method") ?: "S256"
        val scope = intent.getStringExtra("scope") ?: "profile email"
        val state = intent.getStringExtra("state")

        return Result.success(
            PkceAuthRequest(
                callingPackage = callingPackage,
                appInfo = verification.appInfo,
                codeChallenge = codeChallenge,
                codeChallengeMethod = codeChallengeMethod,
                scope = scope,
                state = state
            )
        )
    }

    /**
     * Generates a cryptographically secure 60-second single-use authorization code.
     */
    fun issueAuthorizationCode(userId: String, request: PkceAuthRequest): String {
        val randomBytes = ByteArray(32)
        SecureRandom().nextBytes(randomBytes)
        val code = "orb_code_" + Base64.encodeToString(randomBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        val issued = IssuedAuthCode(
            code = code,
            userId = userId,
            packageName = request.callingPackage,
            codeChallenge = request.codeChallenge,
            codeChallengeMethod = request.codeChallengeMethod
        )
        authCodes[code] = issued
        return code
    }

    /**
     * Builds the Intent result for setResult(Activity.RESULT_OK, intent) to return to caller.
     */
    fun buildSuccessResultIntent(code: String, state: String?): Intent {
        return Intent().apply {
            putExtra("code", code)
            putExtra("expires_in", 60)
            if (state != null) {
                putExtra("state", state)
            }
        }
    }

    /**
     * Builds the Intent error result for setResult(Activity.RESULT_CANCELED, intent).
     */
    fun buildErrorResultIntent(errorCode: String, description: String): Intent {
        return Intent().apply {
            putExtra("error", errorCode)
            putExtra("error_description", description)
        }
    }

    /**
     * Validates and consumes the authorization code with PKCE verification.
     */
    fun exchangeCode(code: String, codeVerifier: String, callingPackage: String): Result<String> {
        val issued = authCodes[code] ?: return Result.failure(IllegalArgumentException("Invalid authorization code"))
        if (issued.isUsed) return Result.failure(IllegalStateException("Code already consumed"))
        if (System.currentTimeMillis() > issued.expiresAt) return Result.failure(IllegalStateException("Code expired (>60s)"))
        if (issued.packageName != callingPackage) return Result.failure(SecurityException("Calling package mismatch"))

        // Verify PKCE
        if (issued.codeChallengeMethod == "S256") {
            val md = MessageDigest.getInstance("SHA-256")
            val hash = md.digest(codeVerifier.toByteArray(Charsets.US_ASCII))
            val computedChallenge = Base64.encodeToString(hash, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            if (computedChallenge != issued.codeChallenge) {
                return Result.failure(SecurityException("PKCE verification failed: invalid code_verifier"))
            }
        } else {
            if (codeVerifier != issued.codeChallenge) {
                return Result.failure(SecurityException("PKCE verification failed: invalid code_verifier"))
            }
        }

        issued.isUsed = true
        return Result.success(issued.userId)
    }
}
