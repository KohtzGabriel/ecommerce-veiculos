[CmdletBinding()]
param(
    [string]$JavaHome = $env:JAVA_HOME
)

$ErrorActionPreference = 'Stop'
$version = '26.8.2'
$checksum = '987FADDC433A9BF72F219E3654BD02B7685621BC'
$runtimeRoot = Join-Path $env:LOCALAPPDATA 'Springs/Keycloak'
$keycloakHome = Join-Path $runtimeRoot "keycloak-$version"
$configFile = Join-Path $runtimeRoot 'local.json'
$backendEnv = Join-Path $PSScriptRoot '../backend/.env'
$baseUrl = 'http://localhost:8180'
$managementUrl = 'http://127.0.0.1:8180'

function New-LocalSecret {
    $bytes = New-Object byte[] 32
    $generator = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $generator.GetBytes($bytes) } finally { $generator.Dispose() }
    [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
}

if (-not $JavaHome -or -not (Test-Path -LiteralPath (Join-Path $JavaHome 'bin/java.exe'))) {
    throw 'Configure JAVA_HOME com o caminho do JDK 25 ou informe -JavaHome.'
}

New-Item -ItemType Directory -Path $runtimeRoot -Force | Out-Null
if (Test-Path -LiteralPath $configFile) {
    $settings = Get-Content -LiteralPath $configFile -Raw | ConvertFrom-Json
} else {
    $settings = [pscustomobject]@{
        databasePassword = New-LocalSecret
        bootstrapPassword = New-LocalSecret
        webSecret = New-LocalSecret
        serviceSecret = New-LocalSecret
    }
    $settings | ConvertTo-Json | Set-Content -LiteralPath $configFile -Encoding UTF8
}

$keycloakCommand = Join-Path $keycloakHome 'bin/kc.bat'
if (-not (Test-Path -LiteralPath $keycloakCommand)) {
    $archive = Join-Path $runtimeRoot "keycloak-$version.zip"
    if (-not (Test-Path -LiteralPath $archive)) {
        $source = "https://github.com/keycloak/keycloak/releases/download/$version/keycloak-$version.zip"
        & curl.exe --fail --silent --show-error --location --retry 2 --output "$archive.part" $source
        if ($LASTEXITCODE -ne 0) { throw 'Falha no download da distribuição oficial do Keycloak.' }
        Move-Item -LiteralPath "$archive.part" -Destination $archive
    }
    if ((Get-FileHash -LiteralPath $archive -Algorithm SHA1).Hash -ne $checksum) {
        throw 'O arquivo do Keycloak não corresponde ao checksum da versão oficial.'
    }
    & tar.exe -xf $archive -C $runtimeRoot
    if ($LASTEXITCODE -ne 0) { throw 'Não foi possível extrair a distribuição do Keycloak.' }
}

$databasePort = if ($env:POSTGRES_PORT) { [int]$env:POSTGRES_PORT } else { 5432 }
$databaseHost = '127.0.0.1'
$databaseUser = 'springs_keycloak'
$databaseName = 'springs_keycloak'
$env:PGCONNECT_TIMEOUT = '4'
$env:PGPASSWORD = $settings.databasePassword
$connection = @('-X', '-w', '-h', $databaseHost, '-p', $databasePort)
& psql.exe @connection -U $databaseUser -d $databaseName -Atqc 'SELECT 1' 2>$null | Out-Null
if ($LASTEXITCODE -ne 0) {
    if (-not $env:POSTGRES_USER -or -not $env:POSTGRES_PASSWORD) {
        throw 'Defina POSTGRES_USER e POSTGRES_PASSWORD com uma conta local que possa criar o banco dedicado.'
    }
    if ($settings.databasePassword -notmatch '^[A-Za-z0-9_-]{43}$') {
        throw 'O formato da senha local do banco do Keycloak é inválido.'
    }
    $env:PGPASSWORD = $env:POSTGRES_PASSWORD
    $sql = @'
SELECT 'CREATE ROLE springs_keycloak LOGIN PASSWORD ''__PASSWORD__'''
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'springs_keycloak') \gexec
SELECT 'CREATE DATABASE springs_keycloak OWNER springs_keycloak'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'springs_keycloak') \gexec
'@
    $sql.Replace('__PASSWORD__', $settings.databasePassword) |
        & psql.exe @connection -U $env:POSTGRES_USER -d postgres -q -v ON_ERROR_STOP=1
    if ($LASTEXITCODE -ne 0) { throw 'Não foi possível criar o banco dedicado ao Keycloak.' }
    $env:PGPASSWORD = $settings.databasePassword
    & psql.exe @connection -U $databaseUser -d $databaseName -Atqc 'SELECT 1' | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'A conta do banco dedicado não aceitou a configuração local.' }
}
$env:PGPASSWORD = $null

