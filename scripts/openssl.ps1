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

<# Leaves the private key encrypted (scrypt and AES-256) in $Key and the public one in $PublicKey. #>
function New-UpdateKey([string]$Key, [string]$PublicKey, [string[]]$PasswordOptions = @()) {
    $openssl = Get-OpenSsl
    New-Item -ItemType Directory -Force (Split-Path $Key) | Out-Null
    # The key only reaches the disk already encrypted.
    $plain = & $openssl genpkey -algorithm ML-DSA-65
    if ($LASTEXITCODE -ne 0) { throw 'The key could not be created.' }
    $plain | & $openssl pkcs8 -topk8 -scrypt -v2 aes-256-cbc -out $Key @PasswordOptions
    if ($LASTEXITCODE -ne 0) { throw 'The key could not be saved.' }
    $plain | & $openssl pkey -pubout -out $PublicKey
    if ($LASTEXITCODE -ne 0) { throw 'The public key could not be saved.' }
}
