$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
$signing = Join-Path $env:LOCALAPPDATA 'CodexMeterSigning'
New-Item -ItemType Directory -Force -Path $signing | Out-Null
$env:RELEASE_KEYSTORE_PATH = Join-Path $signing 'meter.p12'
$env:RELEASE_KEY_ALIAS = 'meter'
$passwordFile = Join-Path $signing 'password.dpapi'
if (!(Test-Path $passwordFile)) {
    if (Test-Path $env:RELEASE_KEYSTORE_PATH) { throw 'Original signing password required' }
    $bytes = New-Object byte[] 32
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $password = ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force
    ConvertFrom-SecureString $password | Set-Content -LiteralPath $passwordFile
}
$secure = Get-Content $passwordFile | ConvertTo-SecureString
try {
    $env:RELEASE_STORE_PASSWORD = [Net.NetworkCredential]::new('', $secure).Password
    $env:RELEASE_KEY_PASSWORD = $env:RELEASE_STORE_PASSWORD
    if (!(Test-Path $env:RELEASE_KEYSTORE_PATH)) {
        & "$env:JAVA_HOME/bin/keytool.exe" -genkeypair -storetype PKCS12 -keystore $env:RELEASE_KEYSTORE_PATH -storepass:env RELEASE_STORE_PASSWORD -alias meter -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=CodexMeter Wear'
        if ($LASTEXITCODE) { throw 'Key creation failed' }
    }
    & .\gradlew.bat --console=plain --max-workers=4 :app:assembleRelease :wear:assembleRelease @args
    if ($LASTEXITCODE) { throw 'Gradle failed' }
} finally {
    Remove-Item Env:RELEASE_STORE_PASSWORD,Env:RELEASE_KEY_PASSWORD
}
