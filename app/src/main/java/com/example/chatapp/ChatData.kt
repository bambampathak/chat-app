package com.example.chatapp

data class ChatData(
    val id: String = "",
    val senderId: String = "",
    val receiverId: String = "",
    val message: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val deletedBy: List<String> = emptyList(),
    val deletedForEveryone: Boolean = false,
    val isRead: Boolean = false,
    val isDelivered: Boolean = false
)