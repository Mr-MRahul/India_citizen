# Build and signing

## Requirements

- Windows with PowerShell 7 or later.
- Python 3.11 or later and the packages pinned in `requirements.txt`.
- A JDK with `java.exe`, `javac.exe` and `keytool.exe` on `PATH`. This project was built with JDK 20.
- Android SDK Platform 35 and Android SDK Build Tools 35.0.0. Install them through Android Studio’s SDK Manager or Android’s command-line SDK Manager. The app’s minimum SDK is 23 and its target SDK is 34.

The project archive already contains the PDFs listed in the content manifests. If rebuilding from a Git checkout with the PDF folders omitted, restore the matching files in `reader/` first. `diksha_chapters.json` records the NCERT download URLs. `python make_field_guide.py` regenerates the original Field Guide PDF on Windows using Segoe UI.

## Build an APK

Run from the project root in PowerShell:

```powershell
python -m venv .venv
& .\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
python prepare_library.py

$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$key = Join-Path (Get-Location).Path '..\india-citizen-reader.p12'
$env:INDIA_CITIZEN_KEYSTORE_PASSWORD = Read-Host 'Signing key password' -MaskInput
try {
    & .\build-apk.ps1 `
        -BuildTools "$sdk\build-tools\35.0.0" `
        -AndroidJar "$sdk\platforms\android-35\android.jar" `
        -OutputApk "$PWD\build\India Citizen Reader.apk" `
        -Keystore $key
} finally {
    Remove-Item Env:INDIA_CITIZEN_KEYSTORE_PASSWORD
}
```

Set `$sdk` to your SDK install directory if yours differs. If the keystore path does not exist, the script creates a local PKCS#12 signing key with the configured password. Keep the keystore and its password backed up privately. The project archive excludes the signing key.

## Install an update

Android uses the package ID, signing certificate and version code when installing an update. To update the previous reader and retain its app data, use the same keystore and a sufficiently new version code. The APK delivered with version 1.4 uses code 5. For a later release, pass e.g. `-VersionCode 6 -VersionName '1.5'` to the build command. The override leaves the manifest source untouched.

For the existing local workspace, the original signing key is in `work/reader-local.p12`, next to the `work/India_citizen` clone. If you use a new key, Android will treat that signed APK as incompatible with an in-place update of the original package.

## Verify

The build script runs APK signature verification, ZIP alignment verification and the Android manifest summary. For a phone smoke test:

1. Install over the existing version and check that a saved bookmark resumes correctly.
2. Open a bundled PDF and verify that its pages appear in **Reading tracker**.
3. Add the same personal PDF twice and confirm the tracker has one entry and retains its progress.
4. Open an example video and confirm it routes to Chrome when Chrome is installed.

[Android app signing](https://developer.android.com/studio/publish/app-signing)
