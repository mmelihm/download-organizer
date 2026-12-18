# Android Application

The Android client wraps `organizer-core` via JNI (`liborganizer_jni.so`) and provides a compact, Material Design 3 interface built with Kotlin and Jetpack Compose.

## Interface

| Tab | Function |
| --- | --- |
| `Plan` | Preview planned moves, apply rules, and undo the last journal batch |
| `Service` | Toggle background watcher, localhost HTTP bridge (`127.0.0.1:19742`), port, and Shizuku status |
| `Rules` | Edit, save, or reset `config.toml` directly on device |
| `Duplicates` | Scan for identical content with BLAKE3 and inspect reclaimable space |

## Permissions

- **`MANAGE_EXTERNAL_STORAGE`:** Required on Android 11+ to organize files in `Download/`.
- **`POST_NOTIFICATIONS`:** Optional on Android 13+ for foreground service and move notifications.
- **Shizuku (`moe.shizuku.manager.permission.API_V23`):** Automatically requested at startup when the Shizuku binder is running. When granted, Canopy silently grants storage/notification permissions, adds itself to the Doze battery whitelist, and can pull completed files from restricted `Android/data/*/files/Download` folders into `Download/`.

Permission banners monitor `ON_RESUME` and listener callbacks and disappear automatically once granted.

## Local HTTP Bridge

Android browsers do not support desktop Native Messaging (`stdio`). Instead, Canopy exposes a loopback-only HTTP server:

- `GET http://127.0.0.1:19742/status` — Service health and native library state
- `POST http://127.0.0.1:19742/organize` — Organize a single file with optional `domain` and `source_url`

Network security configuration restricts cleartext traffic strictly to `127.0.0.1` and `localhost`.

## Browser Extensions

| Package | Target Browsers | Behavior |
| --- | --- | --- |
| `extension-android-firefox/` | Firefox, Fenix, Iceraven, Mull, Fennec | Forwards completed downloads to `http://127.0.0.1:19742/organize` |
| `extension-android-chromium/` | Kiwi, Lemur, Quetta | Performs in-browser subfolder routing (`onDeterminingFilename`, including `.apk`) and forwards completed downloads to the bridge |

## Localization

The Android UI loads all 99 locale JSON files shared with desktop (`android/app/src/main/assets/locales/`), with native Android-specific overrides for 19 core languages (`AppI18n.kt`), automatic system locale detection, and a searchable in-app language picker.
