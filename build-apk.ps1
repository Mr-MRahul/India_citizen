param(
    [Parameter(Mandatory)] [string] $BuildTools,
    [Parameter(Mandatory)] [string] $AndroidJar,
    [Parameter(Mandatory)] [string] $OutputApk,
    [Parameter(Mandatory)] [string] $Keystore,
    [int] $VersionCode,
    [string] $VersionName
)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$root = $PSScriptRoot
$build = Join-Path $root 'build'
$android = Join-Path $root 'android'
$assets = Join-Path $build 'assets'
$classes = Join-Path $build 'classes'
$dex = Join-Path $build 'dex'
$aapt = Join-Path $BuildTools 'aapt2.exe'
$signer = Join-Path $BuildTools 'lib/apksigner.jar'
$zipalign = Join-Path $BuildTools 'zipalign.exe'
$jdk = Split-Path (Get-Command keytool.exe).Source
$java = Join-Path $jdk 'java.exe'
$javac = Join-Path $jdk 'javac.exe'
$keytool = Join-Path $jdk 'keytool.exe'

if (!$env:INDIA_CITIZEN_KEYSTORE_PASSWORD) {
    throw 'Set INDIA_CITIZEN_KEYSTORE_PASSWORD to the existing signing password or a new password.'
}
if (!(Test-Path -LiteralPath (Join-Path $assets 'reading-catalog.json'))) {
    throw 'Run python prepare_library.py first.'
}
$versionArgs = @()
if ($PSBoundParameters.ContainsKey('VersionCode')) {
    if ($VersionCode -lt 1) { throw 'VersionCode must be positive.' }
    $versionArgs += @('--version-code', $VersionCode)
}
if ($VersionName) { $versionArgs += @('--version-name', $VersionName) }
if ($versionArgs.Count) { $versionArgs += '--replace-version' }
# Clear compiler outputs so renamed or deleted classes do not leak into later APKs.
foreach ($generatedDirectory in @($classes, $dex)) {
    if (Test-Path -LiteralPath $generatedDirectory) {
        $resolved = (Resolve-Path -LiteralPath $generatedDirectory).Path
        if ($resolved -ne $generatedDirectory -or
            (Get-Item -LiteralPath $resolved).Attributes.HasFlag([IO.FileAttributes]::ReparsePoint)) {
            throw "Refusing to clean unexpected path $resolved"
        }
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}
New-Item -ItemType Directory -Force -Path $classes, $dex | Out-Null
$resources = Join-Path $build 'resources.zip'
$base = Join-Path $build 'base.apk'
$aligned = Join-Path $build 'aligned.apk'
$sources = @(Get-ChildItem -LiteralPath (Join-Path $android 'src') -Recurse -File -Filter '*.java' |
    Select-Object -ExpandProperty FullName)
& $javac -encoding UTF-8 --release 8 -classpath $AndroidJar -d $classes @sources
$compiled = @(Get-ChildItem -LiteralPath $classes -Recurse -File -Filter '*.class' |
    Select-Object -ExpandProperty FullName)
& $java -cp (Join-Path $BuildTools 'lib/d8.jar') com.android.tools.r8.D8 --min-api 23 --lib $AndroidJar --output $dex @compiled
& $aapt compile --dir (Join-Path $android 'res') -o $resources
& $aapt link -o $base -I $AndroidJar --manifest (Join-Path $android 'AndroidManifest.xml') -A $assets @versionArgs $resources

# Add DEX before alignment. Any ZIP edits after signing would invalidate the APK signature.
python -c "import sys,zipfile; z=zipfile.ZipFile(sys.argv[1], 'a', compression=zipfile.ZIP_DEFLATED); z.write(sys.argv[2], 'classes.dex'); z.close()" $base (Join-Path $dex 'classes.dex')
& $zipalign -f 4 $base $aligned
if (!(Test-Path -LiteralPath $Keystore)) {
    & $keytool -genkeypair -keystore $Keystore -storetype PKCS12 -storepass:env INDIA_CITIZEN_KEYSTORE_PASSWORD -alias reader-local -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=India Citizen Reader Local Build'
}
& $java -jar $signer sign --ks $Keystore --ks-pass env:INDIA_CITIZEN_KEYSTORE_PASSWORD --ks-key-alias reader-local --v4-signing-enabled false --out $OutputApk $aligned
& $java -jar $signer verify --verbose --print-certs $OutputApk
& $zipalign -c 4 $OutputApk
& $aapt dump badging $OutputApk
