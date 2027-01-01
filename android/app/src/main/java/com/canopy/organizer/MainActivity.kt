package com.canopy.organizer

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import rikka.shizuku.Shizuku

private val Bg = Color(0xFF0D1210)
private val Surface1 = Color(0xFF151C19)
private val Surface2 = Color(0xFF1C2621)
private val Line = Color(0xFF28362F)
private val Green = Color(0xFF16A34A)
private val Mint = Color(0xFF86EFAC)
private val TextMain = Color(0xFFF0FDF4)
private val TextSub = Color(0xFF8EA398)
private val Amber = Color(0xFFF59E0B)
private val AmberBg = Color(0xFF2A1F0B)

private val CanopyColors = darkColorScheme(
    primary = Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF123620),
    onPrimaryContainer = Mint,
    secondary = Mint,
    background = Bg,
    onBackground = TextMain,
    surface = Surface1,
    onSurface = TextMain,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextSub,
    outline = Line
)

private data class MoveItem(val ruleId: String, val name: String, val ext: String, val dest: String)
private data class DupGroup(val size: Long, val keep: String, val duplicates: List<String>)

class MainActivity : ComponentActivity() {
    private lateinit var store: ConfigStore
    private var shizukuVersion by mutableIntStateOf(0)
    private var notifVersion by mutableIntStateOf(0)

    private val shizukuPermListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
        shizukuVersion++
    }

    private val shizukuBinderListener = Shizuku.OnBinderReceivedListener {
        ShizukuHelper.requestPermissionIfPossible()
        shizukuVersion++
    }

    private val notifLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            notifVersion++
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = ConfigStore(this)
        store.ensureConfig()
        AppI18n.init(this)

        try {
            Shizuku.addRequestPermissionResultListener(shizukuPermListener)
            Shizuku.addBinderReceivedListener(shizukuBinderListener)
        } catch (_: Throwable) {
        }

        // Auto-request required runtime permissions on launch
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        ShizukuHelper.requestPermissionIfPossible()

        handleShareIntent(intent)

        setContent {
            MaterialTheme(colorScheme = CanopyColors) {
                CanopyDesktopStyleApp(
                    store = store,
                    shizukuTick = shizukuVersion,
                    notifTick = notifVersion,
                    hasFilesAccess = { hasAllFilesAccess() },
                    requestFilesAccess = { openAllFilesAccessSettings() },
                    hasNotifAccess = { hasNotifPermission() },
                    requestNotifAccess = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            if (ShizukuHelper.grantPostNotifications(packageName)) {
                                notifVersion++
                            } else {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    },
                    onShizukuChanged = { shizukuVersion++ },
                    setWatcherService = { enabled -> toggleWatcherService(enabled) }
                )
            }
        }
    }

    override fun onDestroy() {
        try {
            Shizuku.removeRequestPermissionResultListener(shizukuPermListener)
            Shizuku.removeBinderReceivedListener(shizukuBinderListener)
        } catch (_: Throwable) {
        }
        super.onDestroy()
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
        NativeBridge.organizeSingleFile(
            filePath = path,
            domain = null,
            sourceUrl = null,
            configToml = store.ensureConfig(),
            journalPath = store.journalFile.absolutePath
        )
    }

    private fun hasAllFilesAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }

    private fun hasNotifPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    private fun openAllFilesAccessSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (ShizukuHelper.grantAllFilesAccess(packageName)) {
                shizukuVersion++
                return
            }
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
    }

    private fun toggleWatcherService(enabled: Boolean) {
        store.watcherEnabled = enabled
        val intent = Intent(this, DownloadWatcherService::class.java)
        if (enabled) ContextCompat.startForegroundService(this, intent) else stopService(intent)
    }
}

