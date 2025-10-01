package com.example.duriascan

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.IntentSender
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun SignUpScreen(navController: NavController) {
    val context = LocalContext.current
    val activity = context.findActivity()

    var fullName by remember { mutableStateOf("") }
    var contactNumber by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    val auth = FirebaseAuth.getInstance()
    val db = FirebaseFirestore.getInstance()
    val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (!granted) {
                Toast.makeText(context, "⚠️ Location permission is required", Toast.LENGTH_LONG).show()
            }
        }
    )

    val resolutionForResult = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            Toast.makeText(context, "⚠️ GPS must be enabled", Toast.LENGTH_LONG).show()
        }
    }

    fun checkGPS() {
        val locationRequest = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY, 1000
        ).build()

        val builder = LocationSettingsRequest.Builder()
            .addLocationRequest(locationRequest)
            .setAlwaysShow(true)

        val client = LocationServices.getSettingsClient(context)
        val task = client.checkLocationSettings(builder.build())

        task.addOnFailureListener { e ->
            if (e is ResolvableApiException && activity != null) {
                try {
                    resolutionForResult.launch(
                        IntentSenderRequest.Builder(e.resolution).build()
                    )
                } catch (_: IntentSender.SendIntentException) { }
            }
        }
    }

    LaunchedEffect(Unit) {
        locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        checkGPS()
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("Full Name") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = contactNumber,
                onValueChange = { contactNumber = it },
                label = { Text("Contact Number") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(20.dp))

            Button(
                onClick = {
                    if (email.isNotEmpty() && password.isNotEmpty()) {
                        auth.createUserWithEmailAndPassword(email, password)
                            .addOnCompleteListener { task ->
                                if (task.isSuccessful) {
                                    val uid = auth.currentUser?.uid ?: return@addOnCompleteListener

                                    if (ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.ACCESS_FINE_LOCATION
                                        ) == PackageManager.PERMISSION_GRANTED
                                    ) {
                                        val locationRequest = LocationRequest.Builder(
                                            Priority.PRIORITY_HIGH_ACCURACY, 1000
                                        ).setMaxUpdates(1).build()

                                        fusedLocationClient.requestLocationUpdates(
                                            locationRequest,
                                            object : LocationCallback() {
                                                override fun onLocationResult(result: LocationResult) {
                                                    val location = result.lastLocation
                                                    if (location != null) {
                                                        val userData = hashMapOf(
                                                            "fullName" to fullName,
                                                            "contactNumber" to contactNumber,
                                                            "email" to email,
                                                            "latitude" to location.latitude,
                                                            "longitude" to location.longitude
                                                        )

                                                        // 👉 Inserted logic for admin vs user
                                                        if (email.endsWith("@admin.com")) {
                                                            db.collection("admin").document(uid)
                                                                .set(userData)
                                                                .addOnSuccessListener {
                                                                    Toast.makeText(context, "🎉 Admin Account Created!", Toast.LENGTH_SHORT).show()
                                                                    navController.navigate("admin") {
                                                                        popUpTo("signup") { inclusive = true }
                                                                    }
                                                                }
                                                                .addOnFailureListener { ex ->
                                                                    Toast.makeText(context, "⚠️ Firestore Error: ${ex.message}", Toast.LENGTH_LONG).show()
                                                                }
                                                        } else {
                                                            db.collection("users").document(uid)
                                                                .set(userData)
                                                                .addOnSuccessListener {
                                                                    Toast.makeText(context, "🎉 User Account Created!", Toast.LENGTH_SHORT).show()
                                                                    navController.navigate("dashboard") {
                                                                        popUpTo("signup") { inclusive = true }
                                                                    }
                                                                }
                                                                .addOnFailureListener { ex ->
                                                                    Toast.makeText(context, "⚠️ Firestore Error: ${ex.message}", Toast.LENGTH_LONG).show()
                                                                }
                                                        }
                                                        // 👆 hanggang dito lang dagdag

                                                        fusedLocationClient.removeLocationUpdates(this)
                                                    }
                                                }
                                            },
                                            context.mainLooper
                                        )

                                    } else {
                                        Toast.makeText(context, "⚠️ Location permission not granted", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    Toast.makeText(context, "❌ ${task.exception?.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                    } else {
                        Toast.makeText(context, "Please fill all fields", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Create Account")
            }

            Spacer(Modifier.height(10.dp))

            TextButton(onClick = { navController.popBackStack() }) {
                Text("Already have an account? Sign In")
            }
        }
    }
}
