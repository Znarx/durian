package com.example.duriascan

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage

@Composable
fun ProfileScreen(navController: NavController) {
    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser
    val db = FirebaseFirestore.getInstance()

    val storage = FirebaseStorage.getInstance("gs://duriascan-caps-92ebf.firebasestorage.app")

    var fullName by remember { mutableStateOf<String?>(null) }
    var profilePicUrl by remember { mutableStateOf<String?>(null) }
    var isUploading by remember { mutableStateOf(false) }

    // 🔥 Image Picker
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val userId = currentUser?.uid ?: return@let
            val storageRef = storage.reference.child("profile_pics/$userId.jpg")

            isUploading = true

            storageRef.putFile(it)
                .addOnSuccessListener {
                    storageRef.downloadUrl.addOnSuccessListener { downloadUrl ->
                        db.collection("users").document(userId)
                            .set(
                                mapOf("profilePic" to downloadUrl.toString()),
                                SetOptions.merge()
                            )
                            .addOnSuccessListener {
                                profilePicUrl = downloadUrl.toString()
                                Log.d("UploadSuccess", "✅ Profile pic uploaded: $downloadUrl")
                                isUploading = false
                            }
                            .addOnFailureListener { e ->
                                Log.e("FirestoreError", "❌ Failed to save URL", e)
                                isUploading = false
                            }
                    }
                }
                .addOnFailureListener { e ->
                    Log.e("UploadError", "❌ Failed to upload file", e)
                    isUploading = false
                }
        }
    }

    // 🔥 Load User Info
    LaunchedEffect(currentUser) {
        currentUser?.uid?.let { uid ->
            db.collection("users").document(uid).get()
                .addOnSuccessListener { document ->
                    if (document != null && document.exists()) {
                        fullName = document.getString("fullName")
                        profilePicUrl = document.getString("profilePic")
                    }
                }
                .addOnFailureListener { e ->
                    Log.e("FirestoreError", "❌ Failed to load user info", e)
                }
        }
    }

    Scaffold { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(60.dp))

            // ✅ Profile Picture
            if (profilePicUrl != null) {
                AsyncImage(
                    model = profilePicUrl,
                    contentDescription = "Profile Picture",
                    modifier = Modifier.size(120.dp).clip(CircleShape)
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.user),
                    contentDescription = "Default Icon",
                    modifier = Modifier.size(120.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // ✅ Upload Button (only if logged in)
            if (currentUser != null) {
                Button(onClick = { launcher.launch("image/*") }) {
                    if (isUploading) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Uploading...")
                    } else {
                        Text("Upload Profile Picture")
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ✅ Show Name if logged in
            if (currentUser != null) {
                Text(
                    text = "Welcome, ${fullName ?: currentUser.email}",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black
                )
            }

            Spacer(modifier = Modifier.height(40.dp))

            // ✅ Logout / Signin Button
            if (currentUser != null) {
                Button(
                    onClick = {
                        auth.signOut()
                        navController.navigate("signin") {
                            popUpTo("profile") { inclusive = true }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier.fillMaxWidth(0.7f).height(50.dp)
                ) {
                    Text(
                        text = "LOGOUT",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            } else {
                Button(
                    onClick = { navController.navigate("signin") },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50)),
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier.fillMaxWidth(0.7f).height(50.dp)
                ) {
                    Text(
                        text = "SIGN IN & SIGN UP",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }
            }
        }
    }
}
