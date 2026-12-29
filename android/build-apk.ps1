# 手工构建 APK（无需 Gradle）
# 签名密码来源（按优先级）：-KsPass 参数 > 环境变量 LAND_KS_PASS > 本地 .kspass 文件
# .kspass 与 landev.keystore 都不要提交到仓库（见 .gitignore）
param(
    [string]$KsPass = $env:LAND_KS_PASS
)
$ErrorActionPreference = 'Stop'
$SDK = 'D:\android-sdk'
$BT = Join-Path $SDK 'build-tools\34.0.0'
$AJ = Join-Path $SDK 'platforms\android-34\android.jar'
$JDK = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot\bin'
$AAPT2 = Join-Path $BT 'aapt2.exe'
$AAPT = Join-Path $BT 'aapt.exe'
$D8 = Join-Path $BT 'd8.bat'
$ZA = Join-Path $BT 'zipalign.exe'
$AS = Join-Path $BT 'apksigner.bat'
$KT = Join-Path $JDK 'keytool.exe'
$JC = Join-Path $JDK 'javac.exe'

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root
$b = Join-Path $root 'build'
if (Test-Path $b) { Remove-Item $b -Recurse -Force }
New-Item -ItemType Directory -Force -Path $b, "$b\gen", "$b\classes", "$b\dex" | Out-Null

Write-Host '[0/7] 图标（仓库只存 base64，缺失时自动还原）'
$iconSrc = Join-Path $root '..\tools\icons'
Get-ChildItem (Join-Path $root 'res') -Directory -Filter 'mipmap-*' | ForEach-Object {
    $png = Join-Path $_.FullName 'ic_launcher.png'
    if (-not (Test-Path $png)) {
        $b64f = Join-Path $iconSrc ($_.Name + '.png.b64')
        if (Test-Path $b64f) {
            $txt = (Get-Content -LiteralPath $b64f -Raw).Trim()
            [System.IO.File]::WriteAllBytes($png, [Convert]::FromBase64String($txt))
            Write-Host ('  restored ' + $png)
        }
    }
}

Write-Host '[1/7] aapt2 compile'
& $AAPT2 compile --dir (Join-Path $root 'res') -o "$b\res.zip"
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }

Write-Host '[2/7] aapt2 link'
& $AAPT2 link -o "$b\base.apk" -I $AJ --manifest (Join-Path $root 'AndroidManifest.xml') `
    -R "$b\res.zip" --java "$b\gen" --auto-add-overlay `
    --min-sdk-version 24 --target-sdk-version 34
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

Write-Host '[3/7] javac'
$srcs = @(Get-ChildItem -Recurse -Filter *.java (Join-Path $b 'gen') | ForEach-Object { $_.FullName })
$srcs += @(Get-ChildItem -Recurse -Filter *.java (Join-Path $root 'src') | ForEach-Object { $_.FullName })
& $JC -encoding UTF-8 -source 8 -target 8 -parameters -nowarn -cp $AJ -d "$b\classes" @srcs
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

Write-Host '[4/7] d8'
$cls = @(Get-ChildItem -Recurse -Filter *.class "$b\classes" | ForEach-Object { $_.FullName })
& $D8 --lib $AJ --min-api 24 --output "$b\dex" @cls
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

Write-Host '[5/7] 打包 dex'
Push-Location "$b\dex"
& $AAPT add -f "$b\base.apk" classes.dex | Out-Null
if ($LASTEXITCODE -ne 0) { Pop-Location; throw 'aapt add failed' }
Pop-Location

Write-Host '[6/7] zipalign'
& $ZA -f 4 "$b\base.apk" "$b\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

Write-Host '[7/7] 签名'
$ks = Join-Path $root 'landev.keystore'
$passFile = Join-Path $root '.kspass'
if ([string]::IsNullOrWhiteSpace($KsPass)) {
    if (Test-Path $passFile) {
        $KsPass = (Get-Content -LiteralPath $passFile -Raw).Trim()
    }
    elseif (Test-Path $ks) {
        throw ' 已存在 keystore 但拿不到密码：请用 -KsPass 或环境变量 LAND_KS_PASS 传入，或在同目录放 .kspass'
    }
    else {
        $chars = 'abcdefghijklmnopqrstuvwxyz0123456789'
        $KsPass = -join (1..24 | ForEach-Object { $chars[(Get-Random -Maximum $chars.Length)] })
        Set-Content -LiteralPath $passFile -Value $KsPass -Encoding ascii -NoNewline
        Write-Host (" 首次生成签名密码，已保存到 {0}（勿提交）" -f $passFile)
    }
}
if (-not (Test-Path $ks)) {
    & $KT -genkeypair -keystore $ks -alias landev -keyalg RSA -keysize 2048 `
        -validity 10000 -storepass $KsPass -keypass $KsPass `
        -dname 'CN=LAN Devices, O=huohuo, C=CN' 2>&1 | Out-Null
}
$outApk = Join-Path $root 'lan-devices.apk'
if (Test-Path $outApk) { Remove-Item $outApk -Force }
& $AS sign --ks $ks --ks-key-alias landev --ks-pass ('pass:' + $KsPass) `
    --key-pass ('pass:' + $KsPass) --min-sdk-version 24 --v1-signing-enabled true `
    --v2-signing-enabled true --out $outApk "$b\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw 'apksigner sign failed' }

& $AS verify --print-certs $outApk | Select-Object -First 4
$f = Get-Item $outApk
Write-Host ("APK: {0}  {1:N0} bytes" -f $f.FullName, $f.Length)
