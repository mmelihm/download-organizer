package com.canopy.organizer

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

enum class ShizukuStatus {
    UNAVAILABLE,
    NEEDS_PERMISSION,
    GRANTED
}

object ShizukuHelper {
    const val REQUEST_CODE = 10942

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
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                Shizuku.requestPermission(REQUEST_CODE)
            } else {
                Shizuku.requestPermission(REQUEST_CODE)
            }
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
}
