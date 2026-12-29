<#
.SYNOPSIS
Prepares irontier.apk and irontier.json, two of the files of a GitHub release, from a signed APK.
.DESCRIPTION
The installed app reads irontier.json to know whether there is a newer version and whether its download is whole.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Apk,
    [Parameter(Mandatory)][int]$VersionCode,
    [Parameter(Mandatory)][string]$VersionName,
    [Parameter(Mandatory)][string]$Destination
)

$ErrorActionPreference = 'Stop'
# Same as MAX_APK_BYTES in Release.kt. To go over it, publish first a version that accepts more.
if ((Get-Item $Apk).Length -gt 10MB) { throw 'The installed apps refuse downloads of more than 10 MB.' }
$details = [ordered]@{
    versionCode = $VersionCode
    versionName = $VersionName
    bytes       = (Get-Item $Apk).Length
    sha256      = (Get-FileHash $Apk -Algorithm SHA256).Hash.ToLowerInvariant()
} | ConvertTo-Json -Compress
Copy-Item $Apk (Join-Path $Destination 'irontier.apk') -Force
# Out-File would add a byte order mark, which is not valid JSON.
[IO.File]::WriteAllText((Join-Path $Destination 'irontier.json'), $details)
# Of another version until sign-update.ps1 signs this one.
Remove-Item (Join-Path $Destination 'irontier.json.sig') -ErrorAction Ignore
