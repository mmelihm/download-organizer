$ErrorActionPreference = "Stop"

$Repo = "mmelihm/download-organizer"

if (-not [Environment]::Is64BitOperatingSystem) {
  throw "Unsupported architecture: only 64-bit Windows (x64) builds are currently published."
}

$Tag = $env:CANOPY_VERSION
if ([string]::IsNullOrWhiteSpace($Tag)) {
  Write-Host "Fetching latest release version..."
  $release = Invoke-RestMethod -Uri "https://api.github.com/repos/$Repo/releases/latest" -Headers @{ "User-Agent" = "Canopy-Installer" }
  $Tag = $release.tag_name
}

if ([string]::IsNullOrWhiteSpace($Tag)) {
  throw "Could not resolve latest release tag from GitHub."
}

$Asset = "Canopy-windows-x64-$Tag.zip"
$Url = "https://github.com/$Repo/releases/download/$Tag/$Asset"
$TmpDir = Join-Path ([System.IO.Path]::GetTempPath()) ("canopy-install-" + [System.Guid]::NewGuid().ToString("N"))

New-Item -ItemType Directory -Force -Path $TmpDir | Out-Null

try {
  $ZipPath = Join-Path $TmpDir $Asset
  Write-Host "Downloading $Asset..."
  Invoke-WebRequest -Uri $Url -OutFile $ZipPath -UseBasicParsing

  $ExtractDir = Join-Path $TmpDir "extracted"
  Write-Host "Extracting $Asset..."
  Expand-Archive -Path $ZipPath -DestinationPath $ExtractDir -Force

  $Installer = Get-ChildItem -Path $ExtractDir -Filter "install-canopy.ps1" -Recurse | Select-Object -First 1
  if (-not $Installer) {
    throw "install-canopy.ps1 not found inside $Asset."
  }

  $ChromeExtId = $env:CANOPY_CHROME_EXT_ID
  if ([string]::IsNullOrWhiteSpace($ChromeExtId)) {
    & $Installer.FullName
  } else {
    & $Installer.FullName -ChromeExtId $ChromeExtId
  }

  $InstallDir = Join-Path $env:LOCALAPPDATA "Canopy"
  if ($env:PATH -notlike "*$InstallDir*") {
    Write-Host ""
    Write-Host "Note: Add $InstallDir to your PATH to run 'organizer-cli' and 'organizer-gui' directly."
  }
}
finally {
  if (Test-Path $TmpDir) {
    Remove-Item -Path $TmpDir -Recurse -Force -ErrorAction SilentlyContinue
  }
}
