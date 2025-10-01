package com.example.duriascan

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sharedPref = getSharedPreferences("DuriaScanPrefs", Context.MODE_PRIVATE)
        val isFirstLaunch = sharedPref.getBoolean("isFirstLaunch", true)

        setContent {
            val navController = rememberNavController()
            MaterialTheme {
                NavHost(
                    navController = navController,
                    startDestination = if (isFirstLaunch) "getStarted" else "dashboard"
                ) {
                    composable("getStarted") { GetStartedScreen(navController, sharedPref) }
                    composable("dashboard") { DashboardScreen(navController) }
                    composable("scanLeaf") { LeafScanScreen() }
                    composable("historyScreen") { ScanHistoryScreen(navController) }
                    composable("mapScreen") { MapScreen(navController) }
                    composable("profile") { ProfileScreen(navController) }
                    composable("signin") { SignInScreen(navController) }
                    composable("signup") { SignUpScreen(navController) }
                    composable("admin") { AdminScreen(navController) }
                    composable("admin") { AdminScreen(navController) }
                }
            }
        }
    }
}
