<#
.SYNOPSIS
Prepares the two files of a GitHub release, irontier.apk and irontier.json, from a signed APK.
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
$details = [ordered]@{
    versionCode = $VersionCode
    versionName = $VersionName
    bytes       = (Get-Item $Apk).Length
    sha256      = (Get-FileHash $Apk -Algorithm SHA256).Hash.ToLowerInvariant()
} | ConvertTo-Json -Compress
Copy-Item $Apk (Join-Path $Destination 'irontier.apk') -Force
# Out-File would add a byte order mark, which is not valid JSON.
[IO.File]::WriteAllText((Join-Path $Destination 'irontier.json'), $details)
