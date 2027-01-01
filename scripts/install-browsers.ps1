param([string]$DaemonExe = "$env:LOCALAPPDATA\Canopy\organizer-daemon.exe", [string]$ChromeExtId = "")
$ErrorActionPreference = "Stop"
if (!(Test-Path $DaemonExe)) { throw "organizer-daemon.exe not found at $DaemonExe" }
$HostDir = Join-Path (Split-Path $DaemonExe) "NativeMessaging"
New-Item -ItemType Directory -Force -Path $HostDir | Out-Null
$Keys = @("HKCU:\Software\Google\Chrome\NativeMessagingHosts\canopy_organizer","HKCU:\Software\Microsoft\Edge\NativeMessagingHosts\canopy_organizer","HKCU:\Software\BraveSoftware\Brave-Browser\NativeMessagingHosts\canopy_organizer","HKCU:\Software\Vivaldi\NativeMessagingHosts\canopy_organizer","HKCU:\Software\Opera Software\Opera Stable\NativeMessagingHosts\canopy_organizer")
if ($ChromeExtId) {
  $ChromeManifest = Join-Path $HostDir "canopy_organizer_chrome.json"
  @{ name="canopy_organizer"; description="Canopy Native Host"; path=$DaemonExe; type="stdio"; allowed_origins=@("chrome-extension://$ChromeExtId/") } | ConvertTo-Json -Depth 3 | Set-Content -Encoding UTF8 $ChromeManifest
  foreach ($k in $Keys) { New-Item -Path $k -Force | Out-Null; Set-ItemProperty -Path $k -Name "(default)" -Value $ChromeManifest }
} else {
  Write-Warning "Chromium native host not registered. Set CANOPY_CHROME_EXT_ID or pass -ChromeExtId."
}
$FfManifest = Join-Path $HostDir "canopy_organizer_firefox.json"
@{ name="canopy_organizer"; description="Canopy Native Host"; path=$DaemonExe; type="stdio"; allowed_extensions=@("canopy-organizer@local") } | ConvertTo-Json -Depth 3 | Set-Content -Encoding UTF8 $FfManifest
$FfKey = "HKCU:\Software\Mozilla\NativeMessagingHosts\canopy_organizer"
New-Item -Path $FfKey -Force | Out-Null; Set-ItemProperty -Path $FfKey -Name "(default)" -Value $FfManifest
Write-Host "Firefox Native Messaging host registered."