@Composable
private fun CanopyDesktopStyleApp(
    store: ConfigStore,
    shizukuTick: Int,
    notifTick: Int,
    hasFilesAccess: () -> Boolean,
    requestFilesAccess: () -> Unit,
    hasNotifAccess: () -> Boolean,
    requestNotifAccess: () -> Unit,
    onShizukuChanged: () -> Unit,
    setWatcherService: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
                onShizukuChanged()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    var langCode by remember { mutableStateOf(store.languageCode) }
    var langMenuOpen by remember { mutableStateOf(false) }
    val s = remember(langCode) { AppI18n.resolve(langCode) }

    val filesOk = remember(resumeTick, shizukuTick) { hasFilesAccess() }
    val notifOk = remember(resumeTick, notifTick) { hasNotifAccess() }
    val shizukuStatus = remember(resumeTick, shizukuTick) { ShizukuHelper.currentStatus() }

    var tab by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var moves by remember { mutableStateOf<List<MoveItem>>(emptyList()) }
    var dupGroups by remember { mutableStateOf<List<DupGroup>>(emptyList()) }
    var watcherOn by remember { mutableStateOf(store.watcherEnabled) }
    var bridgeOn by remember { mutableStateOf(store.bridgeEnabled) }
    var bridgePort by remember { mutableIntStateOf(store.bridgePort) }
    var configText by remember { mutableStateOf(store.ensureConfig()) }

    fun toast(msg: String) {
        scope.launch { snackbar.showSnackbar(msg, duration = SnackbarDuration.Short) }
    }

    Scaffold(
        containerColor = Bg,
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact Desktop-Style Window Header
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Surface1,
                border = BorderStroke(1.dp, Line),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.canopy_logo),
                        contentDescription = "Canopy",
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Text("Canopy", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextMain)
                    Text(BuildConfig.VERSION_NAME, fontSize = 11.sp, color = TextSub)
                    Spacer(Modifier.weight(1f))

                    MiniBadge(
                        text = if (NativeBridge.isLoaded) "Rust" else "UI",
                        active = NativeBridge.isLoaded
                    )
                    if (shizukuStatus == ShizukuStatus.GRANTED) {
                        MiniBadge(text = "Shizuku", active = true)
                    }

                    Box {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Surface2,
                            border = BorderStroke(1.dp, Line),
                            modifier = Modifier.clickable { langMenuOpen = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Language, null, tint = Mint, modifier = Modifier.size(14.dp))
                                Text(s.code.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextMain)
                            }
                        }

                    }
                }
            }

            // Auto-Dismissing Permission Strip
            AnimatedVisibility(visible = !filesOk) {
                PermissionRow(text = s.permFiles, action = s.grant, onClick = requestFilesAccess)
            }
            AnimatedVisibility(visible = !notifOk) {
                PermissionRow(text = s.permNotif, action = s.grant, onClick = requestNotifAccess)
            }
            AnimatedVisibility(visible = shizukuStatus == ShizukuStatus.NEEDS_PERMISSION) {
                PermissionRow(
                    text = s.permShizuku,
                    action = s.grant,
                    onClick = {
                        ShizukuHelper.requestPermissionIfPossible()
                        onShizukuChanged()
                    }
                )
            }

            // Compact Desktop-Style Segmented Navigation
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Surface1,
                border = BorderStroke(1.dp, Line),
                modifier = Modifier.fillMaxWidth()
            ) {
                val labels = listOf(s.tabPlan, s.tabService, s.tabRules, s.tabDupes)
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    labels.forEachIndexed { idx, label ->
                        val selected = tab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) Color(0xFF143D23) else Color.Transparent)
                                .clickable { tab = idx }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) Mint else TextSub,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (busy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = Mint,
                    trackColor = Surface2
                )
            }

            // Content Area
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    0 -> CompactPlanTab(
                        s = s,
                        sourceDir = store.downloadsDir.absolutePath,
                        moves = moves,
                        busy = busy,
                        onPlan = {
                            scope.launch {
                                busy = true
                                val obj = JSONObject(
                                    withContext(Dispatchers.IO) {
                                        NativeBridge.planFiles(
                                            store.downloadsDir.absolutePath,
                                            store.ensureConfig()
                                        )
                                    }
                                )
                                if (obj.optBoolean("ok", false)) {
                                    val arr = obj.optJSONArray("moves")
                                    val list = mutableListOf<MoveItem>()
                                    if (arr != null) {
                                        for (i in 0 until arr.length()) {
                                            val m = arr.getJSONObject(i)
                                            val name = m.optString("src").substringAfterLast('/')
                                            list += MoveItem(
                                                ruleId = m.optString("rule_id"),
                                                name = name,
                                                ext = name.substringAfterLast('.', "").uppercase().take(4).ifBlank { "FILE" },
                                                dest = m.optString("dest").substringAfter(store.downloadsDir.absolutePath + "/")
                                            )
                                        }
                                    }
                                    moves = list
                                    toast(s.plannedCount(list.size))
                                } else {
                                    toast(obj.optString("error", "Error"))
                                }
                                busy = false
                            }
                        },
                        onApply = {
                            scope.launch {
                                busy = true
                                val obj = JSONObject(
                                    withContext(Dispatchers.IO) {
                                        NativeBridge.applyPlan(
                                            store.downloadsDir.absolutePath,
                                            store.ensureConfig(),
                                            store.journalFile.absolutePath
                                        )
                                    }
                                )
                                if (obj.optBoolean("ok", false)) {
                                    moves = emptyList()
                                    toast(s.movedCount(obj.optInt("moved_count", 0)))
                                } else {
                                    toast(obj.optString("error", "Error"))
                                }
                                busy = false
                            }
                        },
                        onUndo = {
                            scope.launch {
                                busy = true
                                val obj = JSONObject(
                                    withContext(Dispatchers.IO) {
                                        NativeBridge.undoLast(store.journalFile.absolutePath)
                                    }
                                )
                                if (obj.optBoolean("ok", false)) {
                                    toast(s.undoneCount(obj.optInt("reverted_count", 0)))
                                } else {
                                    toast(obj.optString("error", "Empty"))
                                }
                                busy = false
                            }
                        }
                    )

                    1 -> CompactServiceTab(
                        s = s,
                        watcherOn = watcherOn,
                        bridgeOn = bridgeOn,
                        bridgePort = bridgePort,
                        shizukuStatus = shizukuStatus,
                        onWatcherToggle = {
                            watcherOn = it
                            setWatcherService(it)
                        },
                        onBridgeToggle = {
                            bridgeOn = it
                            store.bridgeEnabled = it
                            if (watcherOn) {
                                setWatcherService(false)
                                setWatcherService(true)
                            }
                        },
                        onPortSave = { p ->
                            bridgePort = p
                            store.bridgePort = p
                            if (watcherOn) {
                                setWatcherService(false)
                                setWatcherService(true)
                            }
                            toast(s.statusSaved)
                        },
                        onCopy = { url ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Canopy", url))
                            toast(s.statusCopied)
                        },
                        onRequestShizuku = {
                            ShizukuHelper.requestPermissionIfPossible()
                            onShizukuChanged()
                        },
                        onWhitelistBattery = {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    ShizukuHelper.whitelistBatteryOptimization(context.packageName)
                                }
                                toast(if (ok) "Doze whitelist added" else "Failed")
                            }
                        },
                        onImportAndroidData = {
                            scope.launch {
                                busy = true
                                val count = withContext(Dispatchers.IO) {
                                    ShizukuHelper.importFromAndroidData(store.downloadsDir.absolutePath)
                                }
                                busy = false
                                toast(if (count >= 0) "Imported: $count" else "Failed")
                            }
                        }
                    )

                    2 -> CompactRulesTab(
                        s = s,
                        configText = configText,
                        onChange = { configText = it },
                        onSave = {
                            store.saveConfig(configText)
                            toast(s.statusSaved)
                        },
                        onReset = {
                            val def = NativeBridge.defaultConfigToml(store.downloadsDir.absolutePath)
                            configText = def
                            store.saveConfig(def)
                            toast(s.statusReset)
                        }
                    )

                    3 -> CompactDupesTab(
                        s = s,
                        groups = dupGroups,
                        busy = busy,
                        onScan = {
                            scope.launch {
                                busy = true
                                val obj = JSONObject(
                                    withContext(Dispatchers.IO) {
                                        NativeBridge.findDuplicates(store.downloadsDir.absolutePath)
                                    }
                                )
                                if (obj.optBoolean("ok", false)) {
                                    val arr = obj.optJSONArray("groups")
                                    val list = mutableListOf<DupGroup>()
                                    if (arr != null) {
                                        for (i in 0 until arr.length()) {
                                            val g = arr.getJSONObject(i)
                                            val da = g.optJSONArray("duplicates")
                                            val ds = mutableListOf<String>()
                                            if (da != null) {
                                                for (j in 0 until da.length()) {
                                                    ds += da.getString(j).substringAfterLast('/')
                                                }
                                            }
                                            list += DupGroup(
                                                size = g.optLong("size", 0L),
                                                keep = g.optString("keep").substringAfterLast('/'),
                                                duplicates = ds
                                            )
                                        }
                                    }
                                    dupGroups = list
                                    toast(if (list.isEmpty()) s.statusNoDupes else s.groupsCount(list.size))
                                } else {
                                    toast(obj.optString("error", "Error"))
                                }
                                busy = false
                            }
                        }
                    )
                }
            }
        }
    }

    if (langMenuOpen) {
        LanguagePickerDialog(
            currentCode = langCode,
            resolvedCode = s.code,
            autoLabel = s.autoLang,
            searchPlaceholder = s.searchLangPlaceholder,
            onDismiss = { langMenuOpen = false },
            onSelect = { code ->
                langCode = code
                store.languageCode = code
                langMenuOpen = false
            }
        )
    }
}

