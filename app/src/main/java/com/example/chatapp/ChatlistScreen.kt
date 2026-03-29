package com.example.chatapp

import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Filter
import java.text.SimpleDateFormat
import java.util.*
import coil.compose.AsyncImage
import com.example.chatapp.ui.theme.LocalCustomColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatListScreen(
    onChatClick: (UserProfile) -> Unit,
    onProfileClick: () -> Unit
) {
    var chats by remember { mutableStateOf<List<ChatPreview>>(emptyList()) }
    var friendIds by remember { mutableStateOf<List<String>>(emptyList()) }
    val unreadCounts = remember { mutableStateMapOf<String, Int>() }
    var chatToDelete by remember { mutableStateOf<ChatPreview?>(null) }
    val userMap = remember { mutableStateMapOf<String, UserProfile>() }
    
    val currentUid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
    val accent = LocalCustomColors.current.accent

    // Load Friends
    DisposableEffect(currentUid) {
        if (currentUid.isEmpty()) return@DisposableEffect onDispose {}
        val listener = FirebaseFirestore.getInstance().collection("friendRequests")
            .whereArrayContains("participants", currentUid)
            .whereEqualTo("status", "accepted")
            .addSnapshotListener { value, _ ->
                friendIds = value?.documents?.mapNotNull {
                    val from = it.getString("from") ?: ""
                    val to = it.getString("to") ?: ""
                    if (from == currentUid) to else from
                } ?: emptyList()
            }
        onDispose { listener.remove() }
    }

    // Load Users
    DisposableEffect(currentUid) {
        if (currentUid.isEmpty()) return@DisposableEffect onDispose {}
        val listener = FirebaseFirestore.getInstance().collection("users")
            .addSnapshotListener { result, _ ->
                result?.forEach {
                    val profile = it.toObject(UserProfile::class.java)
                    if (profile != null) {
                        userMap[profile.uid] = profile
                    }
                }
            }
        onDispose { listener.remove() }
    }

    // Load Unread Counts
    DisposableEffect(currentUid) {
        if (currentUid.isEmpty()) return@DisposableEffect onDispose {}
        val listener = FirebaseFirestore.getInstance().collection("chats")
            .whereEqualTo("receiverId", currentUid)
            .whereEqualTo("isRead", false)
            .addSnapshotListener { value, _ ->
                val counts = mutableMapOf<String, Int>()
                value?.documents?.forEach { doc ->
                    val senderId = doc.getString("senderId") ?: ""
                    val deletedBy = (doc.get("deletedBy") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                    if (!deletedBy.contains(currentUid)) {
                        counts[senderId] = (counts[senderId] ?: 0) + 1
                    }
                }
                unreadCounts.clear()
                unreadCounts.putAll(counts)
            }
        onDispose { listener.remove() }
    }

    // Load Chats
    DisposableEffect(friendIds, currentUid) {
        if (currentUid.isEmpty()) return@DisposableEffect onDispose {}
        val listener = FirebaseFirestore.getInstance()
            .collection("chats")
            .where(Filter.or(
                Filter.equalTo("senderId", currentUid),
                Filter.equalTo("receiverId", currentUid)
            ))
            .addSnapshotListener { value, _ ->
                val map = mutableMapOf<String, ChatPreview>()
                value?.documents?.forEach {
                    val sender = it.getString("senderId")
                    val receiver = it.getString("receiverId")
                    val msg = it.getString("message")
                    val time = it.getLong("timestamp") ?: 0L
                    val deletedBy = (it.get("deletedBy") as? List<*>)?.filterIsInstance<String>() ?: emptyList()

                    if (sender == null || receiver == null || msg == null) return@forEach
                    if (deletedBy.contains(currentUid)) return@forEach

                    val otherUserId = if (sender == currentUid) receiver else sender
                    if (!friendIds.contains(otherUserId)) return@forEach

                    val existing = map[otherUserId]
                    if (existing == null || time > existing.timestamp) {
                        map[otherUserId] = ChatPreview(otherUserId, "", msg, time)
                    }
                }
                chats = map.values.toList().sortedByDescending { it.timestamp }
            }
        onDispose { listener.remove() }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (chats.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No conversations yet", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f), fontSize = 16.sp)
                    TextButton(onClick = { /* Could navigate to users */ }) {
                        Text("Find friends to chat with", color = accent)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)
            ) {
                items(chats, key = { it.uid }) { chat ->
                    val user = userMap[chat.uid]
                    val unreadCount = unreadCounts[chat.uid] ?: 0

                    ChatListItemModern(
                        user = user ?: UserProfile(chat.uid, "User", ""),
                        lastMessage = chat.lastMessage,
                        timestamp = chat.timestamp,
                        unreadCount = unreadCount,
                        accentColor = accent,
                        onClick = { onChatClick(user ?: UserProfile(chat.uid, "User", "")) },
                        onLongClick = { chatToDelete = chat }
                    )
                }
            }
        }

        if (chatToDelete != null) {
            AlertDialog(
                onDismissRequest = { chatToDelete = null },
                title = { Text("Delete Chat", fontWeight = FontWeight.Bold) },
                text = { Text("This will hide the conversation from your list.") },
                confirmButton = {
                    TextButton(onClick = {
                        chatToDelete?.let { clearChat(currentUid, it.uid) }
                        chatToDelete = null
                    }) {
                        Text("Delete", color = Color.Red, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { chatToDelete = null }) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                    }
                },
                shape = RoundedCornerShape(28.dp),
                containerColor = MaterialTheme.colorScheme.surface
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatListItemModern(
    user: UserProfile,
    lastMessage: String,
    timestamp: Long,
    unreadCount: Int,
    accentColor: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // No random avatar, use initials if no image
        UserAvatarLarge(user = user, accent = accentColor)

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = user.name,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatTimeChat(timestamp),
                    fontSize = 12.sp,
                    color = if (unreadCount > 0) accentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    fontWeight = if (unreadCount > 0) FontWeight.Bold else FontWeight.Normal
                )
            }
            
            Spacer(modifier = Modifier.height(2.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = lastMessage,
                    color = if (unreadCount > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 1,
                    fontSize = 14.sp,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (unreadCount > 0) FontWeight.Medium else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(22.dp)
                            .background(accentColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = unreadCount.toString(),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UserAvatarLarge(user: UserProfile, accent: Color) {
    if (!user.imageUrl.isNullOrEmpty()) {
        AsyncImage(
            model = user.imageUrl,
            contentDescription = null,
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            val initial = user.name.firstOrNull()?.uppercase() ?: "?"
            Text(
                text = initial,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
    }
}

// 🔥 TIME FORMAT
fun formatTimeChat(timestamp: Long): String {
    val calendar = Calendar.getInstance()
    calendar.timeInMillis = timestamp
    val now = Calendar.getInstance()
    
    return if (calendar.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
        calendar.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
    ) {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(timestamp))
    } else if (calendar.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
        calendar.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR) - 1
    ) {
        "Yesterday"
    } else {
        SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(Date(timestamp))
    }
}
