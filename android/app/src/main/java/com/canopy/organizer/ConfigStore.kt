package com.canopy.organizer

import android.content.Context
import android.os.Environment
import java.io.File

class ConfigStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("canopy_prefs", Context.MODE_PRIVATE)

    val configFile: File
        get() = File(context.filesDir, "config.toml")

    val journalFile: File
        get() = File(context.filesDir, "journal.json")

    val downloadsDir: File
        get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    var watcherEnabled: Boolean
        get() = prefs.getBoolean("watcher_enabled", false)
        set(value) = prefs.edit().putBoolean("watcher_enabled", value).apply()

    var bridgeEnabled: Boolean
        get() = prefs.getBoolean("bridge_enabled", true)
        set(value) = prefs.edit().putBoolean("bridge_enabled", value).apply()

    var bridgePort: Int
        get() = prefs.getInt("bridge_port", DEFAULT_BRIDGE_PORT)
        set(value) = prefs.edit().putInt("bridge_port", value.coerceIn(1024, 65535)).apply()

    var languageCode: String
        get() = prefs.getString("language_code", "auto") ?: "auto"
        set(value) = prefs.edit().putString("language_code", value).apply()

    fun ensureConfig(): String {
        if (!configFile.exists()) {
            val defaultToml = NativeBridge.defaultConfigToml(downloadsDir.absolutePath)
            configFile.writeText(defaultToml)
        }
        return configFile.readText()
    }

    fun saveConfig(toml: String) {
        configFile.writeText(toml)
    }

    companion object {
        const val DEFAULT_BRIDGE_PORT = 19742

        fun fallbackDefaultToml(downloadsDir: String): String = """
            locale = "auto"
            source_dir = "$downloadsDir"
            extra_dirs = []
            ignore_patterns = []
            notify_on_move = true
            stability_wait_secs = 3

            [extension]
            enabled = true
            auto_move_on_complete = true
            skip_domains = []

            [[rules]]
            id = "android_packages"
            priority = 75
            extensions = ["apk", "apks", "xapk", "aab"]
            target_dir = "$downloadsDir/Packages/APK"

            [[rules]]
            id = "github_releases"
            priority = 80
            domains = ["github.com", "githubusercontent.com"]
            target_dir = "$downloadsDir/GitHub"

            [[rules]]
            id = "archives"
            priority = 60
            extensions = ["zip", "tar", "gz", "7z", "rar"]
            target_dir = "$downloadsDir/Archives"

            [[rules]]
            id = "documents"
            priority = 50
            extensions = ["pdf", "docx", "xlsx", "pptx", "txt", "csv"]
            target_dir = "$downloadsDir/Documents"

            [[rules]]
            id = "images"
            priority = 45
            extensions = ["png", "jpg", "jpeg", "webp", "svg"]
            target_dir = "$downloadsDir/Images"

            [[rules]]
            id = "media"
            priority = 40
            extensions = ["mp3", "wav", "flac", "ogg", "mp4", "mkv", "webm", "avi"]
            target_dir = "$downloadsDir/Media"
        """.trimIndent()
    }
}
