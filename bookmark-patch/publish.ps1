#requires -Version 7.4
param(
    [Parameter(Mandatory)][string]$Apk,
    [Parameter(Mandatory)][string]$Notes,
    [string]$Python='python'
)
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
$repo='nefedovnd/hdrezka-tv'
$Apk=(Resolve-Path -LiteralPath $Apk).Path
$name=Split-Path -Leaf $Apk
if ($name -cnotmatch '^HDrezkaTV-([0-9]+\.[0-9]+\.[0-9]+)-([1-9][0-9]{0,8})\.apk$') { throw 'Unexpected filename' }
$version=$Matches[1]
$code=$Matches[2]
$lib=Join-Path $env:ANDROID_HOME 'build-tools/36.0.0'
$manifest=(& "$lib/aapt.exe" dump badging $Apk)[0]
if (!$manifest.StartsWith("package: name='ru.astroapps.hdrezka.quick' versionCode='$code' versionName='$version' ")) { throw 'Unexpected package or version' }
$cert=java -jar "$lib/lib/apksigner.jar" verify --print-certs $Apk
if (!($cert -match 'certificate SHA-256 digest: 48e42f68ecdd932c9aa1f008d2ec97492913068646c79cc0e5d42465dd20db76$')) { throw 'Wrong certificate' }
& "$lib/zipalign.exe" -c -P 16 4 $Apk
& $Python "$PSScriptRoot/check.py" $Apk
if ((gh repo view $repo --json visibility --jq .visibility) -ne 'PRIVATE') { throw 'Expected a private repo' }
$commit=git -C $PSScriptRoot rev-parse HEAD
if ($commit -ne (gh api "repos/$repo/commits/main" --jq .sha)) { throw 'Push the release commit to main first' }
$published=gh api "repos/$repo/releases" --paginate --jq '.[] | select(.draft == false and .prerelease == false) | .assets[].name'
foreach ($file in $published) {
    if ($file -match '^HDrezkaTV-.*-([0-9]+)\.apk$' -and [int]$Matches[1] -ge [int]$code) { throw 'Increase versionCode' }
}
gh release create "v$version" $Apk -R $repo --target $commit --latest --title "HDrezka TV+ $version" --notes $Notes
$latest=gh api "repos/$repo/releases/latest" | ConvertFrom-Json
$expected='sha256:'+(Get-FileHash -LiteralPath $Apk).Hash.ToLowerInvariant()
if ($latest.tag_name -ne "v$version" -or $latest.assets.Count -ne 1 -or $latest.assets[0].name -ne $name -or $latest.assets[0].digest -ne $expected) {
    throw 'Check uploaded release and digest'
}
$latest.html_url
