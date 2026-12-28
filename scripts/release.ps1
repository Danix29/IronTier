<#
.SYNOPSIS
Builds, signs and verifies the release APK.
.DESCRIPTION
The keystore lives outside the repository and its password is only ever typed at the prompts of keytool and apksigner:
nothing stores it. The first run creates the key. Losing it means Android will refuse to update the installed app.
#>
[CmdletBinding()]
param([string]$Keystore = (Join-Path $HOME '.irontier\irontier-release.jks'))

$ErrorActionPreference = 'Stop'
$alias = 'irontier'
$root = Split-Path $PSScriptRoot
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }

function Invoke-Tool([string]$Path, [string[]]$Arguments) {
    & $Path @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$(Split-Path $Path -Leaf) failed with exit code $LASTEXITCODE" }
}

if ([IO.Path]::GetFullPath($Keystore).StartsWith("$root\", [StringComparison]::OrdinalIgnoreCase)) {
    throw 'The keystore must live outside the repository.'
}
$buildTools = Get-ChildItem (Join-Path $sdk 'build-tools') -Directory |
    Where-Object Name -Match '^\d+(\.\d+)+$' | Sort-Object { [version]$_.Name } | Select-Object -Last 1
if (-not $buildTools) { throw "No Android build tools found in $sdk" }

Push-Location $root
try { Invoke-Tool (Join-Path $root 'gradlew.bat') @('assembleRelease', '--console=plain', '--quiet') } finally { Pop-Location }

$output = Join-Path $root 'app\build\outputs\apk\release'
$built = (Get-Content (Join-Path $output 'output-metadata.json') -Raw | ConvertFrom-Json).elements[0]
$aligned = Join-Path $output 'app-release-aligned.apk'
# Not next to the unsigned one: Gradle deletes from its folder whatever it did not create.
$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force $dist | Out-Null
$signed = Join-Path $dist "irontier-$($built.versionName).apk"

if (-not (Test-Path $Keystore)) {
    Write-Host "`nCreating the signing key in $Keystore. Choose a long password and keep it in your password manager."
    New-Item -ItemType Directory -Force (Split-Path $Keystore) | Out-Null
    Invoke-Tool 'keytool' @(
        '-genkeypair', '-keystore', $Keystore, '-storetype', 'PKCS12', '-alias', $alias,
        '-keyalg', 'RSA', '-keysize', '4096', '-sigalg', 'SHA256withRSA', '-validity', '10000', '-dname', 'CN=IronTier'
    )
}

Write-Host "`nSigning with $Keystore"
Invoke-Tool (Join-Path $buildTools.FullName 'zipalign.exe') @('-f', '-P', '16', '4', (Join-Path $output 'app-release-unsigned.apk'), $aligned)
try {
    Invoke-Tool (Join-Path $buildTools.FullName 'apksigner.bat') @(
        'sign', '--ks', $Keystore, '--ks-key-alias', $alias, '--v4-signing-enabled', 'false', '--out', $signed, $aligned
    )
} finally { Remove-Item $aligned }
Invoke-Tool (Join-Path $buildTools.FullName 'apksigner.bat') @('verify', '--print-certs', $signed)
& (Join-Path $PSScriptRoot 'update-files.ps1') -Apk $signed -VersionCode $built.versionCode -VersionName $built.versionName -Destination $dist
Write-Host "`nSigned: $signed"
Write-Host "To publish: irontier.apk and irontier.json, in $dist"
