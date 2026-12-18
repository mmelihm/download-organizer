# Canopy — ARM64 & Android Port Kılavuzu

Bu güncelleme ile **Canopy**, masaüstü `x86_64` desteğine ek olarak **Linux ARM64 (`aarch64`)**, **yerel Android uygulaması (`arm64-v8a` / `armeabi-v7a`)** ve **Android tarayıcı eklentileri** için portlanmıştır.

## 1. Linux ARM64 (`aarch64`)

### Derleme
```bash
./scripts/build-arm64.sh linux-arm64
```
AppImage oluşturmak için:
```bash
ARCH=aarch64 ./scripts/build-appimage.sh
```

### Yerel HTTP Köprüsü (`organizer-daemon`)
Masaüstü `nativeMessaging` desteklemeyen tarayıcılar veya Termux/ARM64 ortamları için daemon artık localhost HTTP köprüsü modunu destekler:
```bash
organizer-daemon --bridge --port 19742
```
- `GET http://127.0.0.1:19742/status`
- `GET http://127.0.0.1:19742/rules`
- `POST http://127.0.0.1:19742/organize`

## 2. Android Uygulaması (`android/` + `crates/android-ffi`)

Rust çekirdeği (`organizer-core`), `crates/android-ffi` üzerinden JNI kütüphanesi (`liborganizer_jni.so`) olarak derlenir ve Kotlin + Jetpack Compose (Material 3) Android uygulaması tarafından doğrudan kullanılır.

### Gereksinimler
- Rust + `cargo-ndk`
- Android SDK & NDK (API 34, minSdk 26)
- JDK 17 & Gradle

### Derleme Adımları
```bash
# 1) Rust JNI kütüphanelerini derle (arm64-v8a + armeabi-v7a)
./scripts/build-arm64.sh android-libs

# 2) Android APK oluştur
cd android
gradle assembleDebug
```

Çıktı APK: `android/app/build/outputs/apk/debug/app-debug.apk`

### Android Uygulama Özellikleri
- **Plan / Uygula / Geri Al**: `journal.json` ile tam geri alma desteği
- **Arka Plan İzleyici**: `DownloadWatcherService` ile `Download/` klasörünü izler
- **Yerel Tarayıcı Köprüsü**: Sadece `127.0.0.1:19742` üzerinde çalışan HTTP köprüsü
- **config.toml Düzenleyici**: Kuralları uygulama içinden düzenleme
- **BLAKE3 Kopya Tarayıcı**: Aynı içeriğe sahip yinelenen dosyaları tespit etme
- **Paylaşım Menüsü (`SEND`)**: Herhangi bir dosyayı Canopy'ye paylaşarak anında düzenleme

## 3. Android Tarayıcı Eklentileri

Android tarayıcıları masaüstü `nativeMessaging` (stdio host) protokolünü desteklemediği için iki ayrı Android eklenti paketi eklendi:

| Klasör | Hedef Tarayıcılar | Çalışma Şekli |
| --- | --- | --- |
| `extension-android-firefox/` | Firefox for Android, Fenix, Iceraven, Mull, Fennec | `downloads.onChanged` → `http://127.0.0.1:19742/organize` |
| `extension-android-chromium/` | Kiwi, Lemur, Quetta ve eklenti destekli Chromium Android tarayıcıları | Hem tarayıcı içi kural yönlendirme (`onDeterminingFilename`, `.apk` dahil) hem `127.0.0.1:19742/organize` köprüsü |

### Eklenti Paketlerini Oluşturma
```bash
./scripts/build-arm64.sh extensions
```
Çıktılar:
- `dist/canopy-android-firefox.xpi`
- `dist/canopy-android-chromium.zip`
