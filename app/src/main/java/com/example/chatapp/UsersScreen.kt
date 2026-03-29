package com.example.chatapp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import coil.compose.AsyncImage
import com.example.chatapp.ui.theme.LocalCustomColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsersScreen(onUserClick: (UserProfile) -> Unit) {
    var users by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var requests by remember { mutableStateOf<List<FriendRequest>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    val currentUserId = FirebaseAuth.getInstance().currentUser?.uid ?: ""
    val accent = LocalCustomColors.current.accent

    // Load users and requests
    DisposableEffect(Unit) {
        val usersListener = FirebaseFirestore.getInstance().collection("users")
            .addSnapshotListener { value, _ ->
                users = value?.documents?.mapNotNull {
                    it.toObject(UserProfile::class.java)
                }?.filter { it.uid != currentUserId } ?: emptyList()
            }

        val requestsListener = FirebaseFirestore.getInstance().collection("friendRequests")
            .whereArrayContains("participants", currentUserId)
            .addSnapshotListener { value, _ ->
                requests = value?.documents?.mapNotNull {
                    it.toObject(FriendRequest::class.java)?.copy(id = it.id)
                } ?: emptyList()
            }

        onDispose {
            usersListener.remove()
            requestsListener.remove()
        }
    }

    val filteredUsers = users.filter {
        it.name.contains(searchQuery, ignoreCase = true)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Attractive Search Bar
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search people", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = accent) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = Color.Gray)
                            }
                        }
                    },
                    shape = RoundedCornerShape(28.dp),
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = accent
                    )
                )
            }

            if (users.isEmpty() && searchQuery.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accent)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    item {
                        Text(
                            text = if (searchQuery.isEmpty()) "Discover" else "Search Results",
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            letterSpacing = 1.sp
                        )
                    }
                    
                    if (filteredUsers.isEmpty() && searchQuery.isNotEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                                Text("No results for \"$searchQuery\"", color = Color.Gray)
                            }
                        }
                    }

                    items(filteredUsers, key = { it.uid }) { user ->
                        val request = requests.find { 
                            (it.from == currentUserId && it.to == user.uid) || (it.from == user.uid && it.to == currentUserId)
                        }

                        UserListItemModern(
                            user = user,
                            request = request,
                            currentUserId = currentUserId,
                            accent = accent,
                            onChatClick = { onUserClick(user) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UserListItemModern(
    user: UserProfile,
    request: FriendRequest?,
    currentUserId: String,
    accent: Color,
    onChatClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Custom Avatar without random URL
        UserAvatarSmall(user = user, accent = accent)

        Spacer(modifier = Modifier.width(16.dp))

        Text(
            text = user.name, 
            modifier = Modifier.weight(1f),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        // Action Buttons
        Row(verticalAlignment = Alignment.CenterVertically) {
            when {
                request == null -> {
                    Button(
                        onClick = { sendFriendRequest(currentUserId, user.uid) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Default.PersonAdd, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                request.status == "pending" && request.from == currentUserId -> {
                    FilledTonalButton(
                        onClick = { },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(36.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Text("Pending", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                request.status == "pending" && request.to == currentUserId -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { acceptFriendRequest(request.id) },
                            modifier = Modifier
                                .size(36.dp)
                                .background(accent.copy(alpha = 0.1f), CircleShape)
                        ) {
                            Icon(Icons.Default.Check, null, tint = accent, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = { rejectFriendRequest(request.id) },
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color.Red.copy(alpha = 0.1f), CircleShape)
                        ) {
                            Icon(Icons.Default.Clear, null, tint = Color.Red, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                request.status == "accepted" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onChatClick,
                            modifier = Modifier
                                .size(36.dp)
                                .background(accent.copy(alpha = 0.1f), CircleShape)
                        ) {
                            Icon(Icons.Default.Chat, null, tint = accent, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = { removeFriend(request.id) },
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color.Red.copy(alpha = 0.1f), CircleShape)
                        ) {
                            Icon(Icons.Default.PersonRemove, null, tint = Color.Red, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UserAvatarSmall(user: UserProfile, accent: Color) {
    if (!user.imageUrl.isNullOrEmpty()) {
        AsyncImage(
            model = user.imageUrl,
            contentDescription = null,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            val initial = user.name.firstOrNull()?.uppercase() ?: "?"
            Text(
                text = initial,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
    }
}

fun sendFriendRequest(from: String, to: String) {
    val request = hashMapOf(
        "from" to from,
        "to" to to,
        "status" to "pending",
        "timestamp" to System.currentTimeMillis(),
        "participants" to listOf(from, to)
    )
    FirebaseFirestore.getInstance().collection("friendRequests").add(request)
}

fun acceptFriendRequest(requestId: String) {
    FirebaseFirestore.getInstance().collection("friendRequests").document(requestId)
        .update("status", "accepted")
}

fun rejectFriendRequest(requestId: String) {
    FirebaseFirestore.getInstance().collection("friendRequests").document(requestId)
        .delete()
}

fun removeFriend(requestId: String) {
    FirebaseFirestore.getInstance().collection("friendRequests").document(requestId)
        .delete()
}
