package com.example.chatapp.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.*



sealed class BottomNavItem(
    val route: String,
    val title: String,
    val icon: ImageVector
) {
    object Chats : BottomNavItem("chats", "Chats", Icons.Default.Send )
    object Users : BottomNavItem("users", "Users", Icons.Default.Person)
    object Status : BottomNavItem("status", "Status", Icons.Default.Info)
    object Profile : BottomNavItem("profile", "Profile", Icons.Default.AccountCircle)
}