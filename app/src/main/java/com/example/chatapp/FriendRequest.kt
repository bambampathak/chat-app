package com.example.chatapp

data class FriendRequest(
    val id: String = "",
    val from: String = "",
    val to: String = "",
    val status: String = "pending", // pending, accepted
    val timestamp: Long = System.currentTimeMillis(),
    val participants: List<String> = emptyList()
)
