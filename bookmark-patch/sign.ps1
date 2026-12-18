param([string]$InputFile='unsigned.apk',[string]$OutputFile='quick.apk')
$ErrorActionPreference='Stop'
$keys=Join-Path $env:LOCALAPPDATA 'HDrezkaTV-Quick-Signing'
$signer=Join-Path $env:ANDROID_HOME 'build-tools/36.0.0/lib/apksigner.jar'
$store=Join-Path $keys 'quick.p12'
$secret=Join-Path $keys 'secret.dpapi'
if(!(Test-Path $secret) -or !(Test-Path $store)){throw 'Missing original TV+ signing key'}
$pass=Get-Content -LiteralPath $secret | ConvertTo-SecureString
$env:QUICK_STORE_PASS=[System.Net.NetworkCredential]::new('', $pass).Password
try {
    zipalign.exe -f -P 16 4 $InputFile aligned.apk
    if($LASTEXITCODE){throw 'Alignment failed'}
    java -jar $signer sign --ks $store --ks-pass env:QUICK_STORE_PASS --out $OutputFile aligned.apk
    if($LASTEXITCODE){throw 'Signing failed'}
    $result=java -jar $signer verify --print-certs $OutputFile
    if($LASTEXITCODE -or !($result -match 'certificate SHA-256 digest: 48e42f68ecdd932c9aa1f008d2ec97492913068646c79cc0e5d42465dd20db76$')){throw 'APK signature mismatch'}
    $result
} finally {
    Remove-Item Env:QUICK_STORE_PASS
}
