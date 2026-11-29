$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$backend = Join-Path $projectRoot 'backend'
$frontend = Join-Path $projectRoot 'frontend'

foreach ($tool in @('java', 'mvn', 'node', 'npm')) {
    if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
        throw "Required command '$tool' was not found. Install Java 17+, Maven 3.9+, and Node.js 18+, then reopen PowerShell."
    }
}

if (-not (Test-Path (Join-Path $backend 'pom.xml')) -or -not (Test-Path (Join-Path $frontend 'package.json'))) {
    throw 'Could not find the backend and frontend folders beside this script.'
}

$backendCommand = "Set-Location -LiteralPath '$backend'; mvn spring-boot:run"
$frontendCommand = "Set-Location -LiteralPath '$frontend'; if (-not (Test-Path 'node_modules')) { npm install; if (`$LASTEXITCODE -ne 0) { exit `$LASTEXITCODE } }; npm run dev"

$backendEncoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($backendCommand))
Start-Process -FilePath 'powershell.exe' -ArgumentList @('-NoExit', '-ExecutionPolicy', 'Bypass', '-EncodedCommand', $backendEncoded)
$frontendEncoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($frontendCommand))
Start-Process -FilePath 'powershell.exe' -ArgumentList @('-NoExit', '-ExecutionPolicy', 'Bypass', '-EncodedCommand', $frontendEncoded)

Write-Host 'BidGlass is starting in two PowerShell windows.' -ForegroundColor Cyan
Write-Host 'Open http://localhost:5173 after Vite reports its Local URL.'
Write-Host 'Keep both windows open. Close both windows to stop BidGlass.'

