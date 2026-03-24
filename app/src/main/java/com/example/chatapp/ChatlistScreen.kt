package com.example.chatapp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import coil.compose.AsyncImage
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip

@Composable
fun ChatListScreen(
    onChatClick: (UserProfile) -> Unit,
    onProfileClick: () -> Unit
) {

    var chats by remember { mutableStateOf<List<ChatPreview>>(emptyList()) }

    val currentUid = FirebaseAuth.getInstance().currentUser?.uid

    // 🔥 अब UserProfile store होगा (name + imageUrl)
    val userMap = remember { mutableStateMapOf<String, UserProfile>() }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {

        // 🔥 TOP BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Chats")
        }

        // 🔥 LOAD USERS (name + imageUrl)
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
        LaunchedEffect(Unit) {

            FirebaseFirestore.getInstance()
                .collection("chats")
                .orderBy("timestamp")
                .addSnapshotListener { value, _ ->

                    val map = mutableMapOf<String, ChatPreview>()

                    value?.documents?.forEach {

                        val sender = it.getString("senderId")
                        val receiver = it.getString("receiverId")
                        val msg = it.getString("message")
                        val time = it.getLong("timestamp") ?: 0L

                        if (sender == null || receiver == null || msg == null) return@forEach

                        val otherUserId =
                            if (sender == currentUid) receiver else sender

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

                    chats = map.values.toList()
                }
        }

        // 🔥 CHAT LIST
        LazyColumn(
            modifier = Modifier.weight(1f)
        ) {

            items(chats) { chat ->

                val user = userMap[chat.uid]

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onChatClick(
                                user ?: UserProfile(chat.uid, "Unknown", "")
                            )
                        }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    // 🔥 PROFILE IMAGE (DP)
                    AsyncImage(
                        model = user?.imageUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {

                        Text(
                            text = user?.name ?: "Loading..."
                        )

                        Text(
                            text = chat.lastMessage,
                            color = Color.Gray
                        )
                    }

                    Text(text = formatTime(chat.timestamp))
                }
            }
        }
    }
}

// 🔥 TIME FORMAT
fun formatTime(timestamp: Long): String {
    val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}