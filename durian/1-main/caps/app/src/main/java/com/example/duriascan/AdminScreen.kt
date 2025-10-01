package com.example.duriascan

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.google.firebase.auth.FirebaseAuth

@Composable
fun AdminScreen(navController: NavController) {
    val auth = FirebaseAuth.getInstance()
    val user = auth.currentUser

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("👑 Welcome Admin", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))
            Text("Logged in as: ${user?.email ?: "Unknown"}")

            Spacer(Modifier.height(30.dp))

            Button(
                onClick = {
                    navController.navigate("manageUsers")
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("👥 Manage Users")
            }

            Spacer(Modifier.height(10.dp))

            Button(
                onClick = {
                    navController.navigate("reports")
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("📊 View Reports")
            }

            Spacer(Modifier.height(10.dp))

            Button(
                onClick = {
                    auth.signOut()
                    navController.navigate("signin") {
                        popUpTo("admin") { inclusive = true }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error)
            ) {
                Text("🚪 Logout")
            }
        }
    }
}
