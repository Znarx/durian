package com.example.duriascan

import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DashboardScreen(navController: NavController) {
    val apiKey = BuildConfig.OWM_API_KEY
    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser
    val db = FirebaseFirestore.getInstance()

    var profilePicUrl by remember { mutableStateOf<String?>(null) }
    var fullName by remember { mutableStateOf<String?>(null) }

    // 🔥 Load profile from Firestore
    LaunchedEffect(currentUser) {
        currentUser?.uid?.let { uid ->
            db.collection("users").document(uid).get()
                .addOnSuccessListener { document ->
                    if (document != null && document.exists()) {
                        profilePicUrl = document.getString("profilePic")
                        fullName = document.getString("fullName")
                    }
                }
                .addOnFailureListener { e ->
                    Log.e("Dashboard", "❌ Failed to fetch profile", e)
                }
        }
    }

    var city by remember { mutableStateOf("Davao City") }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var weather by remember { mutableStateOf<WeatherUI?>(null) }
    var seasonStatus by remember { mutableStateOf<String>("") }

    // 🔥 Fetch weather on launch
    LaunchedEffect(city) {
        isLoading = true
        error = null
        weather = null
        seasonStatus = ""
        try {
            val w = fetchWeather(city, apiKey)
            weather = w
            seasonStatus = determineDurianSeason()
        } catch (e: Exception) {
            Log.e("Dashboard", "fetchWeather failed", e)
            error = e.message ?: "Failed to fetch weather"
        } finally {
            isLoading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF4CAF50)) // Green background
            .padding(16.dp),
        horizontalAlignment = Alignment.Start
    ) {
        // ✅ Profile Row: Name LEFT, Profile Pic RIGHT
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // LEFT → Name
            Text(
                text = "Welcome, ${fullName ?: currentUser?.email ?: "Farmers"}",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            // RIGHT → Profile Picture
            if (profilePicUrl != null) {
                AsyncImage(
                    model = profilePicUrl,
                    contentDescription = "Profile Picture",
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .clickable { navController.navigate("profile") }
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.user),
                    contentDescription = "Profile",
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .clickable { navController.navigate("profile") }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ✅ Search bar + Refresh button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .background(Color(0xFFE0F2F1), RoundedCornerShape(25.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextField(
                value = city,
                onValueChange = { city = it },
                placeholder = { Text("CITY") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )

            Button(
                onClick = {
                    val tmp = city
                    city = ""
                    city = tmp
                },
                shape = RoundedCornerShape(topEnd = 25.dp, bottomEnd = 25.dp),
                modifier = Modifier.height(50.dp)
            ) {
                Text("REFRESH")
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // ✅ 4 icons row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            DashboardIcon(R.drawable.camera, "Scan") {
                navController.navigate("scanLeaf")
            }
            DashboardIcon(R.drawable.history, "History") {
                navController.navigate("historyScreen")
            }
            DashboardIcon(R.drawable.map, "Map") {
                navController.navigate("mapScreen")
            }
            DashboardIcon(R.drawable.user, "Profile") {
                navController.navigate("profile")
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // ✅ Weather Card
        when {
            isLoading -> {
                CircularProgressIndicator(color = Color.White)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Fetching weather...", color = Color.White)
            }
            error != null -> {
                Text("Error: $error", color = Color.Red)
            }
            weather != null -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFA5D6A7))
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("${weather!!.city}", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Temperature: ${weather!!.temp}°C")
                        Text("Feels like: ${weather!!.feelsLike}°C")
                        Text("Condition: ${weather!!.condition}")
                        Text("Humidity: ${weather!!.humidity}%")
                        Text("Wind: ${weather!!.windSpeed} m/s")
                        if (weather!!.updatedAt.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Update: ${weather!!.updatedAt}")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ✅ Durian Season Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFA5D6A7))
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Durian Season Status", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Text(seasonStatus.ifBlank { "Loading..." })
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Note: Season ranges vary regionally.\nPhilippines peak: Jun–Sep.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
fun DashboardIcon(drawableId: Int, desc: String, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.size(70.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFE0F2F1))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = drawableId),
                contentDescription = desc,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

/** Data class for Weather */
data class WeatherUI(
    val city: String,
    val temp: Double,
    val feelsLike: Double,
    val condition: String,
    val humidity: Int,
    val windSpeed: Double,
    val updatedAt: String
)

/** Fetch weather using OpenWeather */
suspend fun fetchWeather(city: String, apiKey: String): WeatherUI = withContext(Dispatchers.IO) {
    val client = OkHttpClient.Builder().build()
    val encodedCity = URLEncoder.encode(city.ifBlank { "Davao" }, "UTF-8")
    val url = "https://api.openweathermap.org/data/2.5/weather?q=$encodedCity&appid=$apiKey&units=metric"

    val request = Request.Builder().url(url).build()
    client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
            val body = response.body?.string()
            throw Exception("HTTP ${response.code}: ${body ?: "no body"}")
        }

        val body = response.body?.string() ?: throw Exception("Empty response body")
        val json = JSONObject(body)

        val name = json.optString("name", city)
        val main = json.getJSONObject("main")
        val weatherArr = json.getJSONArray("weather")
        val weatherObj = weatherArr.getJSONObject(0)
        val windObj = json.optJSONObject("wind")

        val temp = main.optDouble("temp", Double.NaN)
        val feels = main.optDouble("feels_like", Double.NaN)
        val condition = weatherObj.optString("description", "Unknown")
            .replaceFirstChar { it.uppercase() }
        val humidity = main.optInt("humidity", 0)
        val windSpeed = windObj?.optDouble("speed", 0.0) ?: 0.0

        val dt = json.optLong("dt", 0L)
        val updated = if (dt > 0) {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            sdf.format(Date(dt * 1000))
        } else ""

        WeatherUI(
            city = name,
            temp = if (temp.isNaN()) 0.0 else temp,
            feelsLike = if (feels.isNaN()) 0.0 else feels,
            condition = condition,
            humidity = humidity,
            windSpeed = windSpeed,
            updatedAt = updated
        )
    }
}

/** Durian season heuristic */
fun determineDurianSeason(now: Date = Date()): String {
    val cal = Calendar.getInstance().apply { time = now }
    val month = cal.get(Calendar.MONTH) + 1 // 1..12

    return when (month) {
        in 6..8 -> "Peak durian season (likely abundant). Typical peak: June–August."
        5, 9 -> "Durian season (start/end). You may find fruit in markets."
        4, 10 -> "Early/Late season — limited availability."
        else -> "Off-season. Fresh local durian unlikely; imported/processed fruit may be available."
    }
}