@Composable
private fun LanguagePickerDialog(
    currentCode: String,
    resolvedCode: String,
    autoLabel: String,
    searchPlaceholder: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            AppI18n.all
        } else {
            AppI18n.all.filter {
                it.nativeName.lowercase().contains(q) ||
                    it.englishName.lowercase().contains(q) ||
                    it.code.lowercase().contains(q)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface1,
        shape = RoundedCornerShape(16.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Language, null, tint = Mint, modifier = Modifier.size(18.dp))
                Text(
                    "${AppI18n.all.size} Languages",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextMain
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(searchPlaceholder, fontSize = 12.sp, color = TextSub) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, null, tint = TextSub, modifier = Modifier.size(16.dp))
                    },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, color = TextMain),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (query.isBlank()) {
                        item {
                            val selected = currentCode == "auto"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) Color(0xFF143D23) else Color.Transparent)
                                    .clickable { onSelect("auto") }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    autoLabel,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) Mint else TextMain
                                )
                                if (selected) {
                                    Icon(Icons.Rounded.Check, null, tint = Mint, modifier = Modifier.size(16.dp))
                                }
                            }
                            HorizontalDivider(color = Line, modifier = Modifier.padding(vertical = 4.dp))
                        }
                    }
                    items(filtered, key = { it.code }) { lang ->
                        val selected = currentCode != "auto" && lang.code == resolvedCode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) Color(0xFF143D23) else Color.Transparent)
                                .clickable { onSelect(lang.code) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    lang.nativeName,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) Mint else TextMain,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (lang.englishName != lang.nativeName) {
                                    Text(
                                        lang.englishName,
                                        fontSize = 11.sp,
                                        color = TextSub,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                lang.code.uppercase(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Mint else TextSub,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK", color = Mint, fontSize = 12.sp)
            }
        }
    )
}

