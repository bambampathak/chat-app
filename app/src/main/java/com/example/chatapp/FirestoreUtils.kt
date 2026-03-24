package com.example.chatapp

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

fun saveUserToFirestore(name: String, imageUrl: String) {

    val user = FirebaseAuth.getInstance().currentUser ?: return

    val data = hashMapOf(
        "uid" to user.uid,
        "email" to user.email,
        "name" to name,
        "imageUrl" to imageUrl   // ✅ already correct
    )

    FirebaseFirestore.getInstance()
        .collection("users")
        .document(user.uid)
        .set(data)
        .addOnSuccessListener {
            println("✅ USER SAVED: $imageUrl")
        }
        .addOnFailureListener {
            println("❌ SAVE FAILED: ${it.message}")
        }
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

            println("🔥 LOADED: $name | $imageUrl")

            onResult(
                UserProfile(
                    uid = user.uid,
                    name = name,
                    imageUrl = imageUrl
                )
            )
        }
        .addOnFailureListener {
            println("❌ LOAD ERROR: ${it.message}")
        }
}