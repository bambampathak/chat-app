package com.example.chatapp

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.chatapp.ui.theme.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(navController: NavController, onThemeChange: (Color) -> Unit) {
    val bottomNavController = rememberNavController()
    val currentUserId = FirebaseAuth.getInstance().currentUser?.uid ?: ""
    var pendingRequestCount by remember { mutableStateOf(0) }
    var showThemePicker by remember { mutableStateOf(false) }

    val accent = LocalCustomColors.current.accent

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

    val navBackStackEntry by bottomNavController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    
    val title = when (currentRoute) {
        "chats" -> "Messages"
        "users" -> "Friends"
        "status" -> "Updates"
        "profile" -> "Settings"
        else -> "Messages"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { 
                    AnimatedContent(targetState = title, label = "title") { targetTitle ->
                        Text(targetTitle, fontWeight = FontWeight.Bold, fontSize = 24.sp) 
                    }
                },
                actions = {
                    IconButton(onClick = { showThemePicker = true }) {
                        Icon(Icons.Default.Palette, null, tint = accent)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                modifier = Modifier.navigationBarsPadding()
            ) {
                val items = listOf(BottomNavItem.Chats, BottomNavItem.Users, BottomNavItem.Status, BottomNavItem.Profile)
                items.forEach { item ->
                    val isSelected = currentRoute == item.route
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = {
                            if (currentRoute != item.route) {
                                bottomNavController.navigate(item.route) { 
                                    popUpTo("chats")
                                    launchSingleTop = true 
                                }
                            }
                        },
                        icon = {
                            BadgedBox(
                                badge = { 
                                    if (item == BottomNavItem.Users && pendingRequestCount > 0) {
                                        Badge { Text(pendingRequestCount.toString()) } 
                                    } 
                                }
                            ) {
                                Icon(
                                    imageVector = item.icon, 
                                    contentDescription = item.title
                                )
                            }
                        },
                        label = { 
                            Text(
                                text = item.title,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            ) 
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = accent,
                            selectedTextColor = accent,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            indicatorColor = accent.copy(alpha = 0.1f)
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            NavHost(bottomNavController, startDestination = "chats") {
                composable("chats") { ChatListScreen(onChatClick = { navController.navigate("chat/${it.uid}/${it.name}") }, onProfileClick = {}) }
                composable("users") { UsersScreen(onUserClick = { navController.navigate("chat/${it.uid}/${it.name}") }) }
                composable("status") { StatusScreen(navController) }
                composable("profile") { ProfileSetupScreen(onProfileCreated = { bottomNavController.navigate("chats") }, onBack = { bottomNavController.popBackStack() }, onLogout = { navController.navigate("auth") { popUpTo(0) } }) }
            }

            if (showThemePicker) {
                ThemePickerDialog(
                    onDismiss = { showThemePicker = false },
                    onColorSelect = { onThemeChange(it); showThemePicker = false }
                )
            }
        }
    }
}

@Composable
fun ThemePickerDialog(onDismiss: () -> Unit, onColorSelect: (Color) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose Accent", fontWeight = FontWeight.Bold) },
        text = {
            val colors = listOf(BlueAccent, EmeraldAccent, RoseAccent, VioletAccent, AmberAccent)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                colors.forEach { color ->
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(color)
                            .clickable { onColorSelect(color) }
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = MaterialTheme.colorScheme.onSurface) } },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(28.dp)
    )
}
