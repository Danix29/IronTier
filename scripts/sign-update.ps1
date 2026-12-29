<#
.SYNOPSIS
Signs irontier.json with ML-DSA-65 (FIPS 204) and leaves the signature next to it, as irontier.json.sig.
.DESCRIPTION
OpenSSL asks for the password of the key in the terminal: nothing stores it. The signature is then checked with the
public key that the app carries, so a file that the phones would refuse is never published.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Manifest,
    [Parameter(Mandatory)][string]$Key,
    [Parameter(Mandatory)][string]$PublicKey
)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'openssl.ps1')
$openssl = Get-OpenSsl
# Same as CONTEXT in ReleaseKey.kt.
$options = @('-rawin', '-in', $Manifest, '-pkeyopt', 'context-string:irontier-release-v1')
$signature = "$Manifest.sig"

& $openssl pkeyutl -sign -inkey $Key @options -out $signature
if ($LASTEXITCODE -ne 0) { throw 'The update could not be signed.' }
& $openssl pkeyutl -verify -pubin -inkey $PublicKey @options -sigfile $signature
if ($LASTEXITCODE -ne 0) {
    Remove-Item $signature
    throw "$Key is not the key that the app expects ($PublicKey)."
}
