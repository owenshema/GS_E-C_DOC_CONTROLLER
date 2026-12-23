# Copies the accounts, documents and messages from the PostgreSQL on this computer into Docker.
# Run once, before the first "docker compose up". The original database and files are only read.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
Set-Location $root

function Assert-Success([string]$step) {
    if ($LASTEXITCODE -ne 0) { throw "$step failed (exit code $LASTEXITCODE)." }
}

$settings = @{}
foreach ($line in Get-Content .env) {
    if ($line -match '^([A-Z_]+)=(.*)$') { $settings[$Matches[1]] = $Matches[2].Trim() }
}
$user = $settings['DB_USERNAME']
if (-not $user) { $user = 'postgres' }

$pgDump = Get-ChildItem 'C:\Program Files\PostgreSQL\*\bin\pg_dump.exe' |
    Sort-Object { [int]$_.Directory.Parent.Name } | Select-Object -Last 1
if (-not $pgDump) { throw 'pg_dump.exe was not found under C:\Program Files\PostgreSQL.' }

docker compose up -d --wait db
Assert-Success 'Starting the Docker database'

$tables = docker compose exec -T db psql -U $user -d GSDOC_DB -Atc "select count(*) from pg_tables where schemaname = 'public'"
Assert-Success 'Checking the Docker database'
if ([int]"$tables" -ne 0) { throw 'The Docker database already contains data. Nothing was changed.' }

$dump = Join-Path $env:TEMP "gs-portal-$([guid]::NewGuid()).dump"
try {
    $env:PGPASSWORD = $settings['DB_PASSWORD']
    & $pgDump.FullName -h localhost -U $user -Fc -f $dump GSDOC_DB
    Assert-Success 'Exporting the current database'
    docker compose cp $dump db:/tmp/import.dump
    Assert-Success 'Copying the export'
    docker compose exec -T db pg_restore -U $user -d GSDOC_DB --no-owner --exit-on-error --single-transaction /tmp/import.dump
    Assert-Success 'Importing the database'
    docker compose exec -T db rm /tmp/import.dump
} finally {
    Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
    if (Test-Path $dump) { Remove-Item $dump }
}

if (Test-Path backend\uploads) {
    docker compose build backend
    Assert-Success 'Building the backend'
    docker compose run --rm --no-deps --user root -v "${root}\backend\uploads:/import:ro" --entrypoint sh backend -c 'cp -r /import/. /data/uploads/ && chown -R app:app /data/uploads'
    Assert-Success 'Copying the uploaded files'
}

Write-Host 'Import finished. Start the portal with: docker compose up -d --build'
