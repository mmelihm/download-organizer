package com.canopy.organizer

import android.util.Log

/**
 * Bridge to the Rust core compiled as liborganizer_jni.so (arm64-v8a / armeabi-v7a).
 */
object NativeBridge {
    private const val TAG = "CanopyNative"

    val isLoaded: Boolean = try {
        System.loadLibrary("organizer_jni")
        true
    } catch (e: UnsatisfiedLinkError) {
        Log.w(TAG, "liborganizer_jni.so not loaded; build native libs via scripts/build-arm64.sh", e)
        false
    }

    private external fun nativeVersion(): String
    private external fun nativeDefaultConfigToml(downloadsDir: String): String
    private external fun nativePlanFiles(sourceDir: String, configToml: String): String
    private external fun nativeApplyPlan(
        sourceDir: String,
        configToml: String,
        journalPath: String
    ): String
    private external fun nativeOrganizeSingleFile(
        filePath: String,
        domain: String?,
        sourceUrl: String?,
        configToml: String,
        journalPath: String
    ): String
    private external fun nativeUndoLast(journalPath: String): String
    private external fun nativeFindDuplicates(dir: String): String

    fun version(): String = if (isLoaded) nativeVersion() else "fallback"

    fun defaultConfigToml(downloadsDir: String): String =
        if (isLoaded) nativeDefaultConfigToml(downloadsDir) else ConfigStore.fallbackDefaultToml(downloadsDir)

    fun planFiles(sourceDir: String, configToml: String): String =
        if (isLoaded) nativePlanFiles(sourceDir, configToml)
        else """{"ok":false,"moves":[],"skipped":[],"error":"Rust native library (liborganizer_jni.so) is not bundled"}"""

    fun applyPlan(sourceDir: String, configToml: String, journalPath: String): String =
        if (isLoaded) nativeApplyPlan(sourceDir, configToml, journalPath)
        else """{"ok":false,"moved_count":0,"moves":[],"error":"Rust native library (liborganizer_jni.so) is not bundled"}"""

    fun organizeSingleFile(
        filePath: String,
        domain: String?,
        sourceUrl: String?,
        configToml: String,
        journalPath: String
    ): String = if (isLoaded) {
        nativeOrganizeSingleFile(filePath, domain, sourceUrl, configToml, journalPath)
    } else {
        """{"ok":false,"moved":false,"error":"Rust native library (liborganizer_jni.so) is not bundled"}"""
    }

    fun undoLast(journalPath: String): String =
        if (isLoaded) nativeUndoLast(journalPath)
        else """{"ok":false,"reverted_count":0,"error":"Rust native library (liborganizer_jni.so) is not bundled"}"""

    fun findDuplicates(dir: String): String =
        if (isLoaded) nativeFindDuplicates(dir)
        else """{"ok":false,"groups":[],"error":"Rust native library (liborganizer_jni.so) is not bundled"}"""
}
