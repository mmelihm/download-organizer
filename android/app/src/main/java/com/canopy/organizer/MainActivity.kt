package com.canopy.organizer

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val CanopyBg = Color(0xFF0E1311)
private val CanopySurface = Color(0xFF161E1A)
private val CanopySurfaceHigh = Color(0xFF1E2924)
private val CanopyOutline = Color(0xFF2B3B33)
private val CanopyPrimary = Color(0xFF16A34A)
private val CanopyAccent = Color(0xFF86EFAC)
private val CanopyText = Color(0xFFF0FDF4)
private val CanopyMuted = Color(0xFF94A89D)
private val CanopyAmber = Color(0xFFFBBF24)
private val CanopyAmberContainer = Color(0xFF31250E)

private val CanopyColorScheme = darkColorScheme(
    primary = CanopyPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF143D23),
    onPrimaryContainer = CanopyAccent,
    secondary = CanopyAccent,
    onSecondary = Color(0xFF0B2414),
    background = CanopyBg,
    onBackground = CanopyText,
    surface = CanopySurface,
    onSurface = CanopyText,
    surfaceVariant = CanopySurfaceHigh,
    onSurfaceVariant = CanopyMuted,
    outline = CanopyOutline
)

private data class PlannedMoveUi(
    val ruleId: String,
    val srcName: String,
    val ext: String,
    val destPath: String
)

private data class DuplicateGroupUi(
    val size: Long,
    val keep: String,
    val duplicates: List<String>
)

