package com.example.chatapp

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSetupScreen(
    onProfileCreated: (UserProfile) -> Unit,
    onBack: () -> Unit,
    onLogout: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var about by remember { mutableStateOf("") }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var loading by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        loadUserProfile { profile ->
            name = profile.name
            about = profile.about
            if (profile.imageUrl.isNotEmpty()) {
                imageUri = Uri.parse(profile.imageUrl)
            }
        }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            imageUri = uri
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFFF0F2F5)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Custom Top Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.White,
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, null, tint = Color.Black)
                    }
                    Text(
                        "Profile",
                        modifier = Modifier.padding(start = 8.dp),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Black
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        val uid = FirebaseAuth.getInstance().currentUser?.uid
                        if (uid != null) {
                            updateUserStatus(uid, "offline").addOnCompleteListener {
                                FirebaseAuth.getInstance().signOut()
                                onLogout()
                            }
                        }
                    }) {
                        Icon(Icons.Default.Logout, null, tint = Color(0xFFE53935))
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Profile Picture
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .clickable {
                        launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                contentAlignment = Alignment.BottomEnd
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 4.dp
                ) {
                    if (imageUri != null) {
                        AsyncImage(
                            model = imageUri,
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(80.dp),
                                tint = Color(0xFFBDBDBD)
                            )
                        }
                    }
                }
                
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    color = Color(0xFF25D366),
                    border = BorderStroke(3.dp, Color.White),
                    shadowElevation = 4.dp
                ) {
                    Icon(
                        Icons.Default.CameraAlt,
                        null,
                        tint = Color.White,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(40.dp))

            // Profile Fields
            ProfileInfoItem(
                icon = Icons.Default.Person,
                label = "Name",
                value = name,
                onValueChange = { name = it },
                helperText = "This is not a username or PIN. This name will be visible to your ChatApp contacts."
            )

            Spacer(modifier = Modifier.height(1.dp))

            ProfileInfoItem(
                icon = Icons.Default.Info,
                label = "About",
                value = about,
                onValueChange = { about = it }
            )

            Spacer(modifier = Modifier.height(40.dp))

            // Save Button
            Button(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .height(50.dp),
                onClick = {
                    if (name.isEmpty() || loading) return@Button
                    val user = FirebaseAuth.getInstance().currentUser ?: return@Button
                    loading = true

                    if (imageUri != null && imageUri.toString().startsWith("content")) {
                        uploadImageInSetup(
                            context = context,
                            uri = imageUri!!,
                            onSuccess = { imageUrl ->
                                saveUserToFirestore(name, imageUrl, about)
                                loading = false
                                onProfileCreated(UserProfile(uid = user.uid, name = name, imageUrl = imageUrl, about = about))
                            },
                            onError = {
                                saveUserToFirestore(name, "", about)
                                loading = false
                                onProfileCreated(UserProfile(uid = user.uid, name = name, imageUrl = "", about = about))
                            }
                        )
                    } else {
                        val currentImageUrl = imageUri?.toString() ?: ""
                        saveUserToFirestore(name, currentImageUrl, about)
                        loading = false
                        onProfileCreated(UserProfile(uid = user.uid, name = name, imageUrl = currentImageUrl, about = about))
                    }
                },
                shape = RoundedCornerShape(25.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
            ) {
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text("Save Changes", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileInfoItem(
    icon: ImageVector,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    helperText: String? = null,
    isEditable: Boolean = true
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                icon, 
                null, 
                tint = Color(0xFF667781),
                modifier = Modifier.size(24.dp).padding(top = 4.dp)
            )
            
            Spacer(modifier = Modifier.width(20.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 14.sp,
                    color = Color(0xFF667781)
                )
                
                if (isEditable) {
                    TextField(
                        value = value,
                        onValueChange = onValueChange,
                        modifier = Modifier.fillMaxWidth(),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color(0xFF25D366),
                            unfocusedIndicatorColor = Color(0xFFE9EDEF),
                            focusedTextColor = Color.Black,
                            unfocusedTextColor = Color.Black
                        ),
                        singleLine = label == "Name",
                        trailingIcon = {
                            Icon(Icons.Default.Edit, null, tint = Color(0xFF25D366), modifier = Modifier.size(20.dp))
                        }
                    )
                } else {
                    Text(
                        text = value,
                        fontSize = 16.sp,
                        color = Color.Black,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    Divider(color = Color(0xFFE9EDEF), thickness = 1.dp)
                }
                
                if (helperText != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = helperText,
                        fontSize = 12.sp,
                        color = Color(0xFF667781),
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

fun uploadImageInSetup(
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
