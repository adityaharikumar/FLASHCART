$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
foreach ($tool in 'javac','java','docker') {
    if (!(Get-Command $tool -ErrorAction SilentlyContinue)) { throw "Missing $tool. Install JDK 21 and Docker Desktop, then reopen VS Code." }
}
javac -version
docker compose up -d --wait postgres
if ($LASTEXITCODE) { throw "Check Docker Desktop and port 5433." }
Push-Location backend
try {
    .\mvnw.cmd -B -ntp clean compile
    if ($LASTEXITCODE) { throw "Maven build failed. See the first error above." }
} finally { Pop-Location }

if (-not $env:FLASHCART_JWT_SECRET) {
    $key = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($key) } finally { $rng.Dispose() }
    $env:FLASHCART_JWT_SECRET = [Convert]::ToBase64String($key)
}
Write-Host "Day 4 compiled. Starting FlashCart on port 8080."
Push-Location backend
try {
    .\mvnw.cmd spring-boot:run
    if ($LASTEXITCODE) { throw "Spring Boot failed to start or exited with an error." }
} finally { Pop-Location }
