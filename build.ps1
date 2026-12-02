param(
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"

$ProjectRoot = [System.IO.Path]::GetFullPath($PSScriptRoot)
$JdkHome = $env:JAVA_HOME
if ([string]::IsNullOrWhiteSpace($JdkHome) -or
        -not (Test-Path -LiteralPath (Join-Path $JdkHome "bin\javac.exe"))) {
    throw "Set JAVA_HOME to a JDK 17+ installation before building."
}

$SdkRoot = $env:ANDROID_HOME
if ([string]::IsNullOrWhiteSpace($SdkRoot)) {
    $SdkRoot = $env:ANDROID_SDK_ROOT
}
if ([string]::IsNullOrWhiteSpace($SdkRoot) -or -not (Test-Path -LiteralPath $SdkRoot)) {
    throw "Set ANDROID_HOME (or ANDROID_SDK_ROOT) to an Android SDK installation."
}

$Javac = Join-Path $JdkHome "bin\javac.exe"
$Java = Join-Path $JdkHome "bin\java.exe"
$Jar = Join-Path $JdkHome "bin\jar.exe"
$Keytool = Join-Path $JdkHome "bin\keytool.exe"

foreach ($tool in @($Javac, $Java, $Jar, $Keytool)) {
    if (-not (Test-Path -LiteralPath $tool)) {
        throw "The JDK is incomplete; missing: $tool"
    }
}

$PlatformDir = Get-ChildItem -LiteralPath (Join-Path $SdkRoot "platforms") -Directory |
    Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName "android.jar") } |
    Sort-Object Name -Descending |
    Select-Object -First 1
if (-not $PlatformDir) {
    throw "No Android platform with android.jar was found."
}
$PlatformJar = Join-Path $PlatformDir.FullName "android.jar"

$BuildToolsDir = Get-ChildItem -LiteralPath (Join-Path $SdkRoot "build-tools") -Directory |
    Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName "aapt2.exe") } |
    Sort-Object Name -Descending |
    Select-Object -First 1
if (-not $BuildToolsDir) {
    throw "No Android build-tools directory with aapt2.exe was found."
}
$BuildTools = $BuildToolsDir.FullName
$Aapt2 = Join-Path $BuildTools "aapt2.exe"
$ZipAlign = Join-Path $BuildTools "zipalign.exe"
$D8Jar = Join-Path $BuildTools "lib\d8.jar"
$ApkSignerJar = Join-Path $BuildTools "lib\apksigner.jar"

$BuildDir = Join-Path $ProjectRoot "build"
$GenDir = Join-Path $BuildDir "gen"
$ClassesDir = Join-Path $BuildDir "classes"
$DexDir = Join-Path $BuildDir "dex"
$DistDir = Join-Path $ProjectRoot "dist"
$SigningDir = Join-Path $ProjectRoot "signing"
$VersionName = "1.2.0"
$VersionCode = 3

