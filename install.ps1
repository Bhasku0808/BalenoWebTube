$ErrorActionPreference = "SilentlyContinue"
$workDir = "$env:USERPROFILE\Downloads\BalenoSetup"
New-Item -ItemType Directory -Force -Path $workDir | Out-Null

$adb = "adb"
if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    $adbLocal = "$workDir\platform-tools\adb.exe"
    if (-not (Test-Path $adbLocal)) {
        Write-Host "1. ADB download ho raha hai..." -ForegroundColor Cyan
        $zip = "$workDir\platform-tools.zip"
        Invoke-WebRequest -Uri "https://dl.google.com/android/repository/platform-tools-latest-windows.zip" -OutFile $zip
        Expand-Archive -Path $zip -DestinationPath $workDir -Force
        Remove-Item $zip -Force
    }
    $adb = $adbLocal
}

Write-Host "2. Phone check ho raha hai..." -ForegroundColor Cyan
& $adb start-server | Out-Null
$dev = & $adb devices | Select-String "\tdevice$"
if (-not $dev) {
    Write-Host "ERROR: Phone detect nahi hua! USB Debugging ON karke phone par 'Allow' dabao." -ForegroundColor Red
    return
}

function Get-LatestApk($repo, $outFile) {
    try {
        $rel = Invoke-RestMethod "https://api.github.com/repos/$repo/releases/latest" -Headers @{"User-Agent"="PowerShell"}
        $apk = $rel.assets | Where-Object { $_.name -like "*.apk" } | Select-Object -First 1
        if ($apk) {
            Invoke-WebRequest -Uri $apk.browser_download_url -OutFile $outFile
            return $true
        }
    } catch {}
    return $false
}

Write-Host "3. BalenoWebTube, Shizuku aur KingInstaller download ho rahe hain..." -ForegroundColor Cyan
$balenoApk  = "$workDir\BalenoWebTube.apk"
$shizukuApk = "$workDir\Shizuku.apk"
$kingApk    = "$workDir\KingInstaller.apk"

if (-not (Get-LatestApk "Bhasku0808/BalenoWebTube" $balenoApk)) {
    $localApk = Get-ChildItem "$env:USERPROFILE\Downloads\*Baleno*.apk" | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if ($localApk) { Copy-Item $localApk.FullName $balenoApk -Force }
}
if (-not (Test-Path $balenoApk)) {
    Write-Host "ERROR: BalenoWebTube.apk nahi mila!" -ForegroundColor Red
    return
}

Get-LatestApk "RikkaApps/Shizuku" $shizukuApk | Out-Null
Get-LatestApk "fcaronte/KingInstaller" $kingApk | Out-Null

Write-Host "4. Apps install ho rahe hain..." -ForegroundColor Cyan
if (Test-Path $shizukuApk) {
    & $adb push $shizukuApk /sdcard/Download/Shizuku.apk | Out-Null
    & $adb install -r $shizukuApk | Out-Null
}
if (Test-Path $kingApk) {
    & $adb push $kingApk /sdcard/Download/KingInstaller.apk | Out-Null
    & $adb install -r $kingApk | Out-Null
}

& $adb push $balenoApk /sdcard/Download/BalenoWebTube.apk | Out-Null
& $adb uninstall com.baleno.webtube | Out-Null
& $adb push $balenoApk /data/local/tmp/BalenoWebTube.apk | Out-Null
& $adb shell pm install -i "com.android.vending" -r /data/local/tmp/BalenoWebTube.apk
& $adb shell rm /data/local/tmp/BalenoWebTube.apk

Write-Host "5. Shizuku start ho raha hai..." -ForegroundColor Cyan
& $adb shell 'p=$(pm path moe.shizuku.privileged.api | head -n1); p=${p#package:}; lib=$(ls $(dirname "$p")/lib/*/libshizuku.so 2>/dev/null | head -n1); if [ -n "$lib" ]; then "$lib"; else sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh; fi'

Write-Host "6. Saari permissions grant ho rahi hain..." -ForegroundColor Cyan
$pkgs = @("com.baleno.webtube", "com.example.kinginstaller", "moe.shizuku.privileged.api")
foreach ($pkg in $pkgs) {
    & $adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS
    & $adb shell dumpsys deviceidle whitelist +$pkg
    & $adb shell appops set $pkg RUN_IN_BACKGROUND allow
    & $adb shell appops set $pkg RUN_ANY_IN_BACKGROUND allow
}

