package com.example.auth

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class OrbitUser(
    val id: String,
    val email: String,
    val displayName: String,
    val photoUrl: String,
    val role: String = "USER",
    val authProvider: String = "PASSWORD",
    val emailVerified: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val lastActive: Long = System.currentTimeMillis()
)

data class ActiveSession(
    val sessionId: String,
    val appName: String,
    val packageName: String,
    val deviceName: String,
    val createdAt: Long,
    val expiresAt: Long
)

class AccountManager private constructor(private val context: Context) {

    private val auth: FirebaseAuth by lazy { Firebase.auth }
    private val firestore: FirebaseFirestore by lazy { Firebase.firestore }
    private val credentialManager by lazy { CredentialManager.create(context) }

    private val _currentUser = MutableStateFlow<OrbitUser?>(null)
    val currentUser: StateFlow<OrbitUser?> = _currentUser.asStateFlow()

    private val _activeSessions = MutableStateFlow<List<ActiveSession>>(emptyList())
    val activeSessions: StateFlow<List<ActiveSession>> = _activeSessions.asStateFlow()

    init {
        // Observe auth state changes
        auth.addAuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            if (user != null) {
                syncUserProfileFromFirebase(user)
            } else {
                _currentUser.value = null
            }
        }
    }

    private fun syncUserProfileFromFirebase(user: FirebaseUser) {
        val orbitUser = OrbitUser(
            id = user.uid,
            email = user.email ?: "user@nexus.internal",
            displayName = user.displayName ?: (user.email?.substringBefore("@") ?: "Orbit User"),
            photoUrl = user.photoUrl?.toString() ?: "https://api.dicebear.com/7.x/bottts/svg?seed=${user.uid}",
            role = "USER",
            authProvider = if (user.providerData.any { it.providerId == "google.com" }) "GOOGLE" else "PASSWORD",
            emailVerified = user.isEmailVerified,
            createdAt = user.metadata?.creationTimestamp ?: System.currentTimeMillis(),
            lastActive = System.currentTimeMillis()
        )
        _currentUser.value = orbitUser

        // Mirror profile in Firestore
        try {
            val userDoc = hashMapOf(
                "id" to orbitUser.id,
                "email" to orbitUser.email,
                "displayName" to orbitUser.displayName,
                "photoUrl" to orbitUser.photoUrl,
                "role" to orbitUser.role,
                "authProvider" to orbitUser.authProvider,
                "emailVerified" to orbitUser.emailVerified,
                "lastActive" to System.currentTimeMillis()
            )
            firestore.collection("users").document(user.uid).set(userDoc)
        } catch (e: Exception) {
            Log.w("AccountManager", "Firestore sync skipped: ${e.message}")
        }
    }

    /**
     * Create Account with Email and Password
     */
    suspend fun registerWithEmail(email: String, pass: String, displayName: String): Result<OrbitUser> {
        return try {
            val authResult = auth.createUserWithEmailAndPassword(email.trim(), pass).await()
            val firebaseUser = authResult.user ?: throw IllegalStateException("Firebase registration returned empty user")

            val profileUpdate = com.google.firebase.auth.UserProfileChangeRequest.Builder()
                .setDisplayName(displayName.trim())
                .build()
            firebaseUser.updateProfile(profileUpdate).await()

            syncUserProfileFromFirebase(firebaseUser)
            Result.success(_currentUser.value!!)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Sign In with Email and Password
     */
    suspend fun loginWithEmail(email: String, pass: String): Result<OrbitUser> {
        return try {
            val authResult = auth.signInWithEmailAndPassword(email.trim(), pass).await()
            val firebaseUser = authResult.user ?: throw IllegalStateException("Firebase login returned empty user")
            syncUserProfileFromFirebase(firebaseUser)
            Result.success(_currentUser.value!!)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Google Sign-In via Android Credential Manager
     */
    suspend fun signInWithGoogle(webClientId: String): Result<OrbitUser> {
        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(false)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(context, request)
            val credential = result.credential

            if (credential is androidx.credentials.CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val idToken = googleIdTokenCredential.idToken

                val authCredential = GoogleAuthProvider.getCredential(idToken, null)
                val authResult = auth.signInWithCredential(authCredential).await()
                val firebaseUser = authResult.user ?: throw IllegalStateException("Google auth returned empty user")

                syncUserProfileFromFirebase(firebaseUser)
                Result.success(_currentUser.value!!)
            } else {
                Result.failure(IllegalStateException("Unsupported credential type returned"))
            }
        } catch (e: GetCredentialException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun signOut() {
        auth.signOut()
        _currentUser.value = null
    }

    companion object {
        @Volatile
        private var instance: AccountManager? = null

        fun getInstance(context: Context): AccountManager {
            return instance ?: synchronized(this) {
                instance ?: AccountManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
