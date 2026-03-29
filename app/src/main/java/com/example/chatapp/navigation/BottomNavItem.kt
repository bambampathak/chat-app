package com.example.chatapp.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector

sealed class BottomNavItem(
    val route: String,
    val title: String,
    val icon: ImageVector
) {
    object Chats : BottomNavItem("chats", "Chats", Icons.Default.Chat)
    object Users : BottomNavItem("users", "Friends", Icons.Default.People)
    object Status : BottomNavItem("status", "Status", Icons.Default.DonutLarge)
    object Profile : BottomNavItem("profile", "Settings", Icons.Default.Settings)
}
