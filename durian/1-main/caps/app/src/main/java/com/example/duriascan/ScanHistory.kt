package com.example.duriascan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

// ==========================
// Data Model
// ==========================
data class ScanHistoryItem(
    val result: String,
    val timestamp: Long,
    val weather: String,
    val recommendation: String,
    val imagePath: String?,
    var status: String = "Normal" // "Normal" or "Help"
)

// ==========================
// SharedPreferences Storage (Per User, Offline Ready)
// ==========================
object ScanHistoryStorage {
    private const val PREF_NAME = "scan_history"

    private fun getKeyForUser(userId: String?): String {
        return "history_${userId ?: "guest"}"
    }

    fun save(context: Context, history: List<ScanHistoryItem>) {
        val user = FirebaseAuth.getInstance().currentUser
        val key = getKeyForUser(user?.uid)

        try {
            val arr = JSONArray()
            history.forEach {
                val obj = JSONObject()
                obj.put("result", it.result)
                obj.put("timestamp", it.timestamp)
                obj.put("weather", it.weather)
                obj.put("recommendation", it.recommendation)
                obj.put("imagePath", it.imagePath ?: JSONObject.NULL)
                obj.put("status", it.status)
                arr.put(obj)
            }
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(key, arr.toString())
                .apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun load(context: Context): List<ScanHistoryItem> {
        val user = FirebaseAuth.getInstance().currentUser
        val key = getKeyForUser(user?.uid)

        return try {
            val str = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getString(key, null) ?: return emptyList()
            val arr = JSONArray(str)
            val list = mutableListOf<ScanHistoryItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    ScanHistoryItem(
                        result = obj.optString("result", "Unknown"),
                        timestamp = obj.optLong("timestamp", 0L),
                        weather = obj.optString("weather", "Unknown"),
                        recommendation = obj.optString("recommendation", "N/A"),
                        imagePath = if (obj.isNull("imagePath")) null else obj.optString("imagePath"),
                        status = obj.optString("status", "Normal")
                    )
                )
            }
            list
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }
}

// ==========================
// Save Bitmap Helper
// ==========================
fun saveBitmapToFile(context: Context, bitmap: Bitmap): String {
    val file = File(context.filesDir, "scan_${System.currentTimeMillis()}.jpg")
    FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
    }
    return file.absolutePath
}

// ==========================
// Firestore Sync
// ==========================
fun uploadHelpToFirebase(item: ScanHistoryItem, onResult: (Boolean) -> Unit) {
    val user = FirebaseAuth.getInstance().currentUser
    if (user == null) {
        onResult(false)
        return
    }

    val db = FirebaseFirestore.getInstance()
    val docId = item.timestamp.toString() // gamitin natin timestamp as unique id

    val data = hashMapOf(
        "result" to item.result,
        "timestamp" to item.timestamp,
        "weather" to item.weather,
        "recommendation" to item.recommendation,
        "imagePath" to (item.imagePath ?: ""),
        "status" to "Help"
    )

    db.collection("users")
        .document(user.uid)
        .collection("scans")
        .document(docId)
        .set(data)
        .addOnSuccessListener { onResult(true) }
        .addOnFailureListener { onResult(false) }
}

fun deleteHelpFromFirebase(item: ScanHistoryItem, onResult: (Boolean) -> Unit) {
    val user = FirebaseAuth.getInstance().currentUser
    if (user == null) {
        onResult(false)
        return
    }

    val db = FirebaseFirestore.getInstance()
    val docId = item.timestamp.toString()

    db.collection("users")
        .document(user.uid)
        .collection("scans")
        .document(docId)
        .delete()
        .addOnSuccessListener { onResult(true) }
        .addOnFailureListener { onResult(false) }
}

// ==========================
// UI - Scan History Screen
// ==========================
@Composable
fun ScanHistoryScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scanHistory by remember { mutableStateOf(ScanHistoryStorage.load(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFAF8F0))
            .padding(16.dp)
    ) {
        Text(
            text = "Scan History",
            color = Color(0xFF4A7C2C),
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (scanHistory.isEmpty()) {
            EmptyHistoryPlaceholder()
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(scanHistory) { item ->
                    HistoryCard(
                        item = item,
                        onDelete = {
                            scope.launch(Dispatchers.IO) {
                                val newList = scanHistory.toMutableList().apply { remove(item) }
                                ScanHistoryStorage.save(context, newList)
                                scanHistory = newList

                                // auto delete from firebase kung naka Help
                                if (item.status == "Help") {
                                    deleteHelpFromFirebase(item) {}
                                }
                            }
                        },
                        onHelpToggle = { updatedItem ->
                            scope.launch(Dispatchers.IO) {
                                val newList = scanHistory.map {
                                    if (it.timestamp == updatedItem.timestamp) updatedItem else it
                                }
                                ScanHistoryStorage.save(context, newList)
                                scanHistory = newList

                                if (updatedItem.status == "Help") {
                                    uploadHelpToFirebase(updatedItem) { success ->
                                        println("Upload: $success")
                                    }
                                } else {
                                    deleteHelpFromFirebase(updatedItem) { success ->
                                        println("Delete: $success")
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyHistoryPlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFF4EBC3), shape = RoundedCornerShape(12.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "NO SCAN HISTORY AVAILABLE",
                color = Color(0xFF8C6E3C),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )
        }
    }
}

// ==========================
// History Card
// ==========================
@Composable
fun HistoryCard(item: ScanHistoryItem, onDelete: () -> Unit, onHelpToggle: (ScanHistoryItem) -> Unit) {
    var isHelp by remember { mutableStateOf(item.status == "Help") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isHelp) Color(0xFFBC4749) else Color(0xFF6A994E)
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {

            item.imagePath?.let { path ->
                val file = File(path)
                if (file.exists()) {
                    val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Scanned Leaf",
                        modifier = Modifier.fillMaxWidth().height(180.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            Text(item.result, color = Color.White, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(item.timestamp)),
                color = Color(0xFFD9F0C7),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text("🌤 ${item.weather}", color = Color(0xFFD9F0C7), style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text("💡 ${item.recommendation}", color = Color(0xFFFFF3B0), style = MaterialTheme.typography.bodySmall)

            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        isHelp = !isHelp
                        val updated = item.copy(status = if (isHelp) "Help" else "Normal")
                        onHelpToggle(updated)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isHelp) Color(0xFF6A994E) else Color(0xFFBC4749)
                    )
                ) {
                    Text(if (isHelp) "Cancel Help" else "Help", color = Color.White)
                }

                Button(
                    onClick = onDelete,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF333333))
                ) {
                    Text("Delete", color = Color.White)
                }
            }
        }
    }
}
