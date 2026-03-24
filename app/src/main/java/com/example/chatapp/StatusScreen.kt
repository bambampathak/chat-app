package com.example.chatapp

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import kotlin.collections.emptyList

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusScreen(navController: NavController) {

    val context = LocalContext.current
    val currentUserId = FirebaseAuth.getInstance().currentUser?.uid

    var showSheet by remember { mutableStateOf(false) }
    var statusList by remember { mutableStateOf<List<Status>>(emptyList()) }
    var isUploading by remember { mutableStateOf(false) }

    val userMap = remember { mutableStateMapOf<String, UserProfile>() }

    // 🔥 LOAD USERS (DP + NAME)
    LaunchedEffect(Unit) {
        FirebaseFirestore.getInstance()
            .collection("users")
            .addSnapshotListener { value, _ ->
                value?.documents?.forEach {
                    val uid = it.getString("uid") ?: ""
                    val name = it.getString("name") ?: "User"
                    val image = it.getString("imageUrl") ?: ""

                    userMap[uid] = UserProfile(uid, name, image)
                }
            }
    }

    // 🔥 UPLOAD STATUS
    fun uploadStatus(uri: Uri, type: String) {

        isUploading = true

        val ref = FirebaseStorage.getInstance().reference
            .child("status/${System.currentTimeMillis()}")

        ref.putFile(uri)
            .addOnSuccessListener {

                ref.downloadUrl.addOnSuccessListener { url ->

                    val status = Status(
                        userId = currentUserId ?: "",
                        mediaUrl = url.toString(),
                        type = type,
                        seenBy = emptyList(),
                        timestamp = System.currentTimeMillis()
                    )

                    FirebaseFirestore.getInstance()
                        .collection("status")
                        .add(status)

                    isUploading = false
                }
            }
            .addOnFailureListener {
                isUploading = false
            }
    }

    // 🔥 PICKERS
    val imageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { uploadStatus(it, "image") } }

    val videoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { uploadStatus(it, "video") } }

    // 🔥 LOAD STATUS + AUTO DELETE
    LaunchedEffect(Unit) {
        FirebaseFirestore.getInstance()
            .collection("status")
            .addSnapshotListener { value, _ ->

                val now = System.currentTimeMillis()
                val validList = mutableListOf<Status>()

                value?.documents?.forEach {

                    val status = it.toObject(Status::class.java)?.copy(id = it.id)

                    if (status != null) {

                        val diff = now - status.timestamp

                        if (diff <= 24 * 60 * 60 * 1000) {
                            validList.add(status)
                        } else {
                            FirebaseFirestore.getInstance()
                                .collection("status")
                                .document(status.id)
                                .delete()
                        }
                    }
                }

                statusList = validList
            }
    }

    val groupedStatus = statusList.groupBy { it.userId }

    // 🔥 ANIMATION (UPLOAD ROTATE)
    val infiniteTransition = rememberInfiniteTransition()
    val angle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing)
        )
    )

    Box(modifier = Modifier.fillMaxSize()) {

        Column {

            // 🔥 ADD STATUS BUTTON
            Button(
                onClick = { showSheet = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
            ) {
                Text("Add Status")
            }

            LazyRow(modifier = Modifier.padding(10.dp)) {

                items(groupedStatus.keys.toList()) { userId ->

                    val userStatuses = groupedStatus[userId] ?: emptyList()
                    if (userStatuses.isEmpty()) return@items

                    val user = userMap[userId]
                    val currentUserIdLocal = currentUserId

                    val isSeen = userStatuses.all {
                        it.seenBy.contains(currentUserIdLocal)
                    }

                    val borderColor =
                        if (isSeen) Color.Gray else Color(0xFF25D366)

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .padding(8.dp)
                            .clickable {
                                navController.navigate("statusViewer/$userId")
                            }
                    ) {

                        AsyncImage(
                            model = user?.imageUrl ?: "https://i.pravatar.cc/150?img=5",
                            contentDescription = null,
                            modifier = Modifier
                                .size(70.dp)
                                .clip(CircleShape)
                                .border(
                                    3.dp,
                                    if (isUploading && userId == currentUserId)
                                        Color.Yellow
                                    else borderColor,
                                    CircleShape
                                )
                                .graphicsLayer {
                                    if (isUploading && userId == currentUserId) {
                                        rotationZ = angle
                                    }
                                }
                        )

                        Text(user?.name ?: "User", color = Color.White)
                    }
                }
            }
        }

        // 🔥 CAMERA FAB
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .size(65.dp)
                .background(Color(0xFF25D366), CircleShape)
                .clickable { showSheet = true },
            contentAlignment = Alignment.Center
        ) {

            Icon(
                imageVector = Icons.Default.CameraAlt,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(22.dp)
                    .background(Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("+", color = Color(0xFF25D366), fontSize = 13.sp)
            }
        }
    }

    // 🔥 BOTTOM SHEET
    if (showSheet) {
        ModalBottomSheet(onDismissRequest = { showSheet = false }) {

            Column(modifier = Modifier.padding(20.dp)) {

                Text("Choose Status")

                Text("📸 Photo",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showSheet = false
                            imageLauncher.launch("image/*")
                        }
                        .padding(12.dp)
                )

                Text("🎥 Video",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showSheet = false
                            videoLauncher.launch("video/*")
                        }
                        .padding(12.dp)
                )
            }
        }
    }
}