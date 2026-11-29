[CmdletBinding()]
param(
    [switch]$ForceGoogle,
    [switch]$RotateJwt
)
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$secretDir = Join-Path $repoRoot 'secrets'
New-Item -ItemType Directory -Path $secretDir -Force | Out-Null

$runtimeEnvFile = Join-Path $repoRoot '.env.docker'
if (-not (Test-Path -LiteralPath $runtimeEnvFile)) {
    $runtimeLines = @(
        'APP_CORS_ORIGINS=http://localhost:5173',
        'FRONTEND_URL=http://localhost:5173',
        'DEMO_MODE=true',
        'JWT_COOKIE_SECURE=false'
    )
    [System.IO.File]::WriteAllText($runtimeEnvFile, ($runtimeLines -join [Environment]::NewLine), [System.Text.UTF8Encoding]::new($false))
}

function Get-UserSecret([string]$Name) {
    $value = [Environment]::GetEnvironmentVariable($Name, 'Process')
    if ([string]::IsNullOrWhiteSpace($value)) {
        $value = [Environment]::GetEnvironmentVariable($Name, 'User')
    }
    return $value
}
function Write-Secret([string]$Path, [string]$Value) {
    $utf8NoBom = [System.Text.UTF8Encoding]::new($false)
    [System.IO.File]::WriteAllText($Path, $Value.Trim(), $utf8NoBom)
}
foreach ($name in @('GOOGLE_CLIENT_ID', 'GOOGLE_CLIENT_SECRET')) {
    $path = Join-Path $secretDir (($name.ToLowerInvariant()) + '.txt')
    if ($ForceGoogle -or -not (Test-Path -LiteralPath $path)) {
        $value = Get-UserSecret $name
        if ([string]::IsNullOrWhiteSpace($value)) {
            throw "$name is missing from the current process and Windows user environment. No secret value was printed."
        }
        Write-Secret $path $value
    }
}
$jwtPath = Join-Path $secretDir 'jwt_secret.txt'
if ($RotateJwt -or -not (Test-Path -LiteralPath $jwtPath)) {
    $bytes = [byte[]]::new(48)
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    Write-Secret $jwtPath ([Convert]::ToBase64String($bytes))
}
Write-Output 'Docker runtime configuration and secret files are present. Secret values were not displayed.'