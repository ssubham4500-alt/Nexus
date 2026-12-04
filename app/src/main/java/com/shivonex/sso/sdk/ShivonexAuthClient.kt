package com.shivonex.sso.sdk

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

/**
 * Shivonex Global Account Single Sign-On (SSO) Client for Android.
 *
 * Implements the standard OAuth 2.0 PKCE (Proof Key for Code Exchange - RFC 7636)
 * authorization code flow, providing seamless "Continue with Shivonex" sign-in
 * across Android applications.
 */
class ShivonexAuthClient(
    private val context: Context,
    val clientId: String,
    val redirectUri: String = "shivonex-auth://oauth2callback",
    private val backendBaseUrl: String = "http://10.0.2.2:8085/api"
) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private var activeCodeVerifier: String? = null
    private var activeState: String? = null

    /**
     * Generates a high-entropy cryptographic code_verifier according to RFC 7636.
     */
    fun generateCodeVerifier(): String {
        val secureRandom = SecureRandom()
        val code = ByteArray(32)
        secureRandom.nextBytes(code)
        val verifier = Base64.encodeToString(code, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        activeCodeVerifier = verifier
        return verifier
    }

    /**
     * Calculates the SHA-256 PKCE code_challenge from code_verifier.
     */
    fun generateCodeChallenge(verifier: String): String {
        val bytes = verifier.toByteArray(StandardCharsets.US_ASCII)
        val messageDigest = MessageDigest.getInstance("SHA-256")
        messageDigest.update(bytes, 0, bytes.size)
        val digest = messageDigest.digest()
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    /**
     * Builds an explicit or deep-link Intent to trigger the Shivonex SSO authorization flow.
     */
    fun createAuthorizationIntent(
        scope: String = "openid profile email search"
    ): Intent {
        val verifier = generateCodeVerifier()
        val challenge = generateCodeChallenge(verifier)
        val state = Base64.encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) }, Base64.URL_SAFE or Base64.NO_WRAP)
        activeState = state

        val authUri = Uri.parse("shivonex-auth://authorize").buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("scope", scope)
            .appendQueryParameter("state", state)
            .build()

        return Intent(Intent.ACTION_VIEW, authUri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
    }

    /**
     * Extracts authorization code from the returned redirect Uri.
     */
    fun parseAuthorizationCode(uri: Uri): Pair<String?, String?> {
        val code = uri.getQueryParameter("code")
        val error = uri.getQueryParameter("error")
        return Pair(code, error)
    }

    /**
     * Exchanges the single-use authorization code with PKCE verification for tokens.
     */
    suspend fun exchangeToken(
        code: String,
        verifier: String? = activeCodeVerifier
    ): ShivonexAuthResult = withContext(Dispatchers.IO) {
        val codeVerifier = verifier ?: activeCodeVerifier
        if (codeVerifier == null) {
            return@withContext ShivonexAuthResult.Error("Missing PKCE code_verifier for token exchange.")
        }

        val candidateBaseUrls = listOf(
            backendBaseUrl,
            backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        val payload = JSONObject().apply {
            put("grant_type", "authorization_code")
            put("code", code)
            put("code_verifier", codeVerifier)
            put("client_id", clientId)
            put("redirect_uri", redirectUri)
        }.toString()

        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder()
                    .url("$base/oauth/token")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                val res = httpClient.newCall(req).execute()
                val body = res.body?.string() ?: ""
                val root = JSONObject(body)

                if (res.isSuccessful && root.has("access_token")) {
                    val accessToken = root.getString("access_token")
                    val idToken = root.optString("id_token", null)
                    val expiresIn = root.optLong("expires_in", 604800)
                    val userObj = root.optJSONObject("user")

                    val user = ShivonexUser(
                        id = userObj?.optString("id", "") ?: "",
                        email = userObj?.optString("email", "") ?: "",
                        name = userObj?.optString("name", "NEXUS User") ?: "NEXUS User",
                        avatarUrl = userObj?.optString("picture")
                    )

                    return@withContext ShivonexAuthResult.Success(
                        accessToken = accessToken,
                        idToken = idToken,
                        expiresIn = expiresIn,
                        user = user
                    )
                } else {
                    val errMsg = root.optString("error_description", root.optString("error", "Token exchange failed."))
                    return@withContext ShivonexAuthResult.Error(errMsg)
                }
            } catch (e: Exception) {
                // Continue to next candidate URL
            }
        }

        ShivonexAuthResult.Error("Network error: Could not reach NEXUS Token Endpoint.")
    }
}
