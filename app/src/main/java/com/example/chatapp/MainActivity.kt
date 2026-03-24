package com.example.chatapp

import android.R.attr.password
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chatapp.ui.theme.ChatAppTheme
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable


data class ChatMessage(
    val sender:String,
    val text: String,
    val isMine: Boolean
)
data class UserProfile(
    val uid: String,
    val name: String,
    val imageUrl: String = ""
)
class MainActivity : ComponentActivity() {

    lateinit var webSocket: WebSocket
    val messages = mutableStateListOf<ChatMessage>()


    var profile by mutableStateOf<UserProfile?>(null)

    var username: String = ""

    val auth = FirebaseAuth.getInstance()

    var isLoggedIn by mutableStateOf(false)
    var selectedUser by  mutableStateOf<UserProfile?>(null)
    var showProfile by  mutableStateOf(false)



    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("chat_prefs", MODE_PRIVATE)
        val savedName = prefs.getString("username", null)
        val savedImage = prefs.getString("imageUrl", null)

        isLoggedIn = auth.currentUser != null

        if (isLoggedIn) {

            loadUserProfile { userProfile ->
                profile = userProfile
                username = userProfile.name
            }
        }
        val client = OkHttpClient()

        val request = Request.Builder()
            .url("ws://10.0.2.2:8080/chat")
            .build()

        val listener = object : WebSocketListener() {

            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d("Chat" , "Connected")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runOnUiThread {

                    val parts = text.split("|")

                    if(parts.size < 3) return@runOnUiThread

                    val sender = parts[0]
                    val receiver = parts[1]
                    val msg = parts[2]

                    val currentUid = FirebaseAuth.getInstance().currentUser?.uid

                    if(
                        receiver == currentUid || sender == username
                    ){
                    messages.add(ChatMessage(
                        sender = sender,
                        text = msg,
                        isMine = sender == username
                    )
                    )
                }}
            }
        }

        webSocket = client.newWebSocket(request, listener)
        enableEdgeToEdge()
        setContent {
            ChatAppTheme {

                val context = this

                // 🔥 SharedPreferences se login check
                val prefs = context.getSharedPreferences("chat_prefs", MODE_PRIVATE)
                val isLoggedIn = prefs.getBoolean("isLoggedIn", false)

                val navController = rememberNavController()

                NavHost(
                    navController = navController,
                    startDestination = if (isLoggedIn) "main" else "auth"   // 🔥 yahi magic hai
                ) {

                    // 🔹 Auth Screen
                    composable("auth") {
                        EmailAuthScreen {

                            // ✅ login save kar
                            prefs.edit()
                                .putBoolean("isLoggedIn", true)
                                .apply()

                            navController.navigate("main") {
                                popUpTo("auth") { inclusive = true }
                            }
                        }
                    }

                    // 🔹 Main Screen (Bottom Navigation)
                    composable("main") {
                        MainScreen(navController)
                    }

                    // 🔹 Chat Screen
                    composable("chat/{userId}/{userName}") { backStackEntry ->

                        val userId = backStackEntry.arguments?.getString("userId") ?: ""
                        val userName = backStackEntry.arguments?.getString("userName") ?: ""

                        ChatScreen(
                            webSocket = webSocket,
                            messages = messages,
                            username = userName,
                            selectedUser = UserProfile(userId, userName, ""),
                            onLogout = {

                                // ❌ login remove kar
                                prefs.edit()
                                    .putBoolean("isLoggedIn", false)
                                    .apply()

                                navController.navigate("auth") {
                                    popUpTo(0)
                                }
                            }
                        )
                    }

                    composable(
                        "statusViewer/{userId}"
                    ) { backStackEntry ->

                        val userId = backStackEntry.arguments?.getString("userId") ?: ""


                        StatusViewerScreen(
                          userId = userId,
                            navController = navController
                        )
                    }
                }
            }
        }
        }

    fun getUsers(onResult: (List<UserProfile>) -> Unit) {

        FirebaseFirestore.getInstance()
            .collection("users")
            .get()
            .addOnSuccessListener { result ->

                val list = result.map {
                    UserProfile(
                        uid = it.getString("uid") ?: "",
                           name = it.getString ("name") ?: "")
                }

                onResult(list)
            }
    }

@Composable
fun ChatScreen(
    webSocket: WebSocket,
    messages: MutableList<ChatMessage>,
    username: String,
    selectedUser: UserProfile,
    onLogout: () -> Unit
) {

    val listState = rememberLazyListState()
    var message by remember { mutableStateOf("") }

    val currentUid = FirebaseAuth.getInstance().currentUser?.uid
    val userMap = remember { mutableStateMapOf<String, String>() }


// User name dikhane ke liye
    LaunchedEffect(Unit) {
        FirebaseFirestore.getInstance()
            .collection("users")
            .get()
            .addOnSuccessListener { result ->

                result.forEach {
                    val uid = it.getString("uid")
                    val name = it.getString("name")

                    if (uid != null && name != null) {
                        userMap[uid] = name
                    }
                }
            }
    }

    // 🔥 FIRESTORE SE CHAT LOAD
    LaunchedEffect(selectedUser.uid) {

        FirebaseFirestore.getInstance()
            .collection("chats")
            .orderBy("timestamp")
            .addSnapshotListener { value, _ ->

                val list = value?.documents?.mapNotNull {

                    val sender = it.getString("senderId")
                    val receiver = it.getString("receiverId")
                    val msg = it.getString("message")

                    if (
                        sender != null && receiver != null && msg != null &&
                        (
                                (sender == currentUid && receiver == selectedUser.uid) ||
                                        (sender == selectedUser.uid && receiver == currentUid)
                                )
                    ) {
                        ChatMessage(
                            sender = sender,
                            text = msg,
                            isMine = sender == currentUid
                        )
                    } else null
                }

                messages.clear()
                messages.addAll(list ?: emptyList())
            }
    }

    // 🔥 AUTO SCROLL
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {

        // 🔥 LOGOUT BUTTON
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Button(onClick = {
                FirebaseAuth.getInstance().signOut()
                onLogout()
            }) {
                Text("Logout")
            }
        }

        // 🔥 CHAT LIST
        LazyColumn(
            modifier = Modifier.weight(1f),
            state = listState
        ) {
            items(messages) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isMine) Arrangement.End else Arrangement.Start
                ) {
                    Column {
                        if (!msg.isMine) {
                            Text(
                                text = userMap[msg.sender] ?: msg.sender,
                                fontSize = 12.sp,
                                color = Color.Gray
                            )
                        }
                        Box(
                            modifier = Modifier
                                .padding(8.dp)
                                .background(
                                    if (msg.isMine) Color(0xFFDCF8C6) else Color.LightGray,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(10.dp)
                        ) {
                            Text(text = msg.text)
                        }
                    }
                }
            }
        }

        // 🔥 INPUT FIELD
        TextField(
            value = message,
            onValueChange = { message = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Type message") }
        )

        // 🔥 SEND BUTTON
        Button(
            onClick = {

                if (message.isBlank()) return@Button

                val chat = ChatData(
                    senderId = currentUid!!,
                    receiverId = selectedUser.uid,
                    message = message
                )

                // 🔥 FIRESTORE SAVE
                FirebaseFirestore.getInstance()
                    .collection("chats")
                    .add(chat)

                // 🔥 WEBSOCKET SEND
                val fullMessage = "$username|${selectedUser.uid}|$message"
                webSocket.send(fullMessage)

                message = ""
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Send")
        }
    }
}}