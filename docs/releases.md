# Releases & CI/CD

Releases are automated via `.github/workflows/release.yml`. Pushing any Git tag matching `v*` triggers builds across all supported platforms and publishes versioned artifacts to the corresponding GitHub Release.

## Release Workflow

```bash
git tag v1.0.2
git push origin v1.0.2
```

All artifact filenames derive `<tag>` dynamically from `GITHUB_REF_NAME`.

## Published Artifacts

| Job | Runner | Artifacts |
| --- | --- | --- |
| `linux-bundle` | `ubuntu-latest` | `Canopy-linux-x86_64-<tag>.AppImage`, `Canopy-linux-x86_64-<tag>.tar.gz` |
| `linux-arm64-bundle` | `ubuntu-24.04-arm` | `Canopy-linux-aarch64-<tag>.AppImage`, `Canopy-linux-aarch64-<tag>.tar.gz` |
| `linux-arm32-bundle` | `ubuntu-latest` | `Canopy-linux-armv7-<tag>.tar.gz` |
| `windows-bundle` | `windows-latest` | `Canopy-windows-x64-<tag>.zip` |
| `android-bundle` | `ubuntu-latest` | `Canopy-android-arm64-<tag>.apk`, `Canopy-android-arm32-<tag>.apk` |
| `extensions-bundle` | `ubuntu-latest` | `canopy-chromium-<tag>.zip`, `canopy-firefox-<tag>.xpi`, `canopy-android-chromium-<tag>.zip`, `canopy-android-firefox-<tag>.xpi` |

## Automatic APK Signing

Private signing credentials are never committed to the repository. Configure the following GitHub Actions repository secrets:

- `ANDROID_SIGN_KEY_B64` — Base64-encoded PKCS#8 DER private key (`canopy-key.pk8`)
- `ANDROID_SIGN_CERT_B64` — Base64-encoded X.509 certificate (`canopy-cert.pem`)

When both secrets are configured, `android-bundle` signs both `arm64` and `arm32` APKs with APK Signature Scheme v2 and v3 and verifies them before upload.