function Assert-ProjectPath {
    param([string]$Path)
    $full = [System.IO.Path]::GetFullPath($Path)
    $rootWithSeparator = $ProjectRoot.TrimEnd('\', '/') +
        [System.IO.Path]::DirectorySeparatorChar
    if (-not $full.StartsWith($rootWithSeparator, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw "Refusing to modify a path outside the project: $full"
    }
    return $full
}

$UsingDebugSigning = $false
$Keystore = $env:MONTHEND_KEYSTORE
$StorePass = $env:MONTHEND_STORE_PASS
$KeyAlias = $env:MONTHEND_KEY_ALIAS
$HasCustomKeystore = -not [string]::IsNullOrWhiteSpace($Keystore)
$HasCustomPass = -not [string]::IsNullOrWhiteSpace($StorePass)

if ($HasCustomKeystore -xor $HasCustomPass) {
    throw "Set both MONTHEND_KEYSTORE and MONTHEND_STORE_PASS, or neither."
}

if ($HasCustomKeystore) {
    if ([string]::IsNullOrWhiteSpace($KeyAlias)) {
        $KeyAlias = "monthenddataoff"
    }
    if (-not (Test-Path -LiteralPath $Keystore)) {
        throw "MONTHEND_KEYSTORE does not exist: $Keystore"
    }
} else {
    $UsingDebugSigning = $true
    New-Item -ItemType Directory -Force -Path $SigningDir | Out-Null
    $Keystore = Join-Path $SigningDir "debug.keystore"
    $StorePass = "android"
    $KeyAlias = "androiddebugkey"
}

$BuildDir = Assert-ProjectPath $BuildDir
if (Test-Path -LiteralPath $BuildDir) {
    Remove-Item -LiteralPath $BuildDir -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $GenDir, $ClassesDir, $DexDir | Out-Null

if (-not $SkipTests) {
    $PowerShellExe = (Get-Process -Id $PID).Path
    & $PowerShellExe -NoProfile -ExecutionPolicy Bypass -File (Join-Path $ProjectRoot "tests\run-tests.ps1")
    if ($LASTEXITCODE -ne 0) {
        throw "Month end calculation tests failed."
    }
}

Write-Host "Compiling resources..."
$CompiledResources = Join-Path $BuildDir "resources.zip"
& $Aapt2 compile --dir (Join-Path $ProjectRoot "res") -o $CompiledResources
if ($LASTEXITCODE -ne 0) {
    throw "aapt2 compile failed"
}

Write-Host "Linking manifest and resources..."
$BaseApk = Join-Path $BuildDir "base.apk"
& $Aapt2 link `
    -o $BaseApk `
    -I $PlatformJar `
    --manifest (Join-Path $ProjectRoot "AndroidManifest.xml") `
    -R $CompiledResources `
    --java $GenDir `
    --min-sdk-version 24 `
    --target-sdk-version 34 `
    --version-code $VersionCode `
    --version-name $VersionName `
    --auto-add-overlay
if ($LASTEXITCODE -ne 0) {
    throw "aapt2 link failed"
}

Write-Host "Compiling Java sources..."
$JavaFiles = @(Get-ChildItem -LiteralPath (Join-Path $ProjectRoot "src") -Recurse -Filter *.java |
    ForEach-Object { $_.FullName })
$JavaFiles += @(Get-ChildItem -LiteralPath $GenDir -Recurse -Filter R.java |
    ForEach-Object { $_.FullName })
if ($JavaFiles.Count -eq 0) {
    throw "No Java sources found."
}

$JavacArgs = @(
    "-encoding", "UTF-8",
    "-source", "8",
    "-target", "8",
    "-Xlint:-options",
    "-bootclasspath", $PlatformJar,
    "-d", $ClassesDir
) + $JavaFiles
& $Javac @JavacArgs
if ($LASTEXITCODE -ne 0) {
    throw "javac failed"
}

$ClassesJar = Join-Path $BuildDir "classes.jar"
& $Jar --create --file $ClassesJar -C $ClassesDir .
if ($LASTEXITCODE -ne 0) {
    throw "jar failed"
}

Write-Host "Shrinking and dexing with R8..."
& $Java -cp $D8Jar com.android.tools.r8.R8 `
    --release `
    --min-api 24 `
    --lib $PlatformJar `
    --pg-conf (Join-Path $ProjectRoot "proguard-rules.pro") `
    --output $DexDir `
    $ClassesJar
if ($LASTEXITCODE -ne 0) {
    throw "R8 failed"
}
$DexFile = Join-Path $DexDir "classes.dex"
if (-not (Test-Path -LiteralPath $DexFile)) {
    throw "classes.dex was not generated."
}

Write-Host "Adding classes.dex..."
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$Archive = [System.IO.Compression.ZipFile]::Open(
    $BaseApk,
    [System.IO.Compression.ZipArchiveMode]::Update)
try {
    $Existing = $Archive.GetEntry("classes.dex")
    if ($Existing) {
        $Existing.Delete()
    }
    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
        $Archive,
        $DexFile,
        "classes.dex",
        [System.IO.Compression.CompressionLevel]::NoCompression) | Out-Null
} finally {
    $Archive.Dispose()
}

Write-Host "Optimizing APK resources..."
$OptimizedApk = Join-Path $BuildDir "optimized.apk"
& $Aapt2 optimize `
    -o $OptimizedApk `
    --enable-compact-entries `
    --collapse-resource-names `
    --shorten-resource-paths `
    --deduplicate-entry-values `
    $BaseApk
if ($LASTEXITCODE -eq 0 -and
        (Test-Path -LiteralPath $OptimizedApk) -and
        ((Get-Item -LiteralPath $OptimizedApk).Length -lt
            (Get-Item -LiteralPath $BaseApk).Length)) {
    $BaseApk = $OptimizedApk
} else {
    Write-Warning "aapt2 optimize did not reduce the APK; using the previous output."
}

$UnAlignedApk = Join-Path $BuildDir "unsigned-unaligned.apk"
Move-Item -LiteralPath $BaseApk -Destination $UnAlignedApk
$AlignedApk = Join-Path $BuildDir "unsigned-aligned.apk"
& $ZipAlign -f -p 4 $UnAlignedApk $AlignedApk
if ($LASTEXITCODE -ne 0) {
    throw "zipalign failed"
}

if (-not (Test-Path -LiteralPath $Keystore)) {
    Write-Host "Creating local debug signing key..."
    & $Keytool -genkeypair -noprompt `
        -keystore $Keystore `
        -storepass $StorePass `
        -keypass $StorePass `
        -alias $KeyAlias `
        -keyalg RSA `
        -keysize 2048 `
        -sigalg SHA256withRSA `
        -validity 10000 `
        -dname "CN=Android Debug, O=Android, C=US"
    if ($LASTEXITCODE -ne 0) {
        throw "keytool failed"
    }
}

$DistDir = Assert-ProjectPath $DistDir
New-Item -ItemType Directory -Force -Path $DistDir | Out-Null
$Suffix = if ($UsingDebugSigning) { "-debug" } else { "" }
$FinalApk = Assert-ProjectPath (Join-Path $DistDir "MonthEndDataOff-v$VersionName$Suffix.apk")
if (Test-Path -LiteralPath $FinalApk) {
    Remove-Item -LiteralPath $FinalApk -Force
}

Write-Host "Signing APK..."
& $Java -jar $ApkSignerJar sign `
    --ks $Keystore `
    --ks-key-alias $KeyAlias `
    --ks-pass "pass:$StorePass" `
    --key-pass "pass:$StorePass" `
    --min-sdk-version 24 `
    --v1-signing-enabled false `
    --v2-signing-enabled true `
    --v3-signing-enabled true `
    --out $FinalApk `
    $AlignedApk
if ($LASTEXITCODE -ne 0) {
    throw "apksigner sign failed"
}

& $Java -jar $ApkSignerJar verify --verbose --print-certs $FinalApk
if ($LASTEXITCODE -ne 0) {
    throw "apksigner verify failed"
}

$IdsigFile = "$FinalApk.idsig"
if (Test-Path -LiteralPath $IdsigFile) {
    $IdsigFile = Assert-ProjectPath $IdsigFile
    Remove-Item -LiteralPath $IdsigFile -Force
}

Write-Host ""
Write-Host "APK: $FinalApk"
Write-Host ("SHA256: " + (Get-FileHash -Algorithm SHA256 -LiteralPath $FinalApk).Hash)
Write-Host ("Size: " + (Get-Item -LiteralPath $FinalApk).Length + " bytes")
