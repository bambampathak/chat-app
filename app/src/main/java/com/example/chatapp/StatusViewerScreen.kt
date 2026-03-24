package com.example.chatapp

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MediaItem
import androidx.media3.ui.PlayerView
import androidx.compose.ui.viewinterop.AndroidView



@Composable
fun StatusViewerScreen(
    userId: String,
    navController: NavController
) {

    val context = LocalContext.current

    var statusList by remember { mutableStateOf<List<Status>>(emptyList()) }
    var currentIndex by remember { mutableStateOf(0) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    // 🔥 Load statuses of this user
    LaunchedEffect(Unit) {
        FirebaseFirestore.getInstance()
            .collection("status")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener {

                val list = it.documents.mapNotNull {
                    it.toObject(Status::class.java)
                }

                statusList = list.sortedBy { it.timestamp }
            }
    }

    // 🔥 Auto slide (3 sec)
    LaunchedEffect(currentIndex, statusList) {
        if (statusList.isNotEmpty()) {
            delay(3000)

            if (currentIndex < statusList.size - 1) {
                currentIndex++
            } else {
                navController.popBackStack()
            }
        }
    }

    if (statusList.isEmpty()) return

    val status = statusList[currentIndex]

    // 🔥 MUSIC PLAY
    LaunchedEffect(status.musicUrl) {
        mediaPlayer?.release()

        if (status.musicUrl.isNotEmpty()) {
            try {
                val player = MediaPlayer().apply {
                    setDataSource(status.musicUrl)
                    prepare()
                    start()
                }
                mediaPlayer = player
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            mediaPlayer?.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {

        // 🔥 STATUS CONTENT
        when (status.type) {

            "image" -> {
                AsyncImage(
                    model = status.mediaUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
            }

            "video" -> {

                val context = LocalContext.current

                val exoPlayer = remember {
                    ExoPlayer.Builder(context).build().apply {
                        val mediaItem = MediaItem.fromUri(status.mediaUrl)
                        setMediaItem(mediaItem)
                        prepare()
                        playWhenReady = true
                    }
                }

                DisposableEffect(Unit) {
                    onDispose {
                        exoPlayer.release()
                    }
                }

                AndroidView(
                    factory = {
                        PlayerView(it).apply {
                            player = exoPlayer
                            useController = false
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            "text" -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = status.text,
                        color = Color.White,
                        fontSize = 26.sp
                    )
                }
            }

            "music" -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Text("🎵 Playing Music", color = Color.White)

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = status.text.ifEmpty { "Music Status" },
                        color = Color.Gray
                    )
                }
            }
        }

        // 🔥 PROGRESS BAR (TOP)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .align(Alignment.TopCenter)
        ) {

            statusList.forEachIndexed { index, _ ->

                LinearProgressIndicator(
                    progress = if (index <= currentIndex) 1f else 0f,
                    modifier = Modifier
                        .weight(1f)
                        .padding(2.dp),
                    color = Color.White
                )
            }
        }

        // 🔥 TAP LEFT / RIGHT
        Row(modifier = Modifier.fillMaxSize()) {

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable {
                        if (currentIndex > 0) currentIndex--
                    }
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable {
                        if (currentIndex < statusList.size - 1) {
                            currentIndex++
                        } else {
                            navController.popBackStack()
                        }
                    }
            )
        }
    }
}