param([string]$ChromeExtId = "")
$ErrorActionPreference = "Stop"

$SrcDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$DstDir = Join-Path $env:LOCALAPPDATA "Canopy"
$ExtDst = Join-Path $DstDir "extensions"

New-Item -ItemType Directory -Force -Path $DstDir, $ExtDst | Out-Null

foreach ($exe in @("organizer-gui.exe", "organizer-daemon.exe", "organizer-cli.exe")) {
  $p = Join-Path $SrcDir $exe
  if (Test-Path $p) { Copy-Item $p (Join-Path $DstDir $exe) -Force }
}

$iconSource = Join-Path $SrcDir "canopy.ico"
if (Test-Path $iconSource) {
  Copy-Item $iconSource (Join-Path $DstDir "canopy.ico") -Force
}

foreach ($ext in @("extension", "extension-firefox")) {
  $p = Join-Path $SrcDir $ext
  if (Test-Path $p) {
    $target = Join-Path $ExtDst $ext
    if (Test-Path $target) { Remove-Item $target -Recurse -Force }
    Copy-Item $p $target -Recurse -Force
  }
}

$browserScript = Join-Path $SrcDir "install-browsers.ps1"
if (Test-Path $browserScript) {
  & $browserScript -DaemonExe (Join-Path $DstDir "organizer-daemon.exe") -ChromeExtId $ChromeExtId
}

$WshShell = New-Object -ComObject WScript.Shell
$startupLink = Join-Path ([Environment]::GetFolderPath("Startup")) "Canopy Daemon.lnk"
$sc = $WshShell.CreateShortcut($startupLink)
$sc.TargetPath = Join-Path $DstDir "organizer-daemon.exe"
$sc.Arguments = "--watch"
$sc.WorkingDirectory = $DstDir
$sc.Save()

$desktopLink = Join-Path ([Environment]::GetFolderPath("Desktop")) "Canopy.lnk"
$sc2 = $WshShell.CreateShortcut($desktopLink)
$sc2.TargetPath = Join-Path $DstDir "organizer-gui.exe"
$sc2.WorkingDirectory = $DstDir
if (Test-Path (Join-Path $DstDir "canopy.ico")) {
  $sc2.IconLocation = (Join-Path $DstDir "canopy.ico")
}
$sc2.Save()

Write-Host "Canopy Windows kurulumu tamamlandi: $DstDir"
