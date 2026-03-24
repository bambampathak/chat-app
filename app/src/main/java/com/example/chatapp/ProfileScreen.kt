package com.example.chatapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
fun ProfileScreen(onBack: () -> Unit) {

    var userProfile by remember { mutableStateOf<UserProfile?>(null) }

    // 🔥 LOAD DATA
    LaunchedEffect(Unit) {
        loadUserProfile { userProfile = it }

    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        // 👇 NAME
        Text(text = userProfile?.name ?: "Loading...")

        // 👇 IMAGE (agar URL hai to)
        userProfile?.imageUrl?.let { url ->
            if (url.isNotEmpty()) {
                AsyncImage(
                    model = url,
                    contentDescription = null
                )
            }
        }

        Button(onClick = {
            onBack()
        }) {
            Text("Back")
        }
    }
}