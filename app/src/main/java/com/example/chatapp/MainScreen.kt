package com.example.chatapp

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.chatapp.navigation.BottomNavItem

@Composable
fun MainScreen(navController: NavController) {

    val bottomNavController = rememberNavController()

    Scaffold(
        bottomBar = {
            NavigationBar {

                val items = listOf(
                    BottomNavItem.Chats,
                    BottomNavItem.Users,
                    BottomNavItem.Status,
                    BottomNavItem.Profile
                )

                val currentRoute =
                    bottomNavController.currentBackStackEntryAsState().value?.destination?.route

                items.forEach { item ->
                    NavigationBarItem(
                        selected = currentRoute == item.route,
                        onClick = {
                            bottomNavController.navigate(item.route) {
                                popUpTo("chats")
                                launchSingleTop = true
                            }
                        },
                        icon = { Icon(item.icon, null) },
                        label = { Text(item.title) }
                    )
                }
            }
        }
    ) { padding ->

        NavHost(
            navController = bottomNavController,
            startDestination = "chats",
            modifier = Modifier.padding(padding)
        ) {

            composable("chats") {
                ChatListScreen(
                    onChatClick = { user ->
                        navController.navigate("chat/${user.uid}/${user.name}")
                    },
                    onProfileClick = {
                        bottomNavController.navigate("profile")
                    }
                )
            }

            composable("users") {
                UsersScreen(
                    onUserClick = { user ->
                        navController.navigate("chat/${user.uid}/${user.name}")
                    }
                )
            }

            composable("status") {
                StatusScreen(navController)
            }

            composable("profile") {
                ProfileSetupScreen(
                    onProfileCreated = {
                        bottomNavController.navigate("chats")
                    },
                    onBack = {
                        bottomNavController.popBackStack()
                    },
                    onLogout = {
                        navController.navigate("auth") {
                            popUpTo(0)
                        }
                    }
                )
            }
        }
    }
}