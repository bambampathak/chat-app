package com.example.chatapp

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusViewerScreen(
    userId: String,
    navController: NavController
) {
    val context = LocalContext.current
    val currentUid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
    val lifecycleOwner = LocalLifecycleOwner.current

    var statusList by remember { mutableStateOf<List<Status>>(emptyList()) }
    var currentIndex by remember { mutableStateOf(0) }
    var userProfile by remember { mutableStateOf<UserProfile?>(null) }
    var replyText by remember { mutableStateOf("") }
    var showSeenList by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    
    // State for auto-advance
    var progress by remember { mutableStateOf(0f) }
    var isPaused by remember { mutableStateOf(false) }
    var currentDuration by remember { mutableStateOf(5000L) }
    var isVideoLoading by remember { mutableStateOf(false) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
        }
    }

    // 🔥 Lifecycle Observer to handle background/foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    isPaused = true
                    exoPlayer.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    // Only resume if it wasn't paused by specific UI interactions
                    if (replyText.isEmpty() && !showSeenList) {
                        isPaused = false
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Load user profile
    LaunchedEffect(userId) {
        FirebaseFirestore.getInstance().collection("users").document(userId).get()
            .addOnSuccessListener { doc ->
                userProfile = doc.toObject(UserProfile::class.java)
            }
    }

    // Load statuses
    DisposableEffect(userId) {
        val listener = FirebaseFirestore.getInstance()
            .collection("status")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { query, _ ->
                val list = query?.documents?.mapNotNull { it.toObject(Status::class.java)?.copy(id = it.id) } ?: emptyList()
                statusList = list.sortedBy { it.timestamp }.filter {
                    val now = System.currentTimeMillis()
                    (now - it.timestamp) <= 24 * 60 * 60 * 1000
                }
            }
        onDispose { listener.remove() }
    }

    // Mark as seen
    LaunchedEffect(currentIndex, statusList) {
        if (statusList.isNotEmpty() && currentIndex < statusList.size) {
            val statusItem = statusList[currentIndex]
            if (!statusItem.seenBy.contains(currentUid)) {
                FirebaseFirestore.getInstance().collection("status").document(statusItem.id)
                    .update("seenBy", FieldValue.arrayUnion(currentUid))
            }
        }
    }

    if (statusList.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White)
        }
        return
    }

    val currentStatus = statusList[currentIndex]

    // 🔥 Reset player and progress on status change
    LaunchedEffect(currentIndex, statusList) {
        if (statusList.isNotEmpty()) {
            val statusItem = statusList[currentIndex]
            progress = 0f
            if (statusItem.type == "video") {
                isVideoLoading = true
                currentDuration = 10000L // Default placeholder
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                exoPlayer.setMediaItem(MediaItem.fromUri(statusItem.mediaUrl))
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
            } else {
                isVideoLoading = false
                currentDuration = 5000L
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
        }
    }

    // 🔥 Update duration when video is ready
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    currentDuration = exoPlayer.duration.coerceAtLeast(1000L)
                    isVideoLoading = false
                } else if (state == Player.STATE_BUFFERING) {
                    isVideoLoading = true
                }
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                isVideoLoading = false
                // Skip if error
                if (currentIndex < statusList.size - 1) currentIndex++ else navController.popBackStack()
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // 🔥 Auto-advance logic
    LaunchedEffect(currentIndex, statusList, isPaused, currentDuration, isVideoLoading) {
        if (statusList.isNotEmpty() && !isPaused && !isVideoLoading) {
            val step = 50L
            while (progress < 1f) {
                if (isPaused || isVideoLoading) break
                delay(step)
                if (currentStatus.type == "video") {
                    progress = (exoPlayer.currentPosition.toFloat() / currentDuration.toFloat()).coerceIn(0f, 1f)
                } else {
                    progress += step.toFloat() / currentDuration.toFloat()
                }
            }

            if (!isPaused && !isVideoLoading && progress >= 0.99f) {
                if (currentIndex < statusList.size - 1) {
                    currentIndex++
                    progress = 0f
                } else {
                    navController.popBackStack()
                }
            }
        }
    }

    LaunchedEffect(isMuted) { exoPlayer.volume = if (isMuted) 0f else 1f }
    LaunchedEffect(isPaused) { if (isPaused) exoPlayer.pause() else if (currentStatus.type == "video") exoPlayer.play() }

    val viewerList = currentStatus.seenBy.filter { it != currentUid }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // CONTENT
        Box(modifier = Modifier.fillMaxSize()) {
            when (currentStatus.type) {
                "image" -> {
                    AsyncImage(
                        model = currentStatus.mediaUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
                "video" -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Display thumbnail while loading to prevent black screen
                        AsyncImage(
                            model = currentStatus.mediaUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                        AndroidView(
                            factory = { context ->
                                PlayerView(context).apply {
                                    player = exoPlayer
                                    useController = false
                                    setBackgroundColor(AndroidColor.TRANSPARENT)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isVideoLoading) {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = Color.White)
                        }
                    }
                }
                "text" -> {
                    Box(modifier = Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text(text = currentStatus.text, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // TAP CONTROLS
        Row(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { if (currentIndex > 0) { currentIndex--; progress = 0f } else navController.popBackStack() })
            Box(modifier = Modifier.weight(1f).fillMaxHeight().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { if (currentIndex < statusList.size - 1) { currentIndex++; progress = 0f } else navController.popBackStack() })
        }

        // GRADIENT OVERLAYS
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                .align(Alignment.TopCenter)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                .align(Alignment.BottomCenter)
        )

        // OVERLAY UI
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                // Segmented Progress Bar
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    statusList.forEachIndexed { index, _ ->
                        LinearProgressIndicator(
                            progress = when { index < currentIndex -> 1f; index == currentIndex -> progress; else -> 0f },
                            modifier = Modifier.weight(1f).height(2.dp).clip(CircleShape),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.3f)
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                // User Info Row
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = userProfile?.imageUrl.takeIf { !it.isNullOrEmpty() } ?: "https://i.pravatar.cc/150?u=$userId",
                        contentDescription = null,
                        modifier = Modifier.size(40.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = userProfile?.name ?: "User", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
                        Text(text = sdf.format(Date(currentStatus.timestamp)), color = Color.LightGray, fontSize = 12.sp)
                    }
                    if (currentStatus.type == "video") {
                        IconButton(onClick = { isMuted = !isMuted }) {
                            Icon(imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp, contentDescription = null, tint = Color.White)
                        }
                    }
                    IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.Default.Close, null, tint = Color.White) }
                }
            }
            
            Spacer(modifier = Modifier.weight(1f))

            // BOTTOM BAR
            Box(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                if (currentStatus.userId == currentUid) {
                    Column(modifier = Modifier.align(Alignment.Center).clickable { isPaused = true; showSeenList = true }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Visibility, null, tint = Color.White, modifier = Modifier.size(24.dp))
                        Text("${viewerList.size} views", color = Color.White, fontSize = 12.sp)
                    }
                } else {
                    TextField(
                        value = replyText,
                        onValueChange = { replyText = it; isPaused = it.isNotEmpty() },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        placeholder = { Text("Reply", color = Color.LightGray) },
                        colors = TextFieldDefaults.colors(focusedContainerColor = Color.White.copy(alpha = 0.2f), unfocusedContainerColor = Color.White.copy(alpha = 0.2f), focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                        shape = RoundedCornerShape(28.dp),
                        trailingIcon = { if (replyText.isNotEmpty()) { IconButton(onClick = { val replyChat = mapOf("senderId" to currentUid, "receiverId" to userId, "message" to "Replied to your status: $replyText", "timestamp" to System.currentTimeMillis(), "isRead" to false); FirebaseFirestore.getInstance().collection("chats").add(replyChat); replyText = ""; isPaused = false }) { Icon(Icons.Default.Send, null, tint = Color.White) } } }
                    )
                }
            }
        }
    }

    if (showSeenList) {
        AlertDialog(
            onDismissRequest = { showSeenList = false; isPaused = false },
            title = { Text("Viewed by", fontWeight = FontWeight.Bold) },
            text = {
                if (viewerList.isEmpty()) { Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) { Text("No views yet", color = Color.Gray) } }
                else {
                    val viewProfiles = remember { mutableStateListOf<UserProfile>() }
                    LaunchedEffect(viewerList) { viewProfiles.clear(); viewerList.forEach { uid -> FirebaseFirestore.getInstance().collection("users").document(uid).get().addOnSuccessListener { doc -> doc.toObject(UserProfile::class.java)?.let { viewProfiles.add(it) } } } }
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) { items(viewProfiles) { profile -> Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { AsyncImage(model = profile.imageUrl.takeIf { !it.isNullOrEmpty() } ?: "https://i.pravatar.cc/150?u=${profile.uid}", contentDescription = null, modifier = Modifier.size(40.dp).clip(CircleShape), contentScale = ContentScale.Crop); Spacer(modifier = Modifier.width(12.dp)); Text(profile.name, fontWeight = FontWeight.SemiBold) } } }
                }
            },
            confirmButton = { TextButton(onClick = { showSeenList = false; isPaused = false }) { Text("Close") } }
        )
    }
}