$themeRoot = Join-Path $keycloakHome 'themes'
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'themes/springs') -Destination $themeRoot -Recurse -Force

$pidPath = Join-Path $runtimeRoot 'keycloak.pid'
$discoveryUrl = "$managementUrl/realms/master/.well-known/openid-configuration"
$keycloakProcess = $null
if (Test-Path -LiteralPath $pidPath) {
    $keycloakPid = Get-Content -LiteralPath $pidPath -ErrorAction SilentlyContinue
    if ($keycloakPid -match '^\d+$') {
        $keycloakProcess = Get-CimInstance Win32_Process -Filter "ProcessId=$keycloakPid" -ErrorAction SilentlyContinue |
            Where-Object { $_.CommandLine -like "*$keycloakCommand*" }
    }
}

if (-not $keycloakProcess) {
    $port = Get-NetTCPConnection -LocalPort 8180 -State Listen -ErrorAction SilentlyContinue
    if ($port) { throw 'A porta 8180 já está ocupada por outro processo.' }

    $env:JAVA_HOME = $JavaHome
    $env:KC_DB = 'postgres'
    $env:KC_DB_URL = 'jdbc:postgresql://{0}:{1}/{2}' -f $databaseHost, $databasePort, $databaseName
    $env:KC_DB_USERNAME = $databaseUser
    $env:KC_DB_PASSWORD = $settings.databasePassword
    $env:KC_HTTP_HOST = '127.0.0.1'
    $env:KC_HTTP_PORT = '8180'
    $env:KC_HOSTNAME = $baseUrl
    $env:KC_BOOTSTRAP_ADMIN_USERNAME = 'springs-local-admin'
    $env:KC_BOOTSTRAP_ADMIN_PASSWORD = $settings.bootstrapPassword
    $env:KC_SPI_THEME__CACHE_THEMES = 'false'
    $env:KC_SPI_THEME__CACHE_TEMPLATES = 'false'
    $env:KC_SPI_THEME__STATIC_MAX_AGE = '-1'
    $startArguments = '/d /c ""{0}" start-dev"' -f $keycloakCommand
    $keycloakProcess = Start-Process -FilePath $env:ComSpec -ArgumentList $startArguments -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput (Join-Path $runtimeRoot 'keycloak.stdout.log') `
        -RedirectStandardError (Join-Path $runtimeRoot 'keycloak.stderr.log')
    $keycloakProcess.Id | Set-Content -LiteralPath $pidPath
    $env:KC_DB_PASSWORD = $null
    $env:KC_BOOTSTRAP_ADMIN_PASSWORD = $null
}

$ready = $false
for ($attempt = 0; $attempt -lt 60 -and -not $ready; $attempt++) {
    try {
        $ready = (Invoke-RestMethod -Uri $discoveryUrl -TimeoutSec 2).issuer -eq "$baseUrl/realms/master"
    } catch {
        Start-Sleep -Seconds 1
    }
}
if (-not $ready) { throw "O Keycloak não iniciou. Consulte os logs em $runtimeRoot." }

& (Join-Path $PSScriptRoot 'Configure-Realm.ps1') -BaseUrl $managementUrl -Settings $settings

$applicationSettings = [ordered]@{
    SPRINGS_KEYCLOAK_URL = $baseUrl
    SPRINGS_KEYCLOAK_REALM = 'springs'
    SPRINGS_KEYCLOAK_CLIENT_SECRET = $settings.webSecret
    SPRINGS_KEYCLOAK_ADMIN_CLIENT_ID = 'springs-admin'
    SPRINGS_KEYCLOAK_ADMIN_CLIENT_SECRET = $settings.serviceSecret
}
$backendLines = if (Test-Path -LiteralPath $backendEnv) { @(Get-Content -LiteralPath $backendEnv) } else { @() }
$backendEntries = @($backendLines)
foreach ($name in $applicationSettings.Keys) {
    $prefix = "^" + [regex]::Escape($name) + "="
    $backendEntries = @($backendEntries | Where-Object { $_ -notmatch $prefix })
    $backendEntries += "$name=$($applicationSettings[$name])"
}
$utf8WithoutBom = New-Object Text.UTF8Encoding($false)
[IO.File]::WriteAllLines([IO.Path]::GetFullPath($backendEnv), [string[]]$backendEntries, $utf8WithoutBom)

Write-Host "Keycloak $version iniciou em $baseUrl. Realm springs configurado."
Write-Host "Configuração do Quarkus gravada em backend/.env, fora do Git."
