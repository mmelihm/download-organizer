# Releases & CI/CD

Releases are automated via `.github/workflows/release.yml`. Pushing any Git tag matching `v*` triggers builds across all supported platforms and publishes the resulting artifacts to the corresponding GitHub Release.

## Release Workflow

```bash
git tag v1.0.2
git push origin v1.0.2
```

Artifact versions for Android APKs are derived dynamically from `GITHUB_REF_NAME`.

## Published Artifacts

| Job | Runner | Artifacts |
| --- | --- | --- |
| `linux-bundle` | `ubuntu-latest` | `Canopy-x86_64.AppImage`, `Canopy-linux-x64.tar.gz` |
| `linux-arm64-bundle` | `ubuntu-24.04-arm` | `Canopy-aarch64.AppImage`, `Canopy-linux-arm64.tar.gz` |
| `linux-arm32-bundle` | `ubuntu-latest` | `Canopy-linux-arm32.tar.gz` |
| `windows-bundle` | `windows-latest` | `Canopy-windows-x64.zip` |
| `android-bundle` | `ubuntu-latest` | `Canopy-android-arm64-<tag>.apk`, `Canopy-android-arm32-<tag>.apk`, `canopy-android-firefox.xpi`, `canopy-android-chromium.zip` |

## Signing Android APKs

Release APKs built by CI are unsigned. Sign with `apksigner` using v2 and v3 schemes (`minSdk = 26`):

```bash
apksigner sign \
  --key canopy-key.pk8 \
  --cert canopy-cert.pem \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out Canopy-android-arm64-signed.apk \
  Canopy-android-arm64-v1.0.2.apk
```
