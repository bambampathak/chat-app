package com.example.chatapp

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import android.content.Context

@Composable
fun ProfileSetupScreen(
    onProfileCreated: (UserProfile) -> Unit,
    onBack: () -> Unit,
    onLogout: () -> Unit

) {

    var name by remember { mutableStateOf("") }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var loading by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // 🔥 LOAD OLD PROFILE DATA
    LaunchedEffect(Unit) {
        loadUserProfile { profile ->
            name = profile.name
            if (profile.imageUrl.isNotEmpty()) {
                imageUri = Uri.parse(profile.imageUrl)
            }
        }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        imageUri = uri
        println("📸 SELECTED URI: $uri")
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center
    ) {

        // 🔥 IMAGE PICKER
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (imageUri != null) {

                AsyncImage(
                    model = imageUri,
                    contentDescription = null,
                    modifier = Modifier
                        .size(100.dp)
                        .clip(CircleShape)
                        .clickable {
                            launcher.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                )

            } else {

                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .background(Color.Gray, CircleShape)
                        .clickable {
                            launcher.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", color = Color.White)
                }
            }
        }

        // 🔥 NAME INPUT
        TextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            placeholder = { Text("Enter your name") }
        )

        Button(onClick = { onBack() }) {
            Text("Back")
        }

        // 🔥 LOGOUT BUTTON
        Button(onClick = {
            FirebaseAuth.getInstance().signOut()
            onLogout()
        }) {
            Text("Logout")
        }

        // 🔥 SAVE BUTTON
        Button(
            onClick = {

                if (name.isEmpty() || loading) return@Button

                val user = FirebaseAuth.getInstance().currentUser ?: return@Button

                println("🔥 BUTTON CLICKED")
                println("🔥 CURRENT URI: $imageUri")

                loading = true

                if (imageUri != null) {

                    uploadImage(
                        context = context,
                        uri = imageUri!!,
                        onSuccess = { imageUrl ->

                            println("✅ URL MILA: $imageUrl")

                            saveUserToFirestore(name, imageUrl)

                            loading = false

                            onProfileCreated(
                                UserProfile(
                                    uid = user.uid,
                                    name = name,
                                    imageUrl = imageUrl
                                )
                            )
                        },
                        onError = { error ->

                            println("❌ ERROR: $error")

                            saveUserToFirestore(name, "")

                            loading = false

                            onProfileCreated(
                                UserProfile(
                                    uid = user.uid,
                                    name = name,
                                    imageUrl = ""
                                )
                            )
                        }
                    )

                } else {

                    println("❌ IMAGE NULL")

                    saveUserToFirestore(name, "")

                    loading = false

                    onProfileCreated(
                        UserProfile(
                            uid = user.uid,
                            name = name,
                            imageUrl = ""
                        )
                    )
                }
            }
        ) {
            Text(if (loading) "Saving..." else "Save Profile")
        }
    }
}
fun uploadImage(
    context: Context,
    uri: Uri,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit
) {

    val storageRef = FirebaseStorage.getInstance().reference
    val fileRef = storageRef.child("profile_images/${System.currentTimeMillis()}.jpg")

    try {

        val inputStream = context.contentResolver.openInputStream(uri)
        val bytes = inputStream?.readBytes()

        if (bytes == null) {
            onError("Failed to read image")
            return
        }

        fileRef.putBytes(bytes)
            .addOnSuccessListener {

                fileRef.downloadUrl.addOnSuccessListener { downloadUrl ->
                    onSuccess(downloadUrl.toString())
                }

            }
            .addOnFailureListener {
                onError(it.message ?: "Upload failed")
            }

    } catch (e: Exception) {
        onError(e.message ?: "Error")
    }
}