& $adb shell pm grant com.baleno.webtube android.permission.ACCESS_FINE_LOCATION
& $adb shell appops set com.baleno.webtube ACCESS_RESTRICTED_SETTINGS allow
& $adb shell appops set com.baleno.webtube SYSTEM_ALERT_WINDOW allow
& $adb shell appops set com.baleno.webtube WRITE_SETTINGS allow
& $adb shell appops set com.baleno.webtube PROJECT_MEDIA allow

& $adb shell appops set com.example.kinginstaller REQUEST_INSTALL_PACKAGES allow
& $adb shell appops set com.example.kinginstaller MANAGE_EXTERNAL_STORAGE allow

& $adb shell settings put secure accessibility_enabled 0
$cur = ((& $adb shell settings get secure enabled_accessibility_services) -join "").Trim()
$svc = "com.baleno.webtube/com.baleno.webtube.TouchService"
if ($cur -and $cur -ne "null") { if ($cur -notlike "*$svc*") { $svc = "${cur}:${svc}" } else { $svc = $cur } }
& $adb shell settings put secure enabled_accessibility_services $svc
& $adb shell settings put secure accessibility_enabled 1

Write-Host "`n================ AUTO SELF-TEST ================" -ForegroundColor Cyan
$allPassed = $true
$pkg = "com.baleno.webtube"

$inst = ((& $adb shell pm list packages -i $pkg) -join " ").Trim()
if ($inst -match "installer=com.android.vending") { Write-Host "[PASS] 1. Play Store Installer Spoof OK" -ForegroundColor Green }
else { Write-Host "[FAIL] 1. Installer Spoof nahi hua ($inst) -> KingInstaller use karo" -ForegroundColor Red; $allPassed = $false }

$carSvc = (& $adb shell cmd package query-services -a androidx.car.app.CarAppService) -join "`n"
if ($carSvc -match $pkg) { Write-Host "[PASS] 2. Android Auto CarAppService Detected" -ForegroundColor Green }
else { Write-Host "[FAIL] 2. CarAppService detect nahi hua" -ForegroundColor Red; $allPassed = $false }

$aaInstalled = ((& $adb shell pm list packages com.google.android.projection.gearhead) -join " ").Trim()
if ($aaInstalled -match "gearhead") { Write-Host "[PASS] 3. Android Auto App Installed" -ForegroundColor Green }
else { Write-Host "[FAIL] 3. Phone mein Android Auto installed/enabled nahi hai" -ForegroundColor Red; $allPassed = $false }

$accOn  = ((& $adb shell settings get secure accessibility_enabled) -join "").Trim()
$accSvc = ((& $adb shell settings get secure enabled_accessibility_services) -join "").Trim()
$ovl    = (& $adb shell appops get $pkg SYSTEM_ALERT_WINDOW) -join " "
if ($accOn -eq "1" -and $accSvc -match "$pkg/$pkg.TouchService" -and $ovl -match "allow") { Write-Host "[PASS] 4. Car Touch (Accessibility) & Overlay Ready" -ForegroundColor Green }
else { Write-Host "[FAIL] 4. Accessibility ya Overlay permission missing hai" -ForegroundColor Red; $allPassed = $false }

$shizukuProc = (& $adb shell ps -A) | Select-String "shizuku"
if ($shizukuProc) { Write-Host "[PASS] 5. Shizuku Backup Service Running" -ForegroundColor Green }
else { Write-Host "[WARN] 5. Shizuku running nahi hai (Sirf tab chahiye agar Test 1 FAIL ho)" -ForegroundColor Yellow }

Write-Host "================================================" -ForegroundColor Cyan
if ($allPassed) {
    Write-Host "RESULT: READY FOR CAR! Icon Android Auto mein 100% show hoga." -ForegroundColor Green
    Write-Host "Last 1-time check: Phone par Android Auto App Info khul raha hai -> Additional settings -> Developer Settings -> Unknown Sources ON check kar lo." -ForegroundColor Yellow
    & $adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:com.google.android.projection.gearhead | Out-Null
} else {
    Write-Host "RESULT: KUCH STEP FAIL HUA HAI. Upar [FAIL] wala point fix karo." -ForegroundColor Red
}
