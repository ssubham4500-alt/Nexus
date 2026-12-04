package com.shivonex.sso.sdk

data class ShivonexUser(
    val id: String,
    val email: String,
    val name: String,
    val avatarUrl: String? = null
)

sealed interface ShivonexAuthResult {
    data class Success(
        val accessToken: String,
        val idToken: String?,
        val expiresIn: Long,
        val user: ShivonexUser
    ) : ShivonexAuthResult

    data object Cancelled : ShivonexAuthResult

    data class Error(
        val message: String,
        val cause: Throwable? = null
    ) : ShivonexAuthResult
}
