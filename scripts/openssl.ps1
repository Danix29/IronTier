# Dot-sourced by the scripts that sign updates.

<# OpenSSL 3.5 is the first one with ML-DSA. Git for Windows brings it. #>
function Get-OpenSsl {
    $git = Get-Command git -ErrorAction SilentlyContinue
    $candidates = @(
        if ($git) { Join-Path (Split-Path (Split-Path $git.Source)) 'mingw64\bin\openssl.exe' }
        Join-Path $env:ProgramFiles 'Git\mingw64\bin\openssl.exe'
        (Get-Command openssl -ErrorAction SilentlyContinue).Source
    )
    foreach ($path in $candidates) {
        if ($path -and (Test-Path $path) -and "$(& $path version)" -match '^OpenSSL (\d+\.\d+)' -and [version]$Matches[1] -ge [version]'3.5') {
            return $path
        }
    }
    throw 'OpenSSL 3.5 or later is needed to sign updates. It comes with Git for Windows: winget upgrade Git.Git'
}

<#
Leaves the private key encrypted (scrypt and AES-256) in $Key and the public one in $PublicKey, or neither of them.
OpenSSL only hides the password being typed when nothing is piped into it, so the key goes from one command to the next
in a file, encrypted with a random password that is never written.
#>
function New-UpdateKey([string]$Key, [string]$PublicKey, [string[]]$PasswordOptions = @()) {
    if (Test-Path $Key) { throw "$Key already exists." }
    $openssl = Get-OpenSsl
    New-Item -ItemType Directory -Force (Split-Path $Key) | Out-Null
    $draft = "$Key.tmp"
    $isDone = $false
    $env:IRONTIER_DRAFT = & $openssl rand -hex 32
    try {
        if ("$env:IRONTIER_DRAFT".Length -ne 64) { throw 'The key could not be created.' }
        & $openssl genpkey -quiet -algorithm ML-DSA-65 -aes-256-cbc -pass env:IRONTIER_DRAFT -out $draft
        if ($LASTEXITCODE -ne 0) { throw 'The key could not be created.' }
        & $openssl pkcs8 -topk8 -scrypt -v2 aes-256-cbc -in $draft -passin env:IRONTIER_DRAFT -out $Key @PasswordOptions
        if ($LASTEXITCODE -ne 0) { throw 'The key was not saved: the two passwords must match. Run it again.' }
        & $openssl pkey -in $draft -passin env:IRONTIER_DRAFT -pubout -out $PublicKey
        if ($LASTEXITCODE -ne 0) { throw 'The public key could not be saved.' }
        $isDone = $true
    } finally {
        Remove-Item Env:IRONTIER_DRAFT -ErrorAction Ignore
        Remove-Item $draft -ErrorAction Ignore
        if (-not $isDone) { Remove-Item $Key, $PublicKey -ErrorAction Ignore }
    }
}
