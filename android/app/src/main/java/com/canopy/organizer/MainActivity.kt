package com.canopy.organizer

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val CanopyBg = Color(0xFF141917)
private val CanopyCard = Color(0xFF1E2723)
private val CanopyAccent = Color(0xFF86EFAC)
private val CanopyPrimary = Color(0xFF16A34A)
private val CanopyText = Color(0xFFF0FDF4)
private val CanopyMuted = Color(0xFF9FB3A7)

data class PlannedMoveUi(val ruleId: String, val srcName: String, val destPath: String)
data class DuplicateGroupUi(val size: Long, val keep: String, val duplicates: List<String>)

class MainActivity : ComponentActivity() {
    private lateinit var store: ConfigStore

    private val notifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ConfigStore(this)
        store.ensureConfig()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        handleShareIntent(intent)

        setContent {
            val darkColors = darkColorScheme(
                primary = CanopyPrimary,
                secondary = CanopyAccent,
                background = CanopyBg,
                surface = CanopyCard,
                onPrimary = Color.White,
                onBackground = CanopyText,
                onSurface = CanopyText
            )
            MaterialTheme(colorScheme = darkColors) {
                CanopyApp(
                    store = store,
                    hasStorageAccess = { hasAllFilesAccess() },
                    requestStorageAccess = { openAllFilesAccessSettings() },
                    setWatcherService = { enabled -> toggleWatcherService(enabled) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        @Suppress("DEPRECATION")
        val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: return
        val path = uri.path ?: return
        val cfg = store.ensureConfig()
        NativeBridge.organizeSingleFile(
            filePath = path,
            domain = null,
            sourceUrl = null,
            configToml = cfg,
            journalPath = store.journalFile.absolutePath
        )
    }

    private fun hasAllFilesAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }

    private fun openAllFilesAccessSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
    }

    private fun toggleWatcherService(enabled: Boolean) {
        store.watcherEnabled = enabled
        val serviceIntent = Intent(this, DownloadWatcherService::class.java)
        if (enabled) {
            ContextCompat.startForegroundService(this, serviceIntent)
        } else {
            stopService(serviceIntent)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CanopyApp(
    store: ConfigStore,
    hasStorageAccess: () -> Boolean,
    requestStorageAccess: () -> Unit,
    setWatcherService: (Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf("Hazır") }
    var plannedMoves by remember { mutableStateOf<List<PlannedMoveUi>>(emptyList()) }
    var duplicateGroups by remember { mutableStateOf<List<DuplicateGroupUi>>(emptyList()) }
    var watcherOn by remember { mutableStateOf(store.watcherEnabled) }
    var bridgeOn by remember { mutableStateOf(store.bridgeEnabled) }
    var configText by remember { mutableStateOf(store.ensureConfig()) }

    val storageOk = hasStorageAccess()

    Scaffold(
        containerColor = CanopyBg,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Canopy", color = CanopyAccent, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = CanopyCard,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (NativeBridge.isLoaded) "Rust ARM64" else "UI Modu",
                                fontSize = 11.sp,
                                color = if (NativeBridge.isLoaded) CanopyAccent else Color(0xFFFBBF24),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CanopyBg)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = CanopyCard) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Folder, contentDescription = null) },
                    label = { Text("Plan") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Sync, contentDescription = null) },
                    label = { Text("Köprü") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Rule, contentDescription = null) },
                    label = { Text("Kurallar") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                    label = { Text("Kopyalar") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp)
        ) {
            if (!storageOk) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF3B2F12)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "Dosya Erişim İzni Gerekli",
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFFDE68A)
                        )
                        Text(
                            "İndirilenler klasörünü düzenlemek için tüm dosyalara erişim izni verin.",
                            fontSize = 12.sp,
                            color = Color(0xFFFEF3C7)
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = requestStorageAccess) {
                            Text("İzin Ver")
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    Text(
                        text = store.downloadsDir.absolutePath,
                        fontSize = 12.sp,
                        color = CanopyMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    val json = withContext(Dispatchers.IO) {
                                        NativeBridge.planFiles(
                                            store.downloadsDir.absolutePath,
                                            store.ensureConfig()
                                        )
                                    }
                                    val obj = JSONObject(json)
                                    if (obj.optBoolean("ok", false)) {
                                        val arr = obj.optJSONArray("moves")
                                        val list = mutableListOf<PlannedMoveUi>()
                                        if (arr != null) {
                                            for (i in 0 until arr.length()) {
                                                val item = arr.getJSONObject(i)
                                                list += PlannedMoveUi(
                                                    ruleId = item.optString("rule_id"),
                                                    srcName = item.optString("src").substringAfterLast('/'),
                                                    destPath = item.optString("dest")
                                                )
                                            }
                                        }
                                        plannedMoves = list
                                        statusMessage = "${list.size} dosya taşınmaya hazır"
                                    } else {
                                        statusMessage = obj.optString("error", "Plan oluşturulamadı")
                                    }
                                }
                            }
                        ) {
                            Text("Planla")
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    val json = withContext(Dispatchers.IO) {
                                        NativeBridge.applyPlan(
                                            store.downloadsDir.absolutePath,
                                            store.ensureConfig(),
                                            store.journalFile.absolutePath
                                        )
                                    }
                                    val obj = JSONObject(json)
                                    statusMessage = if (obj.optBoolean("ok", false)) {
                                        val count = obj.optInt("moved_count", 0)
                                        plannedMoves = emptyList()
                                        "$count dosya düzenlendi"
                                    } else {
                                        obj.optString("error", "Uygulanamadı")
                                    }
                                }
                            }
                        ) {
                            Text("Uygula")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val json = withContext(Dispatchers.IO) {
                                        NativeBridge.undoLast(store.journalFile.absolutePath)
                                    }
                                    val obj = JSONObject(json)
                                    statusMessage = if (obj.optBoolean("ok", false)) {
                                        "${obj.optInt("reverted_count", 0)} işlem geri alındı"
                                    } else {
                                        obj.optString("error", "Geri alınacak kayıt yok")
                                    }
                                }
                            }
                        ) {
                            Text("Geri Al")
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(statusMessage, color = CanopyAccent, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(plannedMoves) { mv ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = CanopyCard),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(mv.srcName, fontWeight = FontWeight.Medium)
                                    Text(
                                        "→ ${mv.destPath.substringAfter(store.downloadsDir.absolutePath + "/")}",
                                        color = CanopyAccent,
                                        fontSize = 12.sp
                                    )
                                    Text("Kural: ${mv.ruleId}", color = CanopyMuted, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CanopyCard),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Arka Plan İzleyici", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "İndirilenler klasörünü otomatik izler.",
                                        fontSize = 12.sp,
                                        color = CanopyMuted
                                    )
                                }
                                Switch(
                                    checked = watcherOn,
                                    onCheckedChange = {
                                        watcherOn = it
                                        setWatcherService(it)
                                    }
                                )
                            }

                            HorizontalDivider(color = Color(0xFF2D3A34))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Tarayıcı HTTP Köprüsü", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "http://127.0.0.1:${store.bridgePort}/organize",
                                        fontSize = 12.sp,
                                        color = CanopyAccent
                                    )
                                }
                                Switch(
                                    checked = bridgeOn,
                                    onCheckedChange = {
                                        bridgeOn = it
                                        store.bridgeEnabled = it
                                        if (watcherOn) {
                                            setWatcherService(false)
                                            setWatcherService(true)
                                        }
                                    }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CanopyCard),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Desteklenen Android Tarayıcılar", fontWeight = FontWeight.SemiBold)
                            Text("• Firefox for Android / Fenix / Iceraven / Mull (extension-android-firefox)", fontSize = 12.sp, color = CanopyMuted)
                            Text("• Kiwi, Lemur, Quetta ve Chromium tabanlı tarayıcılar (extension-android-chromium)", fontSize = 12.sp, color = CanopyMuted)
                            Text("• Diğer tarayıcılar: Dosyayı Canopy'ye Paylaş (SEND) veya arka plan izleyiciyi aç.", fontSize = 12.sp, color = CanopyMuted)
                        }
                    }
                }

                2 -> {
                    OutlinedTextField(
                        value = configText,
                        onValueChange = { configText = it },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        textStyle = LocalTextStyle.current.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        ),
                        label = { Text("config.toml") }
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            store.saveConfig(configText)
                            statusMessage = "config.toml kaydedildi"
                        }
                    ) {
                        Text("Kaydet")
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(statusMessage, color = CanopyAccent, fontSize = 12.sp)
                }

                3 -> {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                val json = withContext(Dispatchers.IO) {
                                    NativeBridge.findDuplicates(store.downloadsDir.absolutePath)
                                }
                                val obj = JSONObject(json)
                                if (obj.optBoolean("ok", false)) {
                                    val arr = obj.optJSONArray("groups")
                                    val list = mutableListOf<DuplicateGroupUi>()
                                    if (arr != null) {
                                        for (i in 0 until arr.length()) {
                                            val g = arr.getJSONObject(i)
                                            val dupsArr = g.optJSONArray("duplicates")
                                            val dups = mutableListOf<String>()
                                            if (dupsArr != null) {
                                                for (j in 0 until dupsArr.length()) {
                                                    dups += dupsArr.getString(j).substringAfterLast('/')
                                                }
                                            }
                                            list += DuplicateGroupUi(
                                                size = g.optLong("size", 0L),
                                                keep = g.optString("keep").substringAfterLast('/'),
                                                duplicates = dups
                                            )
                                        }
                                    }
                                    duplicateGroups = list
                                    statusMessage = if (list.isEmpty()) "Yinelenen dosya yok" else "${list.size} kopya grubu bulundu"
                                } else {
                                    statusMessage = obj.optString("error", "Tarama hatası")
                                }
                            }
                        }
                    ) {
                        Text("BLAKE3 ile Kopyaları Tara")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(statusMessage, color = CanopyAccent, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(duplicateGroups) { g ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = CanopyCard),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("Tutulan: ${g.keep} (${g.size} B)", fontWeight = FontWeight.Medium)
                                    g.duplicates.forEach { d ->
                                        Text("• Kopya: $d", fontSize = 12.sp, color = CanopyMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
