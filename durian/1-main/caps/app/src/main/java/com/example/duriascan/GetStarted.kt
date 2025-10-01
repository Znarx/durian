package com.example.duriascan

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

@Composable
fun GetStartedScreen(navController: NavController, sharedPref: SharedPreferences) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Welcome to DuriaScan!", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = {
            // Save state para next launch ay dashboard na agad
            with(sharedPref.edit()) {
                putBoolean("isFirstLaunch", false)
                apply()
            }
            // Navigate to dashboard at alisin ang GetStarted sa back stack
            navController.navigate("dashboard") {
                popUpTo("getStarted") { inclusive = true }
            }
        }) {
            Text("Get Started")
        }
    }
}