@Composable
private fun MiniBadge(text: String, active: Boolean) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (active) Color(0xFF143D23) else AmberBg,
        border = BorderStroke(1.dp, if (active) Green.copy(alpha = 0.5f) else Amber.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (active) Mint else Amber)
            )
            Text(text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (active) Mint else Amber)
        }
    }
}

@Composable
private fun PermissionRow(text: String, action: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = AmberBg,
        border = BorderStroke(1.dp, Amber.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Security, null, tint = Amber, modifier = Modifier.size(16.dp))
                Text(text, fontSize = 12.sp, color = Color(0xFFFEF3C7), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text(action, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Amber)
            }
        }
    }
}

@Composable
private fun CompactPlanTab(
    s: UiStrings,
    sourceDir: String,
    moves: List<MoveItem>,
    busy: Boolean,
    onPlan: () -> Unit,
    onApply: () -> Unit,
    onUndo: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Toolbar
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Surface1,
            border = BorderStroke(1.dp, Line),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = onPlan,
                    enabled = !busy,
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.weight(1f).height(38.dp)
                ) {
                    Text(s.plan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onApply,
                    enabled = !busy,
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.weight(1f).height(38.dp)
                ) {
                    Text(s.apply, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onUndo,
                    enabled = !busy,
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, Line),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Icon(Icons.Rounded.Undo, null, tint = Mint, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Compact Path / Count Bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(sourceDir, fontSize = 11.sp, color = TextSub, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text(s.plannedCount(moves.size), fontSize = 11.sp, color = Mint, fontWeight = FontWeight.SemiBold)
        }

        if (moves.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Surface1,
                border = BorderStroke(1.dp, Line),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(s.statusNoMoves, fontSize = 13.sp, color = TextSub)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(moves) { mv ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Surface1,
                        border = BorderStroke(1.dp, Line),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF143D23),
                                modifier = Modifier.widthIn(min = 38.dp)
                            ) {
                                Text(
                                    mv.ext,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Mint,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(mv.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(mv.dest, fontSize = 11.sp, color = Mint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(mv.ruleId, fontSize = 10.sp, color = TextSub)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactServiceTab(
    s: UiStrings,
    watcherOn: Boolean,
    bridgeOn: Boolean,
    bridgePort: Int,
    shizukuStatus: ShizukuStatus,
    onWatcherToggle: (Boolean) -> Unit,
    onBridgeToggle: (Boolean) -> Unit,
    onPortSave: (Int) -> Unit,
    onCopy: (String) -> Unit,
    onRequestShizuku: () -> Unit,
    onWhitelistBattery: () -> Unit,
    onImportAndroidData: () -> Unit
) {
    val endpoint = "http://127.0.0.1:$bridgePort/organize"
    var portDraft by remember(bridgePort) { mutableStateOf(bridgePort.toString()) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Surface1,
                border = BorderStroke(1.dp, Line),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SwitchRow(label = s.watcher, checked = watcherOn, onCheckedChange = onWatcherToggle)
                    HorizontalDivider(color = Line)
                    SwitchRow(label = s.bridge, checked = bridgeOn, onCheckedChange = onBridgeToggle)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Bg)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(endpoint, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Mint, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onCopy(endpoint) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.ContentCopy, s.copy, tint = Mint, modifier = Modifier.size(16.dp))
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = portDraft,
                            onValueChange = { portDraft = it.filter(Char::isDigit).take(5) },
                            label = { Text(s.port, fontSize = 11.sp) },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                val parsed = portDraft.toIntOrNull()?.coerceIn(1024, 65535) ?: 19742
                                portDraft = parsed.toString()
                                onPortSave(parsed)
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(s.save, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Surface1,
                border = BorderStroke(1.dp, Line),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AdminPanelSettings, null, tint = if (shizukuStatus == ShizukuStatus.GRANTED) Mint else TextSub, modifier = Modifier.size(18.dp))
                            Text(s.shizuku, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                        when (shizukuStatus) {
                            ShizukuStatus.GRANTED -> MiniBadge(
                                text = "UID ${ShizukuHelper.uid() ?: 0}",
                                active = true
                            )
                            ShizukuStatus.NEEDS_PERMISSION -> TextButton(
                                onClick = onRequestShizuku,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(s.grant, fontSize = 12.sp, color = Amber)
                            }
                            ShizukuStatus.UNAVAILABLE -> MiniBadge(text = s.off, active = false)
                        }
                    }

                    if (shizukuStatus == ShizukuStatus.GRANTED) {
                        HorizontalDivider(color = Line)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onWhitelistBattery,
                                shape = RoundedCornerShape(9.dp),
                                border = BorderStroke(1.dp, Line),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(36.dp)
                            ) {
                                Text("Doze", fontSize = 11.sp, color = Mint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(
                                onClick = onImportAndroidData,
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1.4f).height(36.dp)
                            ) {
                                Text("Android/data -> Download", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontWeight = FontWeight.Medium, fontSize = 13.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CompactRulesTab(
    s: UiStrings,
    configText: String,
    onChange: (String) -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = configText,
            onValueChange = onChange,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            textStyle = LocalTextStyle.current.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 16.sp
            ),
            label = { Text("config.toml", fontSize = 11.sp) }
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onReset,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Line),
                modifier = Modifier.height(40.dp)
            ) {
                Text(s.reset, fontSize = 12.sp)
            }
            Button(
                onClick = onSave,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(40.dp)
            ) {
                Text(s.save, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun CompactDupesTab(
    s: UiStrings,
    groups: List<DupGroup>,
    busy: Boolean,
    onScan: () -> Unit
) {
    val reclaimable = remember(groups) { groups.sumOf { it.size * it.duplicates.size.toLong() } }
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Surface1,
            border = BorderStroke(1.dp, Line),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(formatBytesCompact(reclaimable), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Mint)
                    Text(s.groupsCount(groups.size), fontSize = 11.sp, color = TextSub)
                }
                Button(onClick = onScan, enabled = !busy, shape = RoundedCornerShape(9.dp), modifier = Modifier.height(36.dp)) {
                    Text(s.scan, fontSize = 12.sp)
                }
            }
        }

        if (groups.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Surface1,
                border = BorderStroke(1.dp, Line),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(s.statusNoDupes, fontSize = 13.sp, color = TextSub)
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(groups) { g ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Surface1,
                        border = BorderStroke(1.dp, Line),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${s.keep}: ${g.keep}", fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text(formatBytesCompact(g.size), fontSize = 11.sp, color = Mint)
                            }
                            g.duplicates.forEach { d ->
                                Text("• $d", fontSize = 11.sp, color = TextSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytesCompact(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format("%.2f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}
