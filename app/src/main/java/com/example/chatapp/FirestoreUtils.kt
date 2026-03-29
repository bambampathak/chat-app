package com.example.chatapp

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.android.gms.tasks.Task

fun updateUserStatus(uid: String, status: String): Task<Void> {
    val updates = mapOf(
        "status" to status,
        "isOnline" to (status == "online"),
        "lastSeen" to System.currentTimeMillis()
    )
    // Use .update() instead of .set() to avoid creating a new document if it doesn't exist
    return FirebaseFirestore.getInstance().collection("users").document(uid)
        .update(updates)
}

fun saveUserToFirestore(name: String, imageUrl: String, about: String = "Hey there! I am using ChatApp.") {
    val user = FirebaseAuth.getInstance().currentUser ?: return
    val data = mutableMapOf<String, Any>(
        "uid" to user.uid,
        "email" to user.email.toString(),
        "name" to name,
        "imageUrl" to imageUrl,
        "about" to about
    )

    FirebaseFirestore.getInstance()
        .collection("users")
        .document(user.uid)
        .set(data, SetOptions.merge())
}

fun loadUserProfile(onResult: (UserProfile) -> Unit) {
    val user = FirebaseAuth.getInstance().currentUser ?: return
    FirebaseFirestore.getInstance()
        .collection("users")
        .document(user.uid)
        .get()
        .addOnSuccessListener { doc ->
            val name = doc.getString("name") ?: ""
            val imageUrl = doc.getString("imageUrl") ?: ""
            val status = doc.getString("status") ?: "offline"
            val lastSeen = doc.getLong("lastSeen") ?: 0L
            val isOnline = doc.getBoolean("isOnline") ?: false
            val isTyping = doc.getBoolean("isTyping") ?: false
            val about = doc.getString("about") ?: "Hey there! I am using ChatApp."

            onResult(
                UserProfile(
                    uid = user.uid,
                    name = name,
                    imageUrl = imageUrl,
                    status = status,
                    lastSeen = lastSeen,
                    isOnline = isOnline,
                    isTyping = isTyping,
                    about = about
                )
            )
        }
}