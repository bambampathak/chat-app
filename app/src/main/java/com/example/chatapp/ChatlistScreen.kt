package com.example.chatapp

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import java.text.SimpleDateFormat
import java.util.*
import coil.compose.AsyncImage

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

    val currentUid = FirebaseAuth.getInstance().currentUser?.uid ?: ""

    val userMap = remember { mutableStateMapOf<String, UserProfile>() }

    // 🔥 LOAD FRIENDS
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

    // 🔥 LOAD UNREAD COUNTS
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

    // 🔥 LOAD USERS
    LaunchedEffect(Unit) {
        FirebaseFirestore.getInstance()
            .collection("users")
            .get()
            .addOnSuccessListener { result ->
                result.forEach {
                    val uid = it.getString("uid")
                    val name = it.getString("name")
                    val imageUrl = it.getString("imageUrl") ?: ""
                    if (uid != null && name != null) {
                        userMap[uid] = UserProfile(uid, name, imageUrl)
                    }
                }
            }
    }

    // 🔥 LOAD CHATS
    DisposableEffect(friendIds) {
        val listener = FirebaseFirestore.getInstance()
            .collection("chats")
            .orderBy("timestamp")
            .addSnapshotListener { value, _ ->
                val map = mutableMapOf<String, ChatPreview>()
                value?.documents?.forEach {
                    val sender = it.getString("senderId")
                    val receiver = it.getString("receiverId")
                    val msg = it.getString("message")
                    val time = it.getLong("timestamp") ?: 0L
                    val deletedBy = (it.get("deletedBy") as? List<*>)?.filterIsInstance<String>() ?: emptyList()

                    if (sender == null || receiver == null || msg == null) return@forEach
                    if (sender != currentUid && receiver != currentUid) return@forEach
                    if (deletedBy.contains(currentUid)) return@forEach

                    val otherUserId = if (sender == currentUid) receiver else sender
                    
                    if (!friendIds.contains(otherUserId)) return@forEach

                    val existing = map[otherUserId]
                    if (existing == null || time > existing.timestamp) {
                        map[otherUserId] = ChatPreview(
                            uid = otherUserId,
                            name = "",
                            lastMessage = msg,
                            timestamp = time
                        )
                    }
                }
                chats = map.values.toList().sortedByDescending { it.timestamp }
            }
        onDispose { listener.remove() }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.White
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (chats.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No chats yet. Add some friends!", color = Color.Gray)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(chats) { chat ->
                        val user = userMap[chat.uid]
                        val unreadCount = unreadCounts[chat.uid] ?: 0

                        ChatListItem(
                            user = user ?: UserProfile(chat.uid, "Loading...", ""),
                            lastMessage = chat.lastMessage,
                            timestamp = chat.timestamp,
                            unreadCount = unreadCount,
                            onClick = { onChatClick(user ?: UserProfile(chat.uid, "Unknown", "")) },
                            onLongClick = { chatToDelete = chat }
                        )
                    }
                }
            }

            if (chatToDelete != null) {
                AlertDialog(
                    onDismissRequest = { chatToDelete = null },
                    title = { Text("Delete Chat") },
                    text = { Text("Are you sure you want to delete this full chat? This will hide all messages from your list.") },
                    confirmButton = {
                        TextButton(onClick = {
                            chatToDelete?.let { clearChat(currentUid, it.uid) }
                            chatToDelete = null
                        }) {
                            Text("Delete", color = Color.Red)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { chatToDelete = null }) {
                            Text("Cancel")
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatListItem(
    user: UserProfile,
    lastMessage: String,
    timestamp: Long,
    unreadCount: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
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

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = user.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatTimeChat(timestamp),
                    fontSize = 12.sp,
                    color = if (unreadCount > 0) Color(0xFF25D366) else Color.Gray,
                    fontWeight = if (unreadCount > 0) FontWeight.Bold else FontWeight.Normal
                )
            }
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = lastMessage,
                    color = if (unreadCount > 0) Color.Black else Color.Gray,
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
                            .background(Color(0xFF25D366), CircleShape),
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
