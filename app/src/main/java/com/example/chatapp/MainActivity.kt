package com.example.chatapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.compose.LocalImageLoader
import coil.decode.VideoFrameDecoder
import com.example.chatapp.ui.theme.BlueAccent
import com.example.chatapp.ui.theme.ChatAppTheme
import com.example.chatapp.ui.theme.LocalCustomColors
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*

// Global variables for notification control
var activeChatUserId: String? = null
var isAppInForeground: Boolean = false

data class ChatMessage(
    val id: String = "",
    val sender: String,
    val text: String,
    val isMine: Boolean,
    val deletedForEveryone: Boolean = false,
    val deletedBy: List<String> = emptyList(),
    val timestamp: Long = 0L,
    val isRead: Boolean = false,
    val isDelivered: Boolean = false
)

data class UserProfile(
    val uid: String = "",
    val name: String = "",
    val imageUrl: String = "",
    val status: String = "offline",
    val lastSeen: Long = 0L,
    val typingTo: String? = null,
    val isOnline: Boolean = false,
    val isTyping: Boolean = false,
    val about: String = "Hey there! I am using ChatApp.",
    val fcmToken: String = ""
)

class MainActivity : ComponentActivity() {

    lateinit var webSocket: WebSocket
    val messages = mutableStateListOf<ChatMessage>()
    val auth = FirebaseAuth.getInstance()
    
