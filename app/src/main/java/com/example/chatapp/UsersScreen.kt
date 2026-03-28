package com.example.chatapp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsersScreen(onUserClick: (UserProfile) -> Unit) {

    var users by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var requests by remember { mutableStateOf<List<FriendRequest>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    val currentUserId = FirebaseAuth.getInstance().currentUser?.uid ?: ""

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
        color = Color.White
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Attractive Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                placeholder = { Text("Search friends by name...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF25D366)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = Color.Gray)
                        }
                    }
                },
                shape = RoundedCornerShape(24.dp),
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFFF0F2F5),
                    unfocusedContainerColor = Color(0xFFF0F2F5),
                    disabledContainerColor = Color(0xFFF0F2F5),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                )
            )

            if (users.isEmpty() && searchQuery.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF25D366))
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    item {
                        Text(
                            text = if (searchQuery.isEmpty()) "Discover People" else "Search Results",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Gray
                        )
                    }
                    
                    if (filteredUsers.isEmpty() && searchQuery.isNotEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("No users found matching \"$searchQuery\"", color = Color.Gray)
                            }
                        }
                    }

                    items(filteredUsers) { user ->
                        val request = requests.find { 
                            (it.from == currentUserId && it.to == user.uid) || (it.from == user.uid && it.to == currentUserId)
                        }

                        UserListItem(
                            user = user,
                            request = request,
                            currentUserId = currentUserId,
                            onChatClick = { onUserClick(user) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UserListItem(
    user: UserProfile,
    request: FriendRequest?,
    currentUserId: String,
    onChatClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = user.imageUrl.takeIf { it.isNotEmpty() } ?: "https://i.pravatar.cc/150?u=${user.uid}",
            contentDescription = null,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(Color(0xFFF0F2F5)),
            contentScale = ContentScale.Crop
        )

        Spacer(modifier = Modifier.width(16.dp))

        Text(
            text = user.name, 
            modifier = Modifier.weight(1f),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.Black
        )

        Box(modifier = Modifier.wrapContentWidth()) {
            when {
                request == null -> {
                    Button(
                        onClick = { sendFriendRequest(currentUserId, user.uid) },
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.PersonAdd, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add", fontSize = 14.sp)
                    }
                }
                request.status == "pending" && request.from == currentUserId -> {
                    OutlinedButton(
                        onClick = { /* Could add cancel request */ },
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Gray),
                        border = BorderStroke(1.dp, Color.LightGray)
                    ) {
                        Text("Pending", fontSize = 14.sp)
                    }
                }
                request.status == "pending" && request.to == currentUserId -> {
                    Row {
                        Button(
                            onClick = { acceptFriendRequest(request.id) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                            modifier = Modifier.size(36.dp),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { rejectFriendRequest(request.id) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                            modifier = Modifier.size(36.dp),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("✕", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                request.status == "accepted" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onChatClick,
                            modifier = Modifier.background(Color(0xFFE7FCEF), CircleShape).size(36.dp)
                        ) {
                            Icon(Icons.Default.Chat, null, tint = Color(0xFF25D366), modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = { removeFriend(request.id) },
                            modifier = Modifier.background(Color(0xFFFEF2F2), CircleShape).size(36.dp)
                        ) {
                            Icon(Icons.Default.PersonRemove, null, tint = Color(0xFFE53935), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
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
