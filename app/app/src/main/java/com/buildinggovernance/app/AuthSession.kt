package com.buildinggovernance.app

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long,
)