private data class NavItem(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    private lateinit var store: ConfigStore

    private val notifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = ConfigStore(this)
        store.ensureConfig()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        handleShareIntent(intent)

        setContent {
            MaterialTheme(colorScheme = CanopyColorScheme) {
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var isBusy by remember { mutableStateOf(false) }
    var plannedMoves by remember { mutableStateOf<List<PlannedMoveUi>>(emptyList()) }
    var duplicateGroups by remember { mutableStateOf<List<DuplicateGroupUi>>(emptyList()) }
    var watcherOn by remember { mutableStateOf(store.watcherEnabled) }
    var bridgeOn by remember { mutableStateOf(store.bridgeEnabled) }
    var bridgePort by remember { mutableIntStateOf(store.bridgePort) }
    var configText by remember { mutableStateOf(store.ensureConfig()) }

    val storageOk = hasStorageAccess()
    val navItems = remember {
        listOf(
            NavItem("Plan", Icons.Outlined.Folder, Icons.Rounded.Folder),
            NavItem("Köprü", Icons.Outlined.Hub, Icons.Rounded.Hub),
            NavItem("Kurallar", Icons.Outlined.Tune, Icons.Rounded.Tune),
            NavItem("Kopyalar", Icons.Outlined.FileCopy, Icons.Rounded.FileCopy)
        )
    }

    fun showToast(msg: String) {
        scope.launch {
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    Scaffold(
        containerColor = CanopyBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CanopyBg),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.canopy_logo),
                            contentDescription = "Canopy Logo",
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Column {
                            Text(
                                text = "Canopy",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = CanopyText
                            )
                            Text(
                                text = "v0.1.1",
                                fontSize = 11.sp,
                                color = CanopyMuted
                            )
                        }
                    }
                },
                actions = {
                    Surface(
                        color = if (NativeBridge.isLoaded) Color(0xFF143D23) else CanopyAmberContainer,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(
                            1.dp,
                            if (NativeBridge.isLoaded) CanopyPrimary.copy(alpha = 0.5f) else CanopyAmber.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (NativeBridge.isLoaded) CanopyAccent else CanopyAmber)
                            )
                            Text(
                                text = if (NativeBridge.isLoaded) "Rust" else "UI Modu",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (NativeBridge.isLoaded) CanopyAccent else CanopyAmber
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = CanopySurface,
                tonalElevation = 0.dp
            ) {
                navItems.forEachIndexed { index, item ->
                    val selected = selectedTab == index
                    NavigationBarItem(
                        selected = selected,
                        onClick = { selectedTab = index },
                        icon = {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.icon,
                                contentDescription = item.label
                            )
                        },
                        label = { Text(item.label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = CanopyAccent,
                            selectedTextColor = CanopyAccent,
                            indicatorColor = Color(0xFF143D23),
                            unselectedIconColor = CanopyMuted,
                            unselectedTextColor = CanopyMuted
                        )
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            if (!storageOk) {
                PermissionBanner(onGrant = requestStorageAccess)
                Spacer(Modifier.height(12.dp))
            }

            if (isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = CanopyAccent,
                    trackColor = CanopySurfaceHigh
                )
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "tab_content"
            ) { tab ->
                when (tab) {
                    0 -> PlanScreen(
                        downloadsPath = store.downloadsDir.absolutePath,
                        moves = plannedMoves,
                        watcherOn = watcherOn,
                        bridgeOn = bridgeOn,
                        isBusy = isBusy,
                        onPlan = {
                            scope.launch {
                                isBusy = true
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
                                            val name = item.optString("src").substringAfterLast('/')
                                            val ext = name.substringAfterLast('.', "").uppercase().take(4)
                                            list += PlannedMoveUi(
                                                ruleId = item.optString("rule_id"),
                                                srcName = name,
                                                ext = if (ext.isBlank()) "DOS" else ext,
                                                destPath = item.optString("dest")
                                                    .substringAfter(store.downloadsDir.absolutePath + "/")
                                            )
                                        }
                                    }
                                    plannedMoves = list
                                    showToast("${list.size} dosya taşınmaya hazır")
                                } else {
                                    showToast(obj.optString("error", "Plan oluşturulamadı"))
                                }
                                isBusy = false
                            }
                        },
                        onApply = {
                            scope.launch {
                                isBusy = true
                                val json = withContext(Dispatchers.IO) {
                                    NativeBridge.applyPlan(
                                        store.downloadsDir.absolutePath,
                                        store.ensureConfig(),
                                        store.journalFile.absolutePath
                                    )
                                }
                                val obj = JSONObject(json)
                                if (obj.optBoolean("ok", false)) {
                                    val count = obj.optInt("moved_count", 0)
                                    plannedMoves = emptyList()
                                    showToast("$count dosya düzenlendi")
                                } else {
                                    showToast(obj.optString("error", "Uygulanamadı"))
                                }
                                isBusy = false
                            }
                        },
                        onUndo = {
                            scope.launch {
                                isBusy = true
                                val json = withContext(Dispatchers.IO) {
                                    NativeBridge.undoLast(store.journalFile.absolutePath)
                                }
                                val obj = JSONObject(json)
                                if (obj.optBoolean("ok", false)) {
                                    showToast("${obj.optInt("reverted_count", 0)} işlem geri alındı")
                                } else {
                                    showToast(obj.optString("error", "Geri alınacak kayıt yok"))
                                }
                                isBusy = false
                            }
                        }
                    )

                    1 -> BridgeScreen(
                        watcherOn = watcherOn,
                        bridgeOn = bridgeOn,
                        bridgePort = bridgePort,
                        onWatcherChange = {
                            watcherOn = it
                            setWatcherService(it)
                            showToast(if (it) "Arka plan izleyici başlatıldı" else "İzleyici durduruldu")
                        },
                        onBridgeChange = {
                            bridgeOn = it
                            store.bridgeEnabled = it
                            if (watcherOn) {
                                setWatcherService(false)
                                setWatcherService(true)
                            }
                        },
                        onPortChange = { newPort ->
                            bridgePort = newPort
                            store.bridgePort = newPort
                            if (watcherOn) {
                                setWatcherService(false)
                                setWatcherService(true)
                            }
                            showToast("Port $newPort olarak kaydedildi")
                        },
                        onCopyUrl = { url ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Canopy Bridge", url))
                            showToast("Köprü adresi kopyalandı")
                        }
                    )

                    2 -> RulesScreen(
                        configText = configText,
                        onConfigChange = { configText = it },
                        onSave = {
                            store.saveConfig(configText)
                            showToast("config.toml kaydedildi")
                        },
                        onReset = {
                            val defaults = NativeBridge.defaultConfigToml(store.downloadsDir.absolutePath)
                            configText = defaults
                            store.saveConfig(defaults)
                            showToast("Varsayılan kurallar yüklendi")
                        }
                    )

                    3 -> DuplicatesScreen(
                        groups = duplicateGroups,
                        isBusy = isBusy,
                        onScan = {
                            scope.launch {
                                isBusy = true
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
                                    showToast(
                                        if (list.isEmpty()) "Yinelenen dosya bulunamadı"
                                        else "${list.size} kopya grubu bulundu"
                                    )
                                } else {
                                    showToast(obj.optString("error", "Tarama hatası"))
                                }
                                isBusy = false
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionBanner(onGrant: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CanopyAmberContainer,
        border = BorderStroke(1.dp, CanopyAmber.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = CanopyAmber
            )
            Column(Modifier.weight(1f)) {
                Text("Dosya Erişim İzni", fontWeight = FontWeight.SemiBold, color = Color(0xFFFDE68A))
                Text(
                    "İndirilenler klasörünü düzenlemek için tüm dosyalara erişim ver.",
                    fontSize = 12.sp,
                    color = Color(0xFFFEF3C7)
                )
            }
            FilledTonalButton(
                onClick = onGrant,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = CanopyAmber,
                    contentColor = Color(0xFF1F1605)
                )
            ) {
                Text("İzin Ver", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PlanScreen(
    downloadsPath: String,
    moves: List<PlannedMoveUi>,
    watcherOn: Boolean,
    bridgeOn: Boolean,
    isBusy: Boolean,
    onPlan: () -> Unit,
    onApply: () -> Unit,
    onUndo: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Hero Summary Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = CanopySurface,
            border = BorderStroke(1.dp, CanopyOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF173623), CanopySurface)
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "İndirilenler Özeti",
                                fontSize = 13.sp,
                                color = CanopyAccent,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${moves.size} planlanan taşıma",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = CanopyText
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CanopyPrimary.copy(alpha = 0.2f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = CanopyAccent
                                )
                            }
                        }
                    }

                    Text(
                        text = downloadsPath,
                        fontSize = 11.sp,
                        color = CanopyMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusChip(label = "İzleyici", active = watcherOn)
                        StatusChip(label = "HTTP Köprü", active = bridgeOn)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                enabled = !isBusy,
                onClick = onPlan
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Planla", fontWeight = FontWeight.SemiBold)
            }
            Button(
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D)),
                onClick = onApply
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Uygula", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(14.dp),
                enabled = !isBusy,
                border = BorderStroke(1.dp, CanopyOutline),
                onClick = onUndo
            ) {
                Icon(Icons.Rounded.Undo, contentDescription = null, tint = CanopyAccent, modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.height(14.dp))

        if (moves.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.CheckCircleOutline,
                        contentDescription = null,
                        tint = CanopyOutline,
                        modifier = Modifier.size(56.dp)
                    )
                    Text("Henüz bekleyen taşıma yok", color = CanopyMuted, fontWeight = FontWeight.Medium)
                    Text(
                        "Dosyalarını önizlemek için Planla'ya dokun.",
                        fontSize = 12.sp,
                        color = CanopyMuted.copy(alpha = 0.7f)
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(moves) { mv ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CanopySurface,
                        border = BorderStroke(1.dp, CanopyOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF143D23),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = mv.ext,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CanopyAccent
                                    )
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = mv.srcName,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "→ ${mv.destPath}",
                                    fontSize = 12.sp,
                                    color = CanopyAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = CanopySurfaceHigh
                            ) {
                                Text(
                                    text = mv.ruleId,
                                    fontSize = 10.sp,
                                    color = CanopyMuted,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, active: Boolean) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (active) Color(0xFF143D23) else CanopySurfaceHigh,
        border = BorderStroke(1.dp, if (active) CanopyPrimary.copy(alpha = 0.6f) else CanopyOutline)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (active) CanopyAccent else CanopyMuted)
            )
            Text(
                text = label,
                fontSize = 11.sp,
                color = if (active) CanopyAccent else CanopyMuted,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun BridgeScreen(
    watcherOn: Boolean,
    bridgeOn: Boolean,
    bridgePort: Int,
    onWatcherChange: (Boolean) -> Unit,
    onBridgeChange: (Boolean) -> Unit,
    onPortChange: (Int) -> Unit,
    onCopyUrl: (String) -> Unit
) {
    val endpoint = "http://127.0.0.1:$bridgePort/organize"
    var portDraft by remember(bridgePort) { mutableStateOf(bridgePort.toString()) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = CanopySurface,
                border = BorderStroke(1.dp, CanopyOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Arka Plan İzleyici", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                "İndirilenler klasörüne düşen dosyaları anında düzenler.",
                                fontSize = 12.sp,
                                color = CanopyMuted
                            )
                        }
                        Switch(checked = watcherOn, onCheckedChange = onWatcherChange)
                    }

                    HorizontalDivider(color = CanopyOutline)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Yerel HTTP Köprüsü", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                "Yalnızca 127.0.0.1 üzerinden tarayıcı eklentilerine açılır.",
                                fontSize = 12.sp,
                                color = CanopyMuted
                            )
                        }
                        Switch(checked = bridgeOn, onCheckedChange = onBridgeChange)
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CanopyBg,
                        border = BorderStroke(1.dp, CanopyOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = endpoint,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = CanopyAccent,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onCopyUrl(endpoint) }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "Kopyala",
                                    tint = CanopyAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = portDraft,
                            onValueChange = { portDraft = it.filter(Char::isDigit).take(5) },
                            label = { Text("Port") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        FilledTonalButton(
                            onClick = {
                                val parsed = portDraft.toIntOrNull()?.coerceIn(1024, 65535) ?: 19742
                                portDraft = parsed.toString()
                                onPortChange(parsed)
                            },
                            modifier = Modifier.height(54.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Uygula")
                        }
                    }
                }
            }
        }

        item {
            BrowserGuideCard(
                title = "Firefox for Android",
                subtitle = "Fenix · Iceraven · Mull · Fennec",
                detail = "canopy-android-firefox.xpi eklentisini kur. Tamamlanan indirmeler otomatik olarak 127.0.0.1:$bridgePort köprüsüne iletilir."
            )
        }
        item {
            BrowserGuideCard(
                title = "Chromium Android",
                subtitle = "Kiwi · Lemur · Quetta",
                detail = "canopy-android-chromium.zip eklentisini Geliştirici Modu'ndan yükle. Köprü kapalıyken bile .apk dahil klasörleme çalışır."
            )
        }
        item {
            BrowserGuideCard(
                title = "Diğer Tarayıcılar",
                subtitle = "Chrome · Samsung Internet · Brave",
                detail = "Arka plan izleyiciyi aç veya indirilen dosyayı Paylaş menüsünden doğrudan Canopy'ye gönder."
            )
        }
    }
}

