package com.example.chatapp

data class ChatPreview(
    val uid: String,
    val name: String,
    val lastMessage: String,
    val timestamp: Long
)