    private val notificationUserId = mutableStateOf<String?>(null)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            Log.d("FCM", "Notification permission granted")
        } else {
            Log.w("FCM", "Notification permission denied")
        }
    }

    private val lifecycleObserver = LifecycleEventObserver { _, event ->
        val uid = auth.currentUser?.uid
        if (uid != null) {
            when (event) {
                Lifecycle.Event.ON_START -> {
                    updateUserStatus(uid, "online")
                    isAppInForeground = true
                }
                Lifecycle.Event.ON_STOP -> {
                    updateUserStatus(uid, "offline")
                    isAppInForeground = false
                }
                else -> {}
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        askNotificationPermission()
        
        notificationUserId.value = intent.getStringExtra("userId")

        // Add Lifecycle Observer
        ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleObserver)

        // Configure Coil to support video thumbnails
        val imageLoader = ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .build()

        val client = OkHttpClient()
        val request = Request.Builder()
            .url("ws://10.0.2.2:8080/chat")
            .build()

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d("Chat", "Connected to Server")
                // Send identification message if logged in
                auth.currentUser?.uid?.let { uid ->
                    val json = JSONObject()
                    json.put("type", "login")
                    json.put("uid", uid)
                    webSocket.send(json.toString())
                }
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                Log.d("Chat", "Server: $text")
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e("Chat", "WebSocket Error: ${t.message}")
            }
        }

        webSocket = client.newWebSocket(request, listener)
        enableEdgeToEdge()

        setContent {
            var accentColor by remember { mutableStateOf(BlueAccent) }
            
            ChatAppTheme(accentColor = accentColor) {
                CompositionLocalProvider(LocalImageLoader provides imageLoader) {
                    val context = this
                    val prefs = context.getSharedPreferences("chat_prefs", MODE_PRIVATE)
                    val isLoggedInStored = prefs.getBoolean("isLoggedIn", false)
                    val navController = rememberNavController()

                    val currentUserId = remember { mutableStateOf(auth.currentUser?.uid) }

                    DisposableEffect(auth) {
                        val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                            val uid = firebaseAuth.currentUser?.uid
                            currentUserId.value = uid
                            if (uid != null) {
                                updateFcmToken(uid)
                                updateUserStatus(uid, "online")
                                
                                // Also send login to server if WebSocket is already open
                                try {
                                    val json = JSONObject()
                                    json.put("type", "login")
                                    json.put("uid", uid)
                                    webSocket.send(json.toString())
                                } catch(e: Exception) {}
                            }
                        }
                        auth.addAuthStateListener(authListener)
                        onDispose {
                            auth.removeAuthStateListener(authListener)
                        }
                    }

                    // Global Delivery Listener - Handles foreground/minimized notifications
                    val listenerStartedAt = remember { System.currentTimeMillis() }
                    DisposableEffect(currentUserId.value) {
                        val uid = currentUserId.value
                        if (uid == null) return@DisposableEffect onDispose {}

                        val listener = FirebaseFirestore.getInstance().collection("chats")
                            .whereEqualTo("receiverId", uid)
                            .whereEqualTo("isDelivered", false)
                            .addSnapshotListener { value, _ ->
                                value?.documents?.forEach { doc ->
                                    val senderId = doc.getString("senderId") ?: ""
                                    val message = doc.getString("message") ?: ""
                                    val timestamp = doc.getLong("timestamp") ?: 0L
                                    
                                    // Mark as delivered in Firestore
                                    doc.reference.update("isDelivered", true)
                                    
                                    // Show local notification only if:
                                    // 1. Not currently in this specific chat
                                    // 2. Message is NEW (sent after app was opened) to avoid the "burst"
                                    if (activeChatUserId != senderId && timestamp > listenerStartedAt) {
                                        FirebaseFirestore.getInstance().collection("users").document(senderId).get()
                                            .addOnSuccessListener { userDoc ->
                                                val senderName = userDoc.getString("name") ?: "New Message"
                                                NotificationUtils.showNotification(context, senderName, message, senderId)
                                            }
                                    }
                                }
                            }
                        onDispose { listener.remove() }
                    }

                    // Handle Notification Navigation
                    LaunchedEffect(notificationUserId.value) {
                        val targetUid = notificationUserId.value
                        if (targetUid != null && auth.currentUser != null) {
                            FirebaseFirestore.getInstance().collection("users").document(targetUid).get()
                                .addOnSuccessListener { doc ->
                                    val name = doc.getString("name") ?: "User"
                                    navController.navigate("chat/$targetUid/$name")
                                    notificationUserId.value = null // Reset after navigation
                                }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = if (isLoggedInStored && auth.currentUser != null) "main" else "auth"
                    ) {
                        composable("auth") {
                            EmailAuthScreen {
                                prefs.edit().putBoolean("isLoggedIn", true).apply()
                                navController.navigate("main") {
                                    popUpTo("auth") { inclusive = true }
                                }
                            }
                        }

                        composable("main") {
                            MainScreen(navController, onThemeChange = { accentColor = it })
                        }

                        composable("chat/{userId}/{userName}") { backStackEntry ->
                            val userId = backStackEntry.arguments?.getString("userId") ?: ""
                            ChatScreen(
                                navController = navController,
                                webSocket = webSocket,
                                messages = messages,
                                selectedUserUid = userId,
                                onLogout = {
                                    prefs.edit().putBoolean("isLoggedIn", false).apply()
                                    navController.navigate("auth") {
                                        popUpTo(0)
                                    }
                                }
                            )
                        }

                        composable("statusViewer/{userId}") { backStackEntry ->
                            val userId = backStackEntry.arguments?.getString("userId") ?: ""
                            StatusViewerScreen(userId = userId, navController = navController)
                        }

                        composable("myStatusDetail") {
                            MyStatusDetailScreen(navController = navController)
                        }
                        
                        composable("userProfile/{userId}") { backStackEntry ->
                            val userId = backStackEntry.arguments?.getString("userId") ?: ""
                            UserProfileDetailScreen(userId = userId, navController = navController)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        notificationUserId.value = intent.getStringExtra("userId")
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                // Already granted
            } else {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun updateFcmToken(uid: String) {
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (!task.isSuccessful) {
                Log.w("FCM", "Fetching FCM registration token failed", task.exception)
                return@addOnCompleteListener
            }
            val token = task.result
            FirebaseFirestore.getInstance().collection("users").document(uid)
                .update("fcmToken", token)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ProcessLifecycleOwner.get().lifecycle.removeObserver(lifecycleObserver)
        auth.currentUser?.uid?.let { updateUserStatus(it, "offline") }
        if (::webSocket.isInitialized) {
            webSocket.close(1000, "Activity destroyed")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileDetailScreen(userId: String, navController: NavController) {
    var userProfile by remember { mutableStateOf<UserProfile?>(null) }

    LaunchedEffect(userId) {
        FirebaseFirestore.getInstance().collection("users").document(userId).get()
            .addOnSuccessListener { doc ->
                userProfile = doc.toObject(UserProfile::class.java)
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("User Info") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, null)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.White)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = userProfile?.imageUrl.takeIf { !it.isNullOrEmpty() } ?: "https://i.pravatar.cc/150?u=$userId",
                contentDescription = null,
                modifier = Modifier
                    .size(150.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Text(userProfile?.name ?: "Loading...", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = userProfile?.about ?: "Hey there! I am using ChatApp.",
                fontSize = 16.sp,
                color = Color.Gray,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyStatusDetailScreen(navController: NavController) {
    val currentUid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
    var myStatuses by remember { mutableStateOf<List<Status>>(emptyList()) }

    DisposableEffect(Unit) {
        val listener = FirebaseFirestore.getInstance()
            .collection("status")
            .whereEqualTo("userId", currentUid)
            .addSnapshotListener { value, _ ->
                val now = System.currentTimeMillis()
                myStatuses = value?.documents?.mapNotNull { it.toObject(Status::class.java)?.copy(id = it.id) }
                    ?.filter { now - it.timestamp <= 24 * 60 * 60 * 1000 }
                    ?.sortedByDescending { it.timestamp } ?: emptyList()
            }
        onDispose { listener.remove() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My status") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = null)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White,
                    titleContentColor = Color.Black,
                    navigationIconContentColor = Color.Black
                )
            )
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize().background(Color.White)) {
            items(myStatuses) { status ->
                var showMenu by remember { mutableStateOf(false) }
                
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(55.dp)
                            .clip(CircleShape)
                            .background(Color.LightGray)
                    ) {
                        AsyncImage(
                            model = status.mediaUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val views = status.seenBy.filter { it != currentUid }.size
                        Text("$views views", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(formatTimeDetail(status.timestamp), color = Color.Gray, fontSize = 14.sp)
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = null, tint = Color.Gray)
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Delete") },
                                onClick = {
                                    FirebaseFirestore.getInstance().collection("status").document(status.id).delete()
                                    showMenu = false
                                },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color.Red) }
                            )
                        }
                    }
                }
                Divider(modifier = Modifier.padding(horizontal = 16.dp), color = Color.LightGray, thickness = 0.5.dp)
            }
            
            item {
                Text(
                    text = "Your status updates are end-to-end encrypted. They will disappear after 24 hours.",
                    modifier = Modifier.padding(24.dp).fillMaxWidth(),
                    fontSize = 12.sp,
                    color = Color.Gray,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

fun formatTimeDetail(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp
    if (diff < 60000) return "Just now"
    val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    navController: NavController,
    webSocket: WebSocket,
    messages: MutableList<ChatMessage>,
    selectedUserUid: String,
    onLogout: () -> Unit
) {
    val listState = rememberLazyListState()
    var messageText by remember { mutableStateOf("") }
    val currentUid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
    var selectedUser by remember { mutableStateOf<UserProfile?>(null) }
    var currentUserName by remember { mutableStateOf("User") }
    
    var showMessageOptions by remember { mutableStateOf<ChatMessage?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var isFriend by remember { mutableStateOf(false) }

    // Update active chat global state
    DisposableEffect(selectedUserUid) {
        activeChatUserId = selectedUserUid
        onDispose {
            activeChatUserId = null
        }
    }

    // Get my own name for notification title
    LaunchedEffect(currentUid) {
        FirebaseFirestore.getInstance().collection("users").document(currentUid).get()
            .addOnSuccessListener { doc ->
                currentUserName = doc.getString("name") ?: "User"
            }
    }

    // Check Friendship
    DisposableEffect(selectedUserUid) {
        val listener = FirebaseFirestore.getInstance().collection("friendRequests")
            .whereArrayContains("participants", currentUid)
            .whereEqualTo("status", "accepted")
            .addSnapshotListener { value, _ ->
                isFriend = value?.documents?.any { 
                    val from = it.getString("from") ?: ""
                    val to = it.getString("to") ?: ""
                    (from == selectedUserUid || to == selectedUserUid)
                } ?: false
            }
        onDispose { listener.remove() }
    }

    LaunchedEffect(selectedUserUid) {
        FirebaseFirestore.getInstance().collection("users").document(selectedUserUid)
            .addSnapshotListener { value, _ ->
                selectedUser = value?.toObject(UserProfile::class.java)
            }
    }

    LaunchedEffect(messageText) {
        if (!isFriend) return@LaunchedEffect
        val typingStatus = messageText.isNotEmpty()
        FirebaseFirestore.getInstance().collection("users").document(currentUid)
            .update(mapOf(
                "typingTo" to (if (typingStatus) selectedUserUid else null),
                "isTyping" to typingStatus
            ))
    }

    // Mark all existing unread messages from this user as read when entering the chat
    LaunchedEffect(selectedUserUid) {
        FirebaseFirestore.getInstance().collection("chats")
            .whereEqualTo("senderId", selectedUserUid)
            .whereEqualTo("receiverId", currentUid)
            .whereEqualTo("isRead", false)
            .get()
            .addOnSuccessListener { query ->
                val batch = FirebaseFirestore.getInstance().batch()
                query.documents.forEach { doc ->
                    batch.update(doc.reference, "isRead", true)
                    batch.update(doc.reference, "isDelivered", true)
                }
                batch.commit()
            }
    }

    DisposableEffect(selectedUserUid) {
        val listener = FirebaseFirestore.getInstance()
            .collection("chats")
            .orderBy("timestamp")
            .addSnapshotListener { value, _ ->
                val list = value?.documents?.mapNotNull { doc ->
                    val sender = doc.getString("senderId") ?: ""
                    val receiver = doc.getString("receiverId") ?: ""
                    val text = doc.getString("message") ?: ""
                    val deletedForEveryone = doc.getBoolean("deletedForEveryone") ?: false
                    val deletedBy = doc.get("deletedBy") as? List<String> ?: emptyList()
                    val timestamp = doc.getLong("timestamp") ?: 0L
                    val isRead = doc.getBoolean("isRead") ?: false
                    val isDelivered = doc.getBoolean("isDelivered") ?: false

                    if ((sender == currentUid && receiver == selectedUserUid) ||
                        (sender == selectedUserUid && receiver == currentUid)
                    ) {
                        // Mark as read/delivered if receiving a message while in chat
                        if (receiver == currentUid && (!isRead || !isDelivered)) {
                            FirebaseFirestore.getInstance().collection("chats").document(doc.id)
                                .update(mapOf("isRead" to true, "isDelivered" to true))
                        }

                        if (!deletedBy.contains(currentUid)) {
                            ChatMessage(
                                id = doc.id,
                                sender = sender,
                                text = text,
                                isMine = sender == currentUid,
                                deletedForEveryone = deletedForEveryone,
                                deletedBy = deletedBy,
                                timestamp = timestamp,
                                isRead = isRead,
                                isDelivered = isDelivered
                            )
                        } else null
                    } else null
                }
                messages.clear()
                messages.addAll(list ?: emptyList())
            }
        onDispose {
            listener.remove()
            FirebaseFirestore.getInstance().collection("users").document(currentUid)
                .update(mapOf("typingTo" to null, "isTyping" to false))
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { 
                            navController.navigate("userProfile/$selectedUserUid")
                        }
                    ) {
                        AsyncImage(
                            model = selectedUser?.imageUrl.takeIf { !it.isNullOrEmpty() } ?: "https://i.pravatar.cc/150?u=$selectedUserUid",
                            contentDescription = null,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(selectedUser?.name ?: "User", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            if (isFriend) {
                                val statusText = when {
                                    selectedUser?.typingTo == currentUid || selectedUser?.isTyping == true -> "typing..."
                                    selectedUser?.status == "online" || selectedUser?.isOnline == true -> "online"
                                    else -> "last seen ${formatTimestamp(selectedUser?.lastSeen ?: 0L)}"
                                }
                                Text(statusText, fontSize = 12.sp, color = Color.Gray)
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = null)
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Clear Chat") },
                            onClick = {
                                clearChat(currentUserId = currentUid, otherUserId = selectedUserUid)
                                showMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Logout") },
                            onClick = {
                                val uid = FirebaseAuth.getInstance().currentUser?.uid
                                if (uid != null) {
                                    updateUserStatus(uid, "offline").addOnCompleteListener {
                                        FirebaseAuth.getInstance().signOut()
                                        onLogout()
                                    }
                                } else {
                                    FirebaseAuth.getInstance().signOut()
                                    onLogout()
                                }
                                showMenu = false
                            }
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(Color(0xFFE5DDD5)) // Classic WhatsApp chat background
        ) {
            if (!isFriend) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("You must be friends to chat", textAlign = TextAlign.Center, color = Color.Gray)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f), 
                    state = listState,
                    contentPadding = PaddingValues(8.dp)
                ) {
                    items(messages) { msg ->
                        MessageItem(msg, onLongClick = { showMessageOptions = msg })
                    }
                }

                Surface(
                    tonalElevation = 2.dp,
                    color = Color.White
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextField(
                            value = messageText,
                            onValueChange = { messageText = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Type a message") },
                            shape = RoundedCornerShape(24.dp),
                            textStyle = TextStyle(color = Color.Black, fontSize = 16.sp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color(0xFFF0F2F5),
                                unfocusedContainerColor = Color(0xFFF0F2F5),
                                disabledContainerColor = Color(0xFFF0F2F5),
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                focusedTextColor = Color.Black,
                                unfocusedTextColor = Color.Black
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (messageText.isBlank()) return@IconButton
                                val timestamp = System.currentTimeMillis()
                                val chatRef = FirebaseFirestore.getInstance().collection("chats").document()
                                val messageId = chatRef.id
                                
                                val chat = mapOf(
                                    "senderId" to currentUid,
                                    "receiverId" to selectedUserUid,
                                    "message" to messageText,
                                    "timestamp" to timestamp,
                                    "deletedForEveryone" to false,
                                    "deletedBy" to emptyList<String>(),
                                    "isRead" to false,
                                    "isDelivered" to false
                                )
                                
                                // Write to Firestore (UI keeps working via snapshot listener)
                                chatRef.set(chat)
                                
                                // Send to your custom Server via WebSocket
                                try {
                                    val wsJson = JSONObject()
                                    wsJson.put("type", "chat")
                                    wsJson.put("senderId", currentUid)
                                    wsJson.put("receiverId", selectedUserUid)
                                    wsJson.put("message", messageText)
                                    wsJson.put("timestamp", timestamp)
                                    wsJson.put("fcmToken", selectedUser?.fcmToken ?: "")
                                    webSocket.send(wsJson.toString())
                                } catch (e: Exception) {
                                    Log.e("Chat", "WebSocket Send Failed: ${e.message}")
                                }
                                
                                messageText = ""
                            },
                            modifier = Modifier
                                .background(Color(0xFF00A884), CircleShape)
                                .size(48.dp)
                        ) {
                            Icon(Icons.Default.Send, null, tint = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showMessageOptions != null) {
        val msg = showMessageOptions!!
        AlertDialog(
            onDismissRequest = { showMessageOptions = null },
            title = { Text("Message Options") },
            text = { Text("Choose an action") },
            confirmButton = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = {
                        deleteForMe(msg.id, currentUid)
                        showMessageOptions = null
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("Delete for me")
                    }
                    if (msg.isMine && !msg.deletedForEveryone) {
                        TextButton(onClick = {
                            deleteForEveryone(msg.id)
                            showMessageOptions = null
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text("Delete for everyone")
                        }
                    }
                    TextButton(onClick = {
                        clearChat(currentUserId = currentUid, otherUserId = selectedUserUid)
                        showMessageOptions = null
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("Clear Chat")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showMessageOptions = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageItem(msg: ChatMessage, onLongClick: (ChatMessage) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = if (msg.isMine) Arrangement.End else Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .background(
                    if (msg.isMine) Color(0xFFD9FDD3) else Color.White,
                    shape = RoundedCornerShape(
                        topStart = 12.dp,
                        topEnd = 12.dp,
                        bottomStart = if (msg.isMine) 12.dp else 0.dp,
                        bottomEnd = if (msg.isMine) 0.dp else 12.dp
                    )
                )
                .combinedClickable(
                    onClick = {},
                    onLongClick = { onLongClick(msg) }
                )
                .padding(8.dp)
        ) {
            val displayText = if (msg.deletedForEveryone) {
                "🚫 This message was deleted"
            } else {
                msg.text
            }
            Column {
                Text(
                    text = displayText, 
                    color = if (msg.deletedForEveryone) Color.Gray else Color.Black,
                    fontSize = 16.sp
                )
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatTime(msg.timestamp),
                        fontSize = 10.sp,
                        color = Color.Gray
                    )
                    if (msg.isMine) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (msg.isRead) "✓✓" else if (msg.isDelivered) "✓✓" else "✓",
                            fontSize = 12.sp,
                            color = if (msg.isRead) Color(0xFF53BDEB) else Color.Gray,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

fun sendPushNotification(recipientToken: String, title: String, body: String, senderId: String, messageId: String) {
    val json = JSONObject()
    val notification = JSONObject()
    val data = JSONObject()
    
    notification.put("title", title)
    notification.put("body", body)
    notification.put("click_action", "com.example.chatapp.OPEN_CHAT") // Action matches Manifest
    notification.put("android_channel_id", "chat_notifications")
    notification.put("sound", "default")
    
    data.put("senderId", senderId)
    data.put("messageId", messageId)
    data.put("title", title)
    data.put("message", body)
    
    json.put("to", recipientToken)
    json.put("notification", notification)
    json.put("data", data)
    json.put("priority", "high")
    
    val requestBody = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
    
    val request = Request.Builder()
        .url("https://fcm.googleapis.com/fcm/send")
        .post(requestBody)
        // ⚠️ IMPORTANT: Replace 'YOUR_SERVER_KEY' with your actual Firebase FCM Server Key
        .addHeader("Authorization", "key=YOUR_SERVER_KEY") 
        .build()
        
    val client = OkHttpClient()
    client.newCall(request).enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            Log.e("FCM", "Failed to send notification", e)
        }
        override fun onResponse(call: Call, response: Response) {
            Log.d("FCM", "Notification result: ${response.body?.string()}")
        }
    })
}

fun deleteForMe(messageId: String, userId: String) {
    FirebaseFirestore.getInstance().collection("chats").document(messageId)
        .update("deletedBy", FieldValue.arrayUnion(userId))
}

fun deleteForEveryone(messageId: String) {
    FirebaseFirestore.getInstance().collection("chats").document(messageId)
        .update("deletedForEveryone", true)
}

fun clearChat(currentUserId: String, otherUserId: String) {
    FirebaseFirestore.getInstance().collection("chats")
        .whereIn("senderId", listOf(currentUserId, otherUserId))
        .get()
        .addOnSuccessListener { querySnapshot ->
            val batch = FirebaseFirestore.getInstance().batch()
            querySnapshot.documents.forEach { doc ->
                val senderId = doc.getString("senderId")
                val receiverId = doc.getString("receiverId")
                if ((senderId == currentUserId && receiverId == otherUserId) ||
                    (senderId == otherUserId && receiverId == currentUserId)
                ) {
                    batch.update(doc.reference, "deletedBy", FieldValue.arrayUnion(currentUserId))
                }
            }
            batch.commit()
        }
}

fun formatTime(timestamp: Long): String {
    if (timestamp == 0L) return ""
    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

fun formatTimestamp(timestamp: Long): String {
    if (timestamp == 0L) return "never"
    val now = System.currentTimeMillis()
    val diff = now - timestamp
    return when {
        diff < 60000 -> "just now"
        diff < 3600000 -> "${diff / 60000}m ago"
        diff < 86400000 -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
        else -> SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(Date(timestamp))
    }
}
