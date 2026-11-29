[CmdletBinding()]
param(
    [switch]$Execute,
    [string]$ConfirmationCode,
    [string]$DatabaseFilePath
)

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$defaultDbFile = [IO.Path]::GetFullPath((Join-Path $projectRoot 'backend\data\bidglass.mv.db'))
$testRootPrefix = [IO.Path]::GetFullPath((Join-Path $env:TEMP 'BidGlassResetTest-'))
if ([string]::IsNullOrWhiteSpace($DatabaseFilePath)) {
    $dbFile = $defaultDbFile
    $isDefaultDb = $true
} else {
    $dbFile = [IO.Path]::GetFullPath($DatabaseFilePath)
    $isDefaultDb = $dbFile.Equals($defaultDbFile, [StringComparison]::OrdinalIgnoreCase)
    if (-not $isDefaultDb -and -not $dbFile.StartsWith($testRootPrefix, [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Custom database paths are allowed only inside a BidGlassResetTest-* directory under TEMP.'
    }
}
if (-not (Test-Path -LiteralPath $dbFile -PathType Leaf)) {
    throw "Database file not found: $dbFile"
}
if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    throw 'Java is required to run the H2 verification and reset.'
}
try {
    $listener = Get-NetTCPConnection -State Listen -LocalPort 8080 -ErrorAction SilentlyContinue
    if ($listener) { throw 'Stop the BidGlass backend on port 8080 before running the demo reset.' }
} catch {
    if ($_.Exception.Message -match 'Stop the BidGlass backend') { throw }
    $netstat = netstat -ano
    if ($netstat | Select-String -Pattern '^\s*TCP\s+.*:8080\s+.*LISTENING') {
        throw 'Stop the BidGlass backend on port 8080 before running the demo reset.'
    }
}

$seedPath = Join-Path $projectRoot 'reference\seed\auctions.json'
$seedAuctions = @(Get-Content -Raw -LiteralPath $seedPath | ConvertFrom-Json)
if ($seedAuctions.Count -ne 12) {
    throw "Expected exactly 12 seeded demo auctions in $seedPath; found $($seedAuctions.Count)."
}
$h2Root = Join-Path $env:USERPROFILE '.m2\repository\com\h2database\h2'
$h2Jar = Get-ChildItem -LiteralPath $h2Root -Filter 'h2-*.jar' -Recurse -File |
    Sort-Object { [Version]($_.BaseName -replace '^h2-', '') } -Descending |
    Select-Object -First 1 -ExpandProperty FullName
if (-not $h2Jar) { throw "H2 driver JAR not found under $h2Root. Run the backend Maven tests first." }

$dbBase = $dbFile -replace '\.mv\.db$', ''
$jdbcReadOnly = "jdbc:h2:file:$($dbBase.Replace('\','/'));ACCESS_MODE_DATA=r"
$jdbcWritable = "jdbc:h2:file:$($dbBase.Replace('\','/'))"
$titles = @($seedAuctions | ForEach-Object { "'" + $_.title.Replace("'", "''") + "'" })
$titleList = $titles -join ','
$adminOwnedWhere = "a.title IN ($titleList) AND a.created_by_id = (SELECT id FROM users WHERE LOWER(email)='admin@bidglass.local')"

function Invoke-H2Query([string]$Sql, [string]$Url) {
    $args = @('-cp', $h2Jar, 'org.h2.tools.Shell', '-url', $Url, '-user', 'sa', '-password', '', '-sql', $Sql)
    $output = & java @args 2>&1
    if ($LASTEXITCODE -ne 0) { throw "H2 query failed: $($output -join [Environment]::NewLine)" }
    return ($output -join [Environment]::NewLine)
}

$preflightSql = @"
SELECT CASE WHEN COUNT(*) = 12 AND COUNT(DISTINCT a.title) = 12 THEN 12 ELSE -1 END AS MATCHED
FROM auctions a JOIN users u ON u.id = a.created_by_id
WHERE a.title IN ($titleList) AND LOWER(u.email) = 'admin@bidglass.local'
"@
$preflight = Invoke-H2Query $preflightSql $jdbcReadOnly
if (-not ($preflight -match '(?m)^\s*12\s*$')) {
    throw 'Safety check failed: the database must contain exactly one admin-owned row for each of the 12 seeded titles. No changes were made.'
}

$previewSql = @"
SELECT a.id, a.title, a.status,
       (SELECT COUNT(*) FROM bids b WHERE b.auction_id = a.id) AS BID_COUNT,
       (SELECT COUNT(*) FROM payment_sessions p WHERE p.auction_id = a.id) AS PAYMENT_COUNT
FROM auctions a JOIN users u ON u.id = a.created_by_id
WHERE a.title IN ($titleList) AND LOWER(u.email) = 'admin@bidglass.local'
ORDER BY a.id
"@
Write-Output "Reset preview for $($seedAuctions.Count) seeded demo auctions:"
Write-Output (Invoke-H2Query $previewSql $jdbcReadOnly)

if (-not $Execute) {
    Write-Output 'Dry run only: the database was not changed.'
    Write-Output 'To execute after stopping the backend, pass -Execute -ConfirmationCode RESET-12-DEMO-AUCTIONS.'
    return
}
if ($ConfirmationCode -cne 'RESET-12-DEMO-AUCTIONS') {
    throw 'Execution refused. Supply -ConfirmationCode RESET-12-DEMO-AUCTIONS to confirm the twelve-auction reset.'
}

# Make a fresh byte-verified backup before executing any mutating SQL.
$backupStamp = Get-Date -Format 'yyyyMMdd-HHmmss-fff'
$backupFile = Join-Path (Split-Path -Parent $dbFile) "backup-bidglass-before-demo-reset-$backupStamp.mv.db"
Copy-Item -LiteralPath $dbFile -Destination $backupFile
$sourceHash = (Get-FileHash -LiteralPath $dbFile -Algorithm SHA256).Hash
$backupHash = (Get-FileHash -LiteralPath $backupFile -Algorithm SHA256).Hash
if ($sourceHash -ne $backupHash) {
    throw "Backup verification failed. No reset was attempted. Backup candidate: $backupFile"
}
Write-Output "Verified database backup: $backupFile (SHA-256 $backupHash)"

$now = [DateTimeOffset]::UtcNow
$sqlLines = [Collections.Generic.List[string]]::new()
$sqlLines.Add('SET AUTOCOMMIT FALSE;')
$sqlLines.Add("DELETE FROM payment_sessions WHERE auction_id IN (SELECT a.id FROM auctions a JOIN users u ON u.id=a.created_by_id WHERE $adminOwnedWhere);")
$sqlLines.Add("DELETE FROM bids WHERE auction_id IN (SELECT a.id FROM auctions a JOIN users u ON u.id=a.created_by_id WHERE $adminOwnedWhere);")
$sqlLines.Add("DELETE FROM auto_bids WHERE auction_id IN (SELECT a.id FROM auctions a JOIN users u ON u.id=a.created_by_id WHERE $adminOwnedWhere);")
foreach ($lot in $seedAuctions) {
    $title = $lot.title.Replace("'", "''")
    $image = ([string]$lot.imageUrl).Replace("'", "''")
    $start = $now.AddMinutes([double]$lot.startsInMinutes)
    $end = $start.AddDays([double]$lot.durationDays)
    $startSql = $start.ToString("yyyy-MM-dd'T'HH:mm:ss.fffffffzzz", [Globalization.CultureInfo]::InvariantCulture)
    $endSql = $end.ToString("yyyy-MM-dd'T'HH:mm:ss.fffffffzzz", [Globalization.CultureInfo]::InvariantCulture)
    $sqlLines.Add("UPDATE auctions SET current_price=start_price, start_time=TIMESTAMP WITH TIME ZONE '$startSql', end_time=TIMESTAMP WITH TIME ZONE '$endSql', status='LIVE', highest_bidder_id=NULL, winner_id=NULL, image_url='$image' WHERE title='$title' AND created_by_id=(SELECT id FROM users WHERE LOWER(email)='admin@bidglass.local');")
}
$sqlLines.Add('COMMIT;')
$sqlFile = Join-Path $env:TEMP "bidglass-reset-$([guid]::NewGuid().ToString('N')).sql"
$utf8NoBom = [System.Text.UTF8Encoding]::new($false)
[IO.File]::WriteAllText($sqlFile, ($sqlLines -join [Environment]::NewLine), $utf8NoBom)
try {
    $runArgs = @('-cp', $h2Jar, 'org.h2.tools.RunScript', '-url', $jdbcWritable, '-user', 'sa', '-password', '', '-script', $sqlFile)
    $runOutput = & java @runArgs 2>&1
    if ($LASTEXITCODE -ne 0) { throw "Reset SQL failed. Restore from the verified backup if needed. $($runOutput -join [Environment]::NewLine)" }
} finally {
    Remove-Item -LiteralPath $sqlFile -Force -ErrorAction SilentlyContinue
}

$verifySql = @"
SELECT CASE WHEN
    (SELECT COUNT(*) FROM auctions a JOIN users u ON u.id=a.created_by_id WHERE a.title IN ($titleList) AND LOWER(u.email)='admin@bidglass.local' AND a.status='LIVE') = 12
    AND (SELECT COUNT(*) FROM bids b WHERE b.auction_id IN (SELECT a.id FROM auctions a JOIN users u ON u.id=a.created_by_id WHERE $adminOwnedWhere)) = 0
    AND (SELECT COUNT(*) FROM payment_sessions p WHERE p.auction_id IN (SELECT a.id FROM auctions a JOIN users u ON u.id=a.created_by_id WHERE $adminOwnedWhere)) = 0
    AND (SELECT COUNT(*) FROM auto_bids ab WHERE ab.auction_id IN (SELECT a.id FROM auctions a JOIN users u ON u.id=a.created_by_id WHERE $adminOwnedWhere)) = 0
THEN 'OK' ELSE 'FAIL' END AS RESET_VERIFIED
"@
$verification = Invoke-H2Query $verifySql $jdbcReadOnly
if (-not ($verification -match '(?m)^\s*OK\s*$')) {
    throw "Post-reset verification failed. Preserve the database and restore from: $backupFile"
}
Write-Output 'Reset verified: 12 live auctions; zero bids, payment sessions, or auto-bids for those auctions.'
Write-Output 'Demo and Google-authenticated users, other auctions, watches, and prior backups were not modified.'
