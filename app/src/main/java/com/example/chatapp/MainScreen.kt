package com.example.chatapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.chatapp.navigation.BottomNavItem
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(navController: NavController) {

    val bottomNavController = rememberNavController()
    val currentUserId = FirebaseAuth.getInstance().currentUser?.uid ?: ""
    var pendingRequestCount by remember { mutableStateOf(0) }

    // 🔥 Listen for pending friend requests
    DisposableEffect(currentUserId) {
        if (currentUserId.isEmpty()) return@DisposableEffect onDispose {}
        
        val listener = FirebaseFirestore.getInstance().collection("friendRequests")
            .whereEqualTo("to", currentUserId)
            .whereEqualTo("status", "pending")
            .addSnapshotListener { value, _ ->
                pendingRequestCount = value?.documents?.size ?: 0
            }
        onDispose { listener.remove() }
    }

    val currentRoute = bottomNavController.currentBackStackEntryAsState().value?.destination?.route
    
    val title = when (currentRoute) {
        "chats" -> "ChatApp"
        "users" -> "Friends"
        "status" -> "Status"
        "profile" -> "Profile"
        else -> "ChatApp"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        text = title, 
                        fontWeight = FontWeight.Bold,
                        color = if (title == "ChatApp") Color(0xFF25D366) else Color.Black,
                        fontSize = 22.sp
                    ) 
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White,
                    titleContentColor = Color.Black
                ),
                windowInsets = WindowInsets.statusBars
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = Color.White,
                tonalElevation = 8.dp
            ) {

                val items = listOf(
                    BottomNavItem.Chats,
                    BottomNavItem.Users,
                    BottomNavItem.Status,
                    BottomNavItem.Profile
                )

                items.forEach { item ->
                    NavigationBarItem(
                        selected = currentRoute == item.route,
                        onClick = {
                            if (currentRoute != item.route) {
                                bottomNavController.navigate(item.route) {
                                    popUpTo("chats")
                                    launchSingleTop = true
                                }
                            }
                        },
                        icon = {
                            if (item == BottomNavItem.Users && pendingRequestCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(containerColor = Color(0xFF25D366)) {
                                            Text(pendingRequestCount.toString(), color = Color.White)
                                        }
                                    }
                                ) {
                                    Icon(item.icon, null)
                                }
                            } else {
                                Icon(item.icon, null)
                            }
                        },
                        label = { Text(item.title) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFF25D366),
                            selectedTextColor = Color(0xFF25D366),
                            indicatorColor = Color(0xFFE7FCEF),
                            unselectedIconColor = Color.Gray,
                            unselectedTextColor = Color.Gray
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            NavHost(
                bottomNavController,
                startDestination = "chats"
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
}