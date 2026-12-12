package com.tournees.gpsproto

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