@Composable
private fun BrowserGuideCard(title: String, subtitle: String, detail: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CanopySurface,
        border = BorderStroke(1.dp, CanopyOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Public, contentDescription = null, tint = CanopyAccent, modifier = Modifier.size(18.dp))
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            Text(subtitle, fontSize = 11.sp, color = CanopyAccent)
            Spacer(Modifier.height(2.dp))
            Text(detail, fontSize = 12.sp, color = CanopyMuted, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun RulesScreen(
    configText: String,
    onConfigChange: (String) -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = configText,
            onValueChange = onConfigChange,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            textStyle = LocalTextStyle.current.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 18.sp
            ),
            label = { Text("config.toml") }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CanopyOutline),
                onClick = onReset
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Varsayılan")
            }
            Button(
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                onClick = onSave
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Kaydet", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DuplicatesScreen(
    groups: List<DuplicateGroupUi>,
    isBusy: Boolean,
    onScan: () -> Unit
) {
    val reclaimableBytes = remember(groups) {
        groups.sumOf { it.size * it.duplicates.size.toLong() }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CanopySurface,
            border = BorderStroke(1.dp, CanopyOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("BLAKE3 Kopya Analizi", fontSize = 12.sp, color = CanopyAccent)
                    Text(
                        text = formatBytes(reclaimableBytes),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text("${groups.size} kopya grubu", fontSize = 12.sp, color = CanopyMuted)
                }
                Button(
                    onClick = onScan,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tara")
                }
            }
        }

        if (groups.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.LayersClear, contentDescription = null, tint = CanopyOutline, modifier = Modifier.size(52.dp))
                    Text("Kopya taraması yapılmadı veya sonuç temiz", color = CanopyMuted, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(groups) { g ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CanopySurface,
                        border = BorderStroke(1.dp, CanopyOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(g.keep, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatBytes(g.size), fontSize = 12.sp, color = CanopyAccent)
                            }
                            g.duplicates.forEach { d ->
                                Text("• Kopya: $d", fontSize = 12.sp, color = CanopyMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format("%.2f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}
