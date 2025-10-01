package com.example.duriascan

import android.Manifest
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.tensorflow.lite.support.common.FileUtil
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.task.vision.classifier.ImageClassifier
import java.io.File
import java.io.IOException
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeafScanScreen() {
    val context = LocalContext.current
    var selectedImage by remember { mutableStateOf<Bitmap?>(null) }
    var predictionResult by remember { mutableStateOf("No scan yet") }
    var weatherInfo by remember { mutableStateOf("Fetching weather...") }
    val tempUri = remember { mutableStateOf<Uri?>(null) }

    // Weather info on launch
    LaunchedEffect(Unit) {
        CoroutineScope(Dispatchers.IO).launch {
            weatherInfo = fetchWeather() ?: "No internet (offline mode)"
        }
    }

    // Gallery launcher
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            val bitmap = MediaStore.Images.Media.getBitmap(context.contentResolver, it)
            selectedImage = bitmap
            predictionResult = runModel(context, bitmap)
        }
    }

    // Camera launcher
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && tempUri.value != null) {
            try {
                val bitmap = MediaStore.Images.Media.getBitmap(context.contentResolver, tempUri.value)
                selectedImage = bitmap
                predictionResult = runModel(context, bitmap)
            } catch (e: Exception) {
                Log.e("DuriaScan", "Error reading captured image", e)
            }
        }
    }

    // Permission launcher for CAMERA
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            tempUri.value?.let { uri -> cameraLauncher.launch(uri) }
        } else {
            Log.e("DuriaScan", "Camera permission denied")
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("DuriaScan: Leaf Disease Detector") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // Camera Button
            Button(
                onClick = {
                    try {
                        val photoFile = File.createTempFile(
                            "leaf_capture_", ".jpg",
                            context.externalCacheDir
                        )
                        tempUri.value = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.provider",
                            photoFile
                        )
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    } catch (e: Exception) {
                        Log.e("DuriaScan", "Error creating temp file for camera", e)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("📷 Capture with Camera")
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Gallery Button
            Button(
                onClick = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("🖼 Pick from Gallery")
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Display selected image
            selectedImage?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = "Scanned Leaf",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                )
                Spacer(modifier = Modifier.height(20.dp))
            }

            // Prediction text
            Text("Prediction: $predictionResult", style = MaterialTheme.typography.bodyLarge)
            Spacer(modifier = Modifier.height(10.dp))

            // Weather Info
            Text("🌤 Weather: $weatherInfo", style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(10.dp))

            // Date/Time
            val currentDate = remember { Date(System.currentTimeMillis()) }
            Text("📅 Date: $currentDate", style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(10.dp))

            // Recommendation
            val recommendation = remember(predictionResult) {
                getRecommendation(predictionResult)
            }
            Text("💡 Recommendation: $recommendation", style = MaterialTheme.typography.bodyLarge)

            Spacer(modifier = Modifier.height(20.dp))

            // Add to History Button
            selectedImage?.let { bitmap ->
                Button(
                    onClick = {
                        try {
                            val path = saveBitmapToFile(context, bitmap)
                            val newItem = ScanHistoryItem(
                                result = predictionResult,
                                timestamp = System.currentTimeMillis(),
                                weather = weatherInfo,
                                recommendation = recommendation,
                                imagePath = path
                            )
                            val newList = ScanHistoryStorage.load(context).toMutableList()
                            newList.add(0, newItem)
                            ScanHistoryStorage.save(context, newList)

                            Log.d("DuriaScan", "✅ Added to history successfully")
                        } catch (e: Exception) {
                            Log.e("DuriaScan", "❌ Failed to add history", e)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("➕ Add to History")
                }
            }
        }
    }
}

// Run model
fun runModel(context: android.content.Context, bitmap: Bitmap): String {
    return try {
        val rawLabels = FileUtil.loadLabels(context, "labels.txt")
        val labels = rawLabels.map { it.split(" ", limit = 2).last() }

        val classifier = ImageClassifier.createFromFile(context, "ml/model.tflite")
        val image = TensorImage.fromBitmap(bitmap)
        val results = classifier.classify(image)

        if (results.isNotEmpty()) {
            val index = results[0].categories[0].index
            val label = if (index in labels.indices) labels[index] else "Unknown"
            "Detected: $label"
        } else {
            "No disease detected"
        }
    } catch (e: IOException) {
        Log.e("DuriaScan", "Error loading model or labels", e)
        "Error loading model"
    } catch (e: Exception) {
        Log.e("DuriaScan", "Error during prediction", e)
        "Prediction failed: ${e.message}"
    }
}

// Fetch weather
fun fetchWeather(): String? {
    return try {
        val apiKey = BuildConfig.OWM_API_KEY
        val city = "Davao"
        val client = OkHttpClient()
        val request = Request.Builder()
            .url("https://api.openweathermap.org/data/2.5/weather?q=$city&appid=$apiKey&units=metric")
            .build()
        val response = client.newCall(request).execute()
        val body = response.body?.string() ?: return null

        val json = JSONObject(body)
        val temp = json.getJSONObject("main").getDouble("temp")
        val desc = json.getJSONArray("weather").getJSONObject(0).getString("description")

        "${temp}°C, $desc"
    } catch (e: Exception) {
        Log.e("DuriaScan", "Weather fetch failed", e)
        null
    }
}

// Recommendation rules
fun getRecommendation(disease: String): String {
    return when {
        disease.contains("Algal", true) -> "Algal spots detected. Prune infected leaves, avoid excessive watering, and apply fungicide if severe."
        disease.contains("Yellow", true) -> "Possible Nitrogen Deficiency. Apply balanced fertilizer rich in Nitrogen."
        disease.contains("Healthy", true) -> "Leaf appears healthy. Maintain good practices."
        disease.contains("spot", true) -> "Leaf Spot detected. Avoid overhead watering, apply copper-based fungicide."
        disease.contains("blight", true) -> "Leaf Blight detected. Remove affected leaves, improve air circulation, apply fungicide."
        else -> "Recommendation not available. Consult local agri technician."
    }
}
