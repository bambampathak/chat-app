package com.example.chatapp

data class Status (
    val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val mediaUrl: String = "",
    val text: String = "",
    val type: String = "",
    val timestamp: Long = 0L,
    val musicUrl: String = "",
    val seenBy: List<String> = emptyList()
)