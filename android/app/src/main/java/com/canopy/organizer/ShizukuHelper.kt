package com.canopy.organizer

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader
import java.lang.reflect.Method

enum class ShizukuStatus {
    UNAVAILABLE,
    NEEDS_PERMISSION,
    GRANTED
}

data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
)

object ShizukuHelper {
    const val REQUEST_CODE = 10942

    private val newProcessMethod: Method? by lazy {
        try {
            Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }
        } catch (_: Throwable) {
            null
        }
    }

    fun currentStatus(): ShizukuStatus {
        return try {
            if (!Shizuku.pingBinder()) {
                ShizukuStatus.UNAVAILABLE
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuStatus.GRANTED
            } else {
                ShizukuStatus.NEEDS_PERMISSION
            }
        } catch (_: Throwable) {
            ShizukuStatus.UNAVAILABLE
        }
    }

    fun requestPermissionIfPossible(): Boolean {
        return try {
            if (!Shizuku.pingBinder()) return false
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) return true
            Shizuku.requestPermission(REQUEST_CODE)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun uid(): Int? {
        return try {
            if (currentStatus() == ShizukuStatus.GRANTED) Shizuku.getUid() else null
        } catch (_: Throwable) {
            null
        }
    }

    fun runShell(command: String): ShellResult {
        if (currentStatus() != ShizukuStatus.GRANTED) {
            return ShellResult(-1, "", "Shizuku not granted")
        }
        val method = newProcessMethod ?: return ShellResult(-1, "", "Shizuku process API unavailable")
        return try {
            val proc = method.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            val out = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readText() }
            val err = BufferedReader(InputStreamReader(proc.errorStream)).use { it.readText() }
            val code = proc.waitFor()
            ShellResult(code, out.trim(), err.trim())
        } catch (t: Throwable) {
            ShellResult(-1, "", t.message ?: "Shell error")
        }
    }

    /** Instantly grants MANAGE_EXTERNAL_STORAGE without opening system settings. */
    fun grantAllFilesAccess(packageName: String): Boolean {
        if (currentStatus() != ShizukuStatus.GRANTED) return false
        val safePkg = packageName.replace(Regex("[^a-zA-Z0-9._]"), "")
        return runShell("appops set $safePkg MANAGE_EXTERNAL_STORAGE allow").exitCode == 0
    }

    /** Grants POST_NOTIFICATIONS silently on Android 13+. */
    fun grantPostNotifications(packageName: String): Boolean {
        if (currentStatus() != ShizukuStatus.GRANTED) return false
        val safePkg = packageName.replace(Regex("[^a-zA-Z0-9._]"), "")
        return runShell("pm grant $safePkg android.permission.POST_NOTIFICATIONS").exitCode == 0
    }

    /** Adds Canopy to Android Doze whitelist so the background watcher stays alive. */
    fun whitelistBatteryOptimization(packageName: String): Boolean {
        if (currentStatus() != ShizukuStatus.GRANTED) return false
        val safePkg = packageName.replace(Regex("[^a-zA-Z0-9._]"), "")
        return runShell("dumpsys deviceidle whitelist +$safePkg").exitCode == 0
    }

    /**
     * Moves completed files from restricted /sdcard/Android/data/*/files/Download
     * directories into the shared Download folder (skipping temporary/partial files
     * and never overwriting existing files). Returns the number of moved files.
     */
    fun importFromAndroidData(targetDownloadDir: String): Int {
        if (currentStatus() != ShizukuStatus.GRANTED) return -1
        val safeTarget = targetDownloadDir.replace("'", "'\\''")
        val script = """
            count=0
            mkdir -p '$safeTarget'
            for dir in /sdcard/Android/data/*/files/Download /sdcard/Android/data/*/files/Downloads; do
              [ -d "${'$'}dir" ] || continue
              for f in "${'$'}dir"/*; do
                [ -f "${'$'}f" ] || continue
                base="${'$'}(basename "${'$'}f")"
                case "${'$'}base" in
                  *.part|*.crdownload|*.tmp|*.download|.*) continue ;;
                esac
                dest='$safeTarget/'"${'$'}base"
                if [ ! -e "${'$'}dest" ]; then
                  if mv -n "${'$'}f" "${'$'}dest" 2>/dev/null; then
                    count=${'$'}((count + 1))
                  fi
                fi
              done
            done
            echo "${'$'}count"
        """.trimIndent()
        val res = runShell(script)
        return if (res.exitCode == 0) {
            res.stdout.lines().lastOrNull()?.trim()?.toIntOrNull() ?: 0
        } else {
            -1
        }
    }
}
