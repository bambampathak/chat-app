package com.example.chatapp

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusScreen(navController: NavController) {

    val currentUserId = FirebaseAuth.getInstance().currentUser?.uid ?: ""
    var showSheet by remember { mutableStateOf(false) }
    var statusList by remember { mutableStateOf<List<Status>>(emptyList()) }
    var isUploading by remember { mutableStateOf(false) }
    val userMap = remember { mutableStateMapOf<String, UserProfile>() }
    var friendIds by remember { mutableStateOf<List<String>>(emptyList()) }

    // Load users
    DisposableEffect(Unit) {
        val listener = FirebaseFirestore.getInstance().collection("users").addSnapshotListener { value, _ ->
            value?.documents?.forEach { doc ->
                doc.toObject(UserProfile::class.java)?.let { userMap[it.uid] = it }
            }
        }
        onDispose { listener.remove() }
    }

    // 🔥 LOAD FRIENDS
    DisposableEffect(currentUserId) {
        if (currentUserId.isEmpty()) return@DisposableEffect onDispose {}
        
        val listener = FirebaseFirestore.getInstance().collection("friendRequests")
            .whereArrayContains("participants", currentUserId)
            .whereEqualTo("status", "accepted")
            .addSnapshotListener { value, _ ->
                friendIds = value?.documents?.mapNotNull {
                    val from = it.getString("from") ?: ""
                    val to = it.getString("to") ?: ""
                    if (from == currentUserId) to else from
                } ?: emptyList()
            }
        onDispose { listener.remove() }
    }

    // Load and Cleanup Statuses (24h logic)
    DisposableEffect(Unit) {
        val listener = FirebaseFirestore.getInstance().collection("status").addSnapshotListener { value, _ ->
            val now = System.currentTimeMillis()
            val validList = mutableListOf<Status>()
            value?.documents?.forEach { doc ->
                val status = doc.toObject(Status::class.java)?.copy(id = doc.id)
                if (status != null) {
                    if (now - status.timestamp <= 24 * 60 * 60 * 1000) {
                        validList.add(status)
                    } else {
                        FirebaseFirestore.getInstance().collection("status").document(doc.id).delete()
                    }
                }
            }
            statusList = validList
        }
        onDispose { listener.remove() }
    }

    fun uploadStatus(uri: Uri, type: String) {
        isUploading = true
        val ref = FirebaseStorage.getInstance().reference.child("status/${System.currentTimeMillis()}")
        ref.putFile(uri).addOnSuccessListener {
            ref.downloadUrl.addOnSuccessListener { url ->
                val status = Status(
                    userId = currentUserId,
                    mediaUrl = url.toString(),
                    type = type,
                    timestamp = System.currentTimeMillis()
                )
                FirebaseFirestore.getInstance().collection("status").add(status)
                isUploading = false
            }
        }.addOnFailureListener { isUploading = false }
    }

    val imageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { 
        it?.let { uploadStatus(it, "image") } 
    }
    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { 
        it?.let { uploadStatus(it, "video") } 
    }

    // 🔥 FILTER STATUS: Only mine or from friends
    val filteredStatus = statusList.filter { it.userId == currentUserId || friendIds.contains(it.userId) }
    val groupedStatus = filteredStatus.groupBy { it.userId }
    val myStatuses = statusList.filter { it.userId == currentUserId }.sortedByDescending { it.timestamp }
    
    // Check if all my statuses have been seen by me
    val isMyStatusSeen = myStatuses.isNotEmpty() && myStatuses.all { it.seenBy.contains(currentUserId) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.White
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                // My Status Section
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { 
                                if (myStatuses.isNotEmpty()) navController.navigate("statusViewer/$currentUserId")
                                else showSheet = true
                            }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            val displayImg = if (myStatuses.isNotEmpty()) {
                                myStatuses.first().mediaUrl
                            } else {
                                userMap[currentUserId]?.imageUrl.takeIf { !it.isNullOrEmpty() } ?: "https://i.pravatar.cc/150?u=$currentUserId"
                            }
                            
                            AsyncImage(
                                model = displayImg,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 2.dp, 
                                        color = if (myStatuses.isEmpty() || isMyStatusSeen) Color.Gray else Color(0xFF25D366), 
                                        shape = CircleShape
                                    ),
                                contentScale = ContentScale.Crop
                            )
                            if (myStatuses.isEmpty()) {
                                Surface(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .offset(x = 2.dp, y = 2.dp),
                                    shape = CircleShape,
                                    color = Color(0xFF25D366),
                                    border = BorderStroke(2.dp, Color.White)
                                ) {
                                    Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.padding(2.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("My status", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.Black)
                            Text(
                                if (myStatuses.isEmpty()) "Tap to add status update" 
                                else formatStatusTimeLocal(myStatuses.first().timestamp),
                                color = Color.Gray,
                                fontSize = 14.sp
                            )
                        }
                        
                        if (myStatuses.isNotEmpty()) {
                            IconButton(onClick = { navController.navigate("myStatusDetail") }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Status Menu", tint = Color.Gray)
                            }
                        }
                    }
                }

                // Divider and Header
                item {
                    Text(
                        "Recent updates",
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFF0F2F5))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Gray
                    )
                }

                // Other Users' Statuses
                val otherUserIds = groupedStatus.keys.filter { it != currentUserId }.toList()
                if (otherUserIds.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No recent updates", color = Color.Gray, fontSize = 14.sp)
                        }
                    }
                } else {
                    items(otherUserIds) { userId ->
                        val user = userMap[userId]
                        val userStatuses = groupedStatus[userId] ?: emptyList()
                        val isSeen = userStatuses.all { it.seenBy.contains(currentUserId) }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { navController.navigate("statusViewer/$userId") }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                val ringColor = if (isSeen) Color.Gray else Color(0xFF25D366)
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .border(2.dp, ringColor, CircleShape)
                                )
                                AsyncImage(
                                    model = user?.imageUrl.takeIf { !it.isNullOrEmpty() } ?: "https://i.pravatar.cc/150?u=$userId",
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(
                                    user?.name ?: "User",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = Color.Black
                                )
                                Text(
                                    formatStatusTimeLocal(userStatuses.maxBy { it.timestamp }.timestamp),
                                    color = Color.Gray,
                                    fontSize = 14.sp
                                )
                            }
                        }
                        Divider(
                            modifier = Modifier.padding(start = 92.dp),
                            color = Color(0xFFF0F2F5),
                            thickness = 0.5.dp
                        )
                    }
                }
            }

            // Status FAB (Camera Alt)
            FloatingActionButton(
                onClick = { showSheet = true },
                containerColor = Color(0xFF25D366),
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = "Add Status")
            }
            
            if (isUploading) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF25D366))
                }
            }
        }
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            containerColor = Color.White
        ) {
            Column(modifier = Modifier.padding(24.dp).fillMaxWidth()) {
                Text("Post a new status", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.Black)
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatusOption(
                        icon = Icons.Default.CameraAlt,
                        label = "Photo",
                        color = Color(0xFF25D366),
                        onClick = { showSheet = false; imageLauncher.launch("image/*") }
                    )
                    StatusOption(
                        icon = Icons.Default.CameraAlt,
                        label = "Video",
                        color = Color(0xFFE53935),
                        onClick = { showSheet = false; videoLauncher.launch("video/*") }
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
fun StatusOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Surface(
            modifier = Modifier.size(56.dp),
            shape = CircleShape,
            color = color.copy(alpha = 0.1f)
        ) {
            Icon(icon, null, tint = color, modifier = Modifier.padding(16.dp))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.Black)
    }
}

fun formatStatusTimeLocal(timestamp: Long): String {
    val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
