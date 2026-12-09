# Windows PowerShell 5.1 / PowerShell 7. Local development only.
[CmdletBinding()]
param([ValidateSet('Setup','Start','DbTest','Perf','Ai','AiCheck','StartDev','StartTest','StartProd','Key')][string]$Mode = 'Setup')
$ErrorActionPreference = 'Stop'
# Windows PowerShell 5.1 decodes captured native output using Console.OutputEncoding.
# Set this before running any Java, Maven, Docker or Ollama command.
$utf8 = New-Object System.Text.UTF8Encoding($false)
[Console]::InputEncoding = $utf8
[Console]::OutputEncoding = $utf8
$OutputEncoding = $utf8
# Keep the Maven JVM in UTF-8 too (process-only, preserving existing options).
$env:MAVEN_OPTS = ($env:MAVEN_OPTS + ' -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8').Trim()
$root = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $root
$logs = Join-Path $root 'logs'
New-Item -ItemType Directory -Force -Path $logs | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$script:logFile = Join-Path $logs "$($Mode.ToLowerInvariant())-$stamp.log"

function Say([string]$message) {
    Write-Host $message
    Add-Content -LiteralPath $script:logFile -Value $message -Encoding UTF8
}
function Native([string]$exe, [string[]]$arguments) {
    # Windows PowerShell 5.1 may wrap native stderr in ErrorRecords. A native
    # command's real exit code, not stderr text, determines success.
    $ErrorActionPreference = 'Continue'
    & $exe @arguments 2>&1 | ForEach-Object {
        $line = [string]$_
        Write-Host $line
        Add-Content -LiteralPath $script:logFile -Value $line -Encoding UTF8
    }
    $code = $LASTEXITCODE
    if ($code -ne 0) { throw "Command failed ($code): $exe $($arguments[0])" }
}
function Capture([string]$exe, [string[]]$arguments) {
    $ErrorActionPreference = 'Continue'
    $result = & $exe @arguments 2>$null
    if ($LASTEXITCODE -ne 0) { throw "Command failed: $exe $($arguments[0])" }
    return $result
}
function Refresh-Path {
    # Keep process-only entries; append newly installed machine/user entries.
    $paths = @($env:Path, [Environment]::GetEnvironmentVariable('Path','Machine'),
        [Environment]::GetEnvironmentVariable('Path','User'))
    $env:Path = (($paths -join ';') -split ';' | Where-Object { $_ } | Select-Object -Unique) -join ';'
}
function Install-Package([string]$id) {
    if (-not (Get-Command winget.exe -ErrorAction SilentlyContinue)) {
        throw "Missing $id. Install Microsoft App Installer/WinGet, or install the tool manually, then rerun setup.cmd."
    }
    Say "[INSTALL] $id (WinGet; Windows may request administrator approval)."
    Native 'winget.exe' @('install','--id',$id,'--exact','--source','winget',
        '--accept-package-agreements','--accept-source-agreements')
    Refresh-Path
}
function Find-Jdk([int]$major) {
    $homes = @($env:JAVA_HOME, [Environment]::GetEnvironmentVariable('JAVA_HOME','Machine'),
        [Environment]::GetEnvironmentVariable('JAVA_HOME','User'))
    $onPath = Get-Command javac.exe -ErrorAction SilentlyContinue
    if ($onPath) { $homes += Split-Path -Parent (Split-Path -Parent $onPath.Source) }
    foreach ($base in @($env:ProgramFiles, ${env:ProgramFiles(x86)}, (Join-Path $env:LOCALAPPDATA 'Programs'))) {
        if (-not $base) { continue }
        foreach ($vendor in @('Eclipse Adoptium','Java','Microsoft','Amazon Corretto','Zulu','BellSoft')) {
            $dir = Join-Path $base $vendor
            if (Test-Path -LiteralPath $dir) {
                $homes += @(Get-ChildItem -LiteralPath $dir -Directory -ErrorAction SilentlyContinue | ForEach-Object FullName)
            }
        }
    }
    foreach ($jdkHome in ($homes | Where-Object { $_ } | Select-Object -Unique)) {
        $javac = Join-Path $jdkHome 'bin\javac.exe'
        if (-not (Test-Path -LiteralPath $javac)) { continue }
        try { $version = (Capture $javac @('-version')) -join ' ' } catch { continue }
        if ($version -match "^javac\s+$major(?:\.|\s|$)" -and (Test-Path -LiteralPath (Join-Path $jdkHome 'bin\java.exe'))) {
            return $jdkHome
        }
    }
    return $null
}
function Ensure-Jdk {
    [xml]$pom = Get-Content -LiteralPath (Join-Path $root 'pom.xml') -Raw
    $major = [int]$pom.project.properties.'java.version'
    $jdkHome = Find-Jdk $major
    if (-not $jdkHome) {
        Install-Package "EclipseAdoptium.Temurin.$major.JDK"
        $jdkHome = Find-Jdk $major
    }
    if (-not $jdkHome) { throw "JDK $major not found after installation. Restart the terminal or set JAVA_HOME to its installation directory." }
    $env:JAVA_HOME = $jdkHome
    $env:Path = (Join-Path $jdkHome 'bin') + ';' + $env:Path
    Say "[OK] JAVA_HOME=$jdkHome"
    Native (Join-Path $jdkHome 'bin\java.exe') @('-version')
    Native (Join-Path $jdkHome 'bin\javac.exe') @('-version')
}
function Local-EnvValue([string]$name) {
    $entry = Get-Content -LiteralPath (Join-Path $root '.env') | Where-Object { $_ -match ('^' + [regex]::Escape($name) + '=') } | Select-Object -Last 1
    if ($entry) { return ($entry.Substring($name.Length+1)).Trim().Trim('"').Trim("'") }
    return ''
}
function Set-LocalEnvValue([string]$name, [string]$value) {
    if ($name -notmatch '^[A-Z0-9_]+$' -or $value -match '[\r\n]') { throw 'Invalid local configuration value.' }
    $file = Join-Path $root '.env'
    $content = Get-Content -LiteralPath $file -Raw
    $content = [regex]::Replace($content, ('(?m)^' + [regex]::Escape($name) + '=[^\r\n]*(?:\r?\n|$)'), '')
    $content = $content.TrimEnd() + "`r`n$name=$value`r`n"
    [IO.File]::WriteAllText($file, $content, (New-Object System.Text.UTF8Encoding($false)))
}
function Ensure-EnvFile {
    $file = Join-Path $root '.env'
    if (-not (Test-Path -LiteralPath $file)) {
        $text = Get-Content -LiteralPath (Join-Path $root '.env.example') -Raw
        [IO.File]::WriteAllText($file, $text, (New-Object System.Text.UTF8Encoding($false)))
    }
    # Each extraction owns its own DB stack. A copied .env cannot attach to a
    # previous extraction's database. Repeated launches of this root keep data.
    $sha = [Security.Cryptography.SHA256]::Create()
    try {
        $rootHash = ([BitConverter]::ToString($sha.ComputeHash([Text.Encoding]::UTF8.GetBytes([IO.Path]::GetFullPath($root).ToLowerInvariant())))).Replace('-','').ToLowerInvariant()
    } finally { $sha.Dispose() }
    $stack = Local-EnvValue 'DB_STACK_NAME'
    if ($stack -notmatch '^korepetavimo-v9-[a-f0-9]{24}$' -or (Local-EnvValue 'DB_STACK_ROOT') -ne $rootHash) {
        $stack = 'korepetavimo-v9-' + [Guid]::NewGuid().ToString('N').Substring(0,24)
        Set-LocalEnvValue 'DB_STACK_NAME' $stack
        Set-LocalEnvValue 'DB_NAME' 'korepetavimas'
        Set-LocalEnvValue 'DB_USER' 'postgres'
        Set-LocalEnvValue 'DB_PASSWORD' ([Guid]::NewGuid().ToString('N') + [Guid]::NewGuid().ToString('N'))
        Set-LocalEnvValue 'DB_PORT' '0'
        # Write the identity last, so an interrupted initialization cannot be reused.
        Set-LocalEnvValue 'DB_STACK_ROOT' $rootHash
        Say '[OK] Created NEW isolated database identity and credentials. Previous stacks and volumes are untouched.'
    } else {
        Say '[OK] Reusing only this folder''s own isolated database identity.'
    }
    foreach ($name in @('DB_STACK_NAME','DB_STACK_ROOT','DB_NAME','DB_USER','DB_PASSWORD','DB_PORT')) {
        [Environment]::SetEnvironmentVariable($name,(Local-EnvValue $name),'Process')
    }
    if (-not $env:DB_NAME -or -not $env:DB_USER -or -not $env:DB_PASSWORD) { throw 'Incomplete local database configuration.' }
    # Prefer this distribution's local .env, not inherited credentials.
    [Environment]::SetEnvironmentVariable('GROQ_API_KEY',(Local-EnvValue 'GROQ_API_KEY'),'Process')
    Initialize-GroqDefault
    Say "[DB] Isolated Compose project: $stack"
}
function Compose-Arguments([string[]]$arguments) {
    return @('compose','--project-name',$env:DB_STACK_NAME,'--project-directory',$root,
        '--env-file',(Join-Path $root '.env'),'-f',(Join-Path $root 'compose.yaml')) + $arguments
}
function Compose-Native([string]$docker, [string[]]$arguments) {
    Native $docker (Compose-Arguments $arguments)
}
function Compose-Capture([string]$docker, [string[]]$arguments) {
    return Capture $docker (Compose-Arguments $arguments)
}
function Find-Docker {
    $command = Get-Command docker.exe -ErrorAction SilentlyContinue
    if ($command) { return $command.Source }
    foreach ($candidate in @((Join-Path $env:ProgramFiles 'Docker\Docker\resources\bin\docker.exe'),
        (Join-Path $env:LOCALAPPDATA 'Programs\DockerDesktop\resources\bin\docker.exe'))) {
        if (Test-Path -LiteralPath $candidate) { return $candidate }
    }
    return $null
}
function Docker-Ready([string]$docker) {
    try { $null = Capture $docker @('info','--format','{{.ServerVersion}}'); return $true }
    catch { return $false }
}
function Ensure-Docker([switch]$SkipCompose) {
    $docker = Find-Docker
    if (-not $docker) {
        Install-Package 'Docker.DockerDesktop'
        $docker = Find-Docker
    }
    if (-not $docker) { throw 'Docker not found. Restart Windows if the installer requires it, start Docker Desktop and rerun setup.cmd.' }
    $context = (Capture $docker @('context','show')) -join ''
    $endpoint = (Capture $docker @('context','inspect',$context,'--format','{{.Endpoints.docker.Host}}')) -join ''
    if ($env:DOCKER_HOST -or $endpoint -notmatch '^npipe://') {
        throw 'A custom/remote Docker endpoint is configured. Select the local Docker Desktop context and unset DOCKER_HOST before running this local development script.'
    }
    if (-not (Docker-Ready $docker)) {
        foreach ($desktop in @((Join-Path $env:ProgramFiles 'Docker\Docker\Docker Desktop.exe'),
            (Join-Path $env:LOCALAPPDATA 'Programs\DockerDesktop\Docker Desktop.exe'))) {
            if (Test-Path -LiteralPath $desktop) { Start-Process -FilePath $desktop; break }
        }
        Say '[CHECK] Waiting for Docker Desktop engine (up to 120 seconds). Complete any first-run prompts.'
        $until = (Get-Date).AddSeconds(120)
        while ((Get-Date) -lt $until -and -not (Docker-Ready $docker)) { Start-Sleep -Seconds 3 }
        if (-not (Docker-Ready $docker)) { throw 'Docker engine not ready. Open Docker Desktop, check WSL 2/virtualization or restart Windows, then rerun setup.cmd.' }
    }
    $os = (Capture $docker @('info','--format','{{.OSType}}')) -join ''
    if ($os -ne 'linux') { throw 'Switch Docker Desktop to Linux containers.' }
    Native $docker @('--version')
    Native $docker @('compose','version')
    if ($SkipCompose) { return $docker }
    # Do not print compose configuration (it contains secrets).
    Compose-Native $docker @('config','--quiet')
    Compose-Native $docker @('up','-d','--wait','--wait-timeout','120')
    Compose-Native $docker @('ps')
    return $docker
}
function Maven([string[]]$arguments) {
    Native (Join-Path $root 'mvnw.cmd') $arguments
}
function Test-LocalDbAuth([string]$docker) {
    # pg_isready is a readiness probe, not a password verification.
    try {
        $null = Compose-Capture $docker @('exec','-T','postgres','sh','-c',
            'export PGUSER=$POSTGRES_USER PGDATABASE=$POSTGRES_DB PGPASSWORD=$POSTGRES_PASSWORD; exec psql -w -h postgres -Atqc ''SELECT 1''')
        Say '[PASS] Development database TCP authentication inside Docker.'
        return $true
    } catch {
        Say '[WARNING] This folder''s isolated DB rejected authentication. No other database was modified.'
        return $false
    }
}
function Set-LocalDatasource([string]$docker) {
    # Verify the exact isolated container and use credentials from THIS .env.
    $db = Local-EnvValue 'DB_NAME'
    $user = Local-EnvValue 'DB_USER'
    $password = Local-EnvValue 'DB_PASSWORD'
    $container = (Compose-Capture $docker @('ps','-q','postgres')) -join ''
    if (-not $container) { throw 'Isolated PostgreSQL container not found.' }
    $labels = ((Capture $docker @('inspect','--format','{{json .Config.Labels}}',$container)) -join '') | ConvertFrom-Json
    $actualStack = $labels.'com.docker.compose.project'
    if ($actualStack -ne $env:DB_STACK_NAME) { throw 'Unexpected Docker project identity. Refusing to connect to another database.' }
    $binding = (Compose-Capture $docker @('port','postgres','5432')) -join ''
    if ($binding -notmatch '^127\.0\.0\.1:(\d+)$') { throw 'Expected a local IPv4 PostgreSQL port binding.' }
    $port = [int]$Matches[1]
    if ($port -lt 1 -or $port -gt 65535 -or -not $db -or -not $user -or -not $password) { throw 'Invalid isolated database connection settings.' }
    Set-LocalEnvValue 'DB_PORT' ([string]$port)
    $env:DB_PORT = [string]$port
    $url = "jdbc:postgresql://127.0.0.1:$port/$([Uri]::EscapeDataString($db))"
    # Explicit high-priority Spring properties avoid localhost IPv6 resolution,
    # stale inherited datasource variables and .env parser differences.
    $env:SPRING_DATASOURCE_URL = $url
    $env:SPRING_DATASOURCE_USERNAME = $user
    $env:SPRING_DATASOURCE_PASSWORD = $password
    $env:SPRING_FLYWAY_URL = $url
    $env:SPRING_FLYWAY_USER = $user
    $env:SPRING_FLYWAY_PASSWORD = $password
    $env:SPRING_DEVTOOLS_RESTART_ENABLED = 'false'
    $env:SPRING_CONFIG_LOCATION = 'classpath:/application.properties'
    $env:SPRING_CONFIG_IMPORT = 'optional:file:./.env[.properties]'
    [Environment]::SetEnvironmentVariable('SPRING_APPLICATION_JSON',$null,'Process')
    Say "[DB] Application will use isolated Docker project $actualStack, IPv4 port $port; credentials not logged."
}
function App-Jar {
    $file = Join-Path $root 'target/korepetavimo-sistema-0.0.1-SNAPSHOT.jar'
    if (-not (Test-Path -LiteralPath $file)) { throw 'Packaged Spring Boot JAR not found.' }
    return $file
}
function Test-HostDb {
    # Probe the exact JDBC URL from Windows with the packaged PostgreSQL driver.
    # No password on the command line; remove the extracted driver afterwards.
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = [IO.Compression.ZipFile]::OpenRead((App-Jar))
    $driver = Join-Path $root ('target/pg-probe-' + [Guid]::NewGuid().ToString('N') + '.jar')
    try {
        $entry = @($archive.Entries | Where-Object { $_.FullName -match '^BOOT-INF/lib/postgresql-[^/]+\.jar$' })
        if ($entry.Count -ne 1) { throw 'Expected one packaged PostgreSQL JDBC driver.' }
        [IO.Compression.ZipFileExtensions]::ExtractToFile($entry[0], $driver, $false)
        $java = Join-Path $env:JAVA_HOME 'bin\java.exe'
        Native $java @('--class-path',$driver,(Join-Path $root 'scripts/DbConnectivityProbe.java'))
    } finally {
        $archive.Dispose()
        if (Test-Path -LiteralPath $driver) { Remove-Item -LiteralPath $driver -Force }
    }
}
function Test-Postgres([string]$docker) {
    # Separate temporary server: never depend on or modify the development DB.
    $suffix = [Guid]::NewGuid().ToString('N')
    $container = "korepetavimo-pgtest-$suffix"
    $db = 'ai_test'
    $user = 'postgres'
    $password = [Guid]::NewGuid().ToString('N') + [Guid]::NewGuid().ToString('N')
    $remote = '/tmp/ai_test_migration.sql'
    $saved = @{}
    foreach ($key in @('AI_PG_TEST_URL','AI_PG_TEST_USER','AI_PG_TEST_PASSWORD','POSTGRES_PASSWORD')) {
        $saved[$key] = [Environment]::GetEnvironmentVariable($key,'Process')
    }
    $started = $false
    try {
        Say '[TEST] Starting a separate temporary pgvector server (random local port; no development volume).'
        $env:POSTGRES_PASSWORD = $password
        # Pass secret by environment variable name, not command line value or log.
        Native $docker @('run','--detach','--rm','--name',$container,'--publish','127.0.0.1::5432',
            '--env','POSTGRES_USER=postgres','--env','POSTGRES_DB=ai_test','--env','POSTGRES_PASSWORD',
            'pgvector/pgvector:0.8.7-pg17-trixie')
        $started = $true
        [Environment]::SetEnvironmentVariable('POSTGRES_PASSWORD',$saved['POSTGRES_PASSWORD'],'Process')
        $ready = $false
        $until = (Get-Date).AddSeconds(120)
        while ((Get-Date) -lt $until) {
            try {
                $null = Capture $docker @('exec',$container,'sh','-c',
                    'export PGUSER=$POSTGRES_USER PGDATABASE=$POSTGRES_DB PGPASSWORD=$POSTGRES_PASSWORD; exec psql -w -h 127.0.0.1 -Atqc ''SELECT 1''')
                $ready = $true
                break
            } catch { Start-Sleep -Seconds 2 }
        }
        if (-not $ready) { throw 'Temporary PostgreSQL server did not become ready with authenticated TCP connection.' }
        $binding = (Capture $docker @('port',$container,'5432/tcp')) -join ''
        if ($binding -notmatch '^127\.0\.0\.1:(\d+)$') { throw 'Unexpected temporary database port binding.' }
        $port = [int]$Matches[1]
        Say "[PASS] Temporary PostgreSQL authentication; local port $port."
        $migrations = Get-ChildItem -LiteralPath 'src/main/resources/db/migration' -Filter 'V*__*.sql' |
            Sort-Object { [int]($_.Name -replace '^V(\d+)__.*$','$1') }
        foreach ($migration in $migrations) {
            Say "[MIGRATION] $($migration.Name)"
            Native $docker @('cp',"src/main/resources/db/migration/$($migration.Name)","${container}:$remote")
            Native $docker @('exec',$container,'psql','-U',$user,'-d',$db,'-v','ON_ERROR_STOP=1','-f',$remote)
        }
        $env:AI_PG_TEST_URL = "jdbc:postgresql://127.0.0.1:$port/$db"
        $env:AI_PG_TEST_USER = $user
        $env:AI_PG_TEST_PASSWORD = $password
        $report = Join-Path $root 'target/surefire-reports/TEST-lt.ispk.korepetavimosistema.ai.AiPgVectorTest.xml'
        if (Test-Path -LiteralPath $report) { Remove-Item -LiteralPath $report }
        Maven @('-B','-ntp','-Dtest=AiPgVectorTest','-Dsurefire.failIfNoSpecifiedTests=true','test')
        if (-not (Test-Path -LiteralPath $report)) { throw 'PostgreSQL test report not found.' }
        [xml]$result = Get-Content -LiteralPath $report -Raw
        if ([int]$result.testsuite.tests -lt 4 -or [int]$result.testsuite.skipped -gt 0 -or
            [int]$result.testsuite.failures -gt 0 -or [int]$result.testsuite.errors -gt 0) {
            throw 'PostgreSQL test was skipped or failed.'
        }
        Say '[PASS] PostgreSQL migrations and all four AiPgVectorTest cases (temporary server).'
    } finally {
        foreach ($key in $saved.Keys) { [Environment]::SetEnvironmentVariable($key,$saved[$key],'Process') }
        if ($started) {
            try { Native $docker @('rm','-f','-v',$container) }
            catch { Say "[WARNING] Temporary container cleanup failed: $container. Development data was not touched." }
        }
    }
}
function Ensure-K6 {
    $k6 = Get-Command k6.exe -ErrorAction SilentlyContinue
    if (-not $k6) {
        Install-Package 'GrafanaLabs.k6'
        $k6 = Get-Command k6.exe -ErrorAction SilentlyContinue
    }
    if (-not $k6) { throw 'k6 not found after installation. Restart the terminal and rerun setup.cmd perf.' }
    Native $k6.Source @('version')
}
function Env-Value([string]$name) {
    $existing = [Environment]::GetEnvironmentVariable($name,'Process')
    if ($existing) { return $existing }
    $entry = Get-Content -LiteralPath (Join-Path $root '.env') | Where-Object { $_ -match ('^' + [regex]::Escape($name) + '=') } | Select-Object -Last 1
    if ($entry) { return ($entry.Substring($name.Length+1)).Trim().Trim('"').Trim("'") }
    return ''
}
function Ensure-Ollama([switch]$EmbeddingOnly, [switch]$AllowChatFailure) {
    $ollama = Get-Command ollama.exe -ErrorAction SilentlyContinue
    if (-not $ollama) {
        Install-Package 'Ollama.Ollama'
        $ollama = Get-Command ollama.exe -ErrorAction SilentlyContinue
    }
    if (-not $ollama) {
        $candidate = Join-Path $env:LOCALAPPDATA 'Programs\Ollama\ollama.exe'
        if (Test-Path -LiteralPath $candidate) { $ollama = Get-Command $candidate }
    }
    if (-not $ollama) { throw 'Ollama not found. Restart terminal and run setup.cmd ai again.' }
    $ready = $false
    try { $null = Invoke-RestMethod 'http://localhost:11434/api/tags' -TimeoutSec 3; $ready = $true } catch { Say '[AI] Starting local Ollama server.' }
    if (-not $ready) {
        Start-Process -FilePath $ollama.Source -ArgumentList 'serve' -WindowStyle Hidden
        for ($i=0; $i -lt 20; $i++) {
            try { $null = Invoke-RestMethod 'http://localhost:11434/api/tags' -TimeoutSec 3; $ready = $true; break } catch { Start-Sleep -Seconds 2 }
        }
    }
    if (-not $ready) { throw 'Ollama server not ready. Open Ollama manually and rerun setup.cmd ai.' }
    $models = @('qwen3-embedding:0.6b')
    if (-not $EmbeddingOnly) { $models += 'qwen3:8b' }
    foreach ($model in $models) {
        $tags = Invoke-RestMethod 'http://localhost:11434/api/tags' -TimeoutSec 5
        if (@($tags.models | Where-Object { $_.name -eq $model }).Count -eq 0) {
            Say "[AI] Downloading $model."
            try { Native $ollama.Source @('pull',$model) }
            catch {
                if ($AllowChatFailure -and $model -eq 'qwen3:8b') {
                    Say '[WARNING] Local chat model unavailable; configured Groq fallback can serve chat requests.'
                } else { throw }
            }
        }
    }
    Native $ollama.Source @('list')
    Say '[AI] Warming local embedding model with synthetic input.'
    try {
        $body = @{model='qwen3-embedding:0.6b';input='Synthetic embedding warmup';keep_alive='15m'} | ConvertTo-Json -Compress
        $result = Invoke-RestMethod -Uri 'http://localhost:11434/api/embed' -Method Post -ContentType 'application/json' -Body $body -TimeoutSec 60
        if (@($result.embeddings[0]).Count -ne 1024) { throw 'Unexpected embedding dimension.' }
        Say '[PASS] Local embedding warmup (1024 dimensions).'
    } catch { Say '[WARNING] Embedding warmup failed; base app can start, indexing will retry.' }
}
function Initialize-GroqDefault {
    # The optional private code file is not tracked by Git. Existing valid keys win.
    $configured = Env-Value 'GROQ_API_KEY'
    if ($configured -and $configured -notin @('replace-me','missing-api-key')) { return }
    $privateFile = Join-Path $PSScriptRoot 'groq-key.local.ps1'
    if (-not (Test-Path -LiteralPath $privateFile)) { return }
    $defaultKey = & $privateFile
    if ($defaultKey -notmatch '^gsk_[A-Za-z0-9_-]+$') { throw 'Invalid local Groq key format.' }
    $file = Join-Path $root '.env'
    $content = Get-Content -LiteralPath $file -Raw
    $content = [regex]::Replace($content, '(?m)^\s*GROQ_API_KEY=[^\r\n]*(?:\r?\n|$)', '')
    $content = $content.TrimEnd() + "`r`nGROQ_API_KEY=$defaultKey`r`n"
    [IO.File]::WriteAllText($file, $content, (New-Object System.Text.UTF8Encoding($false)))
    $env:GROQ_API_KEY = $defaultKey
    Say '[OK] Private local Groq default configured automatically (key not logged).'
}
function Require-GroqKey {
    $key = Env-Value 'GROQ_API_KEY'
    if (-not $key -or $key -in @('replace-me','missing-api-key')) {
        throw 'GROQ_API_KEY missing. Create a new key and add GROQ_API_KEY=... to .env; never commit or share the key.'
    }
    $env:GROQ_API_KEY = $key
    return $key
}
function Save-GroqKey {
    Ensure-EnvFile
    $secure = Read-Host 'Enter NEW Groq API key (hidden; stored only in local .env)' -AsSecureString
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try {
        $plain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
        if ($plain -notmatch '^gsk_[A-Za-z0-9_-]+$') { throw 'Invalid key format. Key not saved.' }
        $file = Join-Path $root '.env'
        $content = Get-Content -LiteralPath $file -Raw
        $content = [regex]::Replace($content, '(?m)^\s*GROQ_API_KEY=[^\r\n]*(?:\r?\n|$)', '')
        $content = $content.TrimEnd() + "`r`nGROQ_API_KEY=$plain`r`n"
        [IO.File]::WriteAllText($file, $content, (New-Object System.Text.UTF8Encoding($false)))
        Say '[PASS] Groq key stored in ignored local .env. Key not logged.'
    } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr); $secure.Dispose() }
}
function Check-AiKey {
    $key = Require-GroqKey
    $model = Env-Value 'AI_GROQ_CHAT_MODEL'
    if (-not $model) { $model = 'openai/gpt-oss-20b' }
    try {
        $body = @{model=$model;messages=@(@{role='user';content='Reply with OK only.'});max_completion_tokens=256;reasoning_effort='low'} | ConvertTo-Json -Depth 6 -Compress
        $result = Invoke-RestMethod -Uri 'https://api.groq.com/openai/v1/chat/completions' -Method Post -Headers @{Authorization="Bearer $key"} -ContentType 'application/json' -Body $body -TimeoutSec 20
        if (-not $result.choices[0].message.content) { throw 'Empty chat response.' }
        Say '[PASS] Groq chat connectivity confirmed (synthetic request).'
    } catch { throw 'Groq check failed. Verify key, quota, model access and network. No response body or key logged.' }
    try {
        $body = @{model='qwen3-embedding:0.6b';input='Synthetic connectivity check'} | ConvertTo-Json -Compress
        $result = Invoke-RestMethod -Uri 'http://localhost:11434/api/embed' -Method Post -ContentType 'application/json' -Body $body -TimeoutSec 60
        $dimensions = @($result.embeddings[0]).Count
        if ($dimensions -ne 1024) { throw 'Unexpected embedding dimension.' }
        Say "[PASS] Ollama embedding connectivity and $dimensions dimensions confirmed."
    } catch { throw 'Local embedding check failed. Run setup.cmd ai and verify Ollama is running.' }
}

try {
    Say "=== Korepetavimo sistema / $Mode ==="
    if ($Mode -eq 'Key') {
        Save-GroqKey
    } elseif ($Mode -eq 'Ai' -or $Mode -eq 'AiCheck') {
        Ensure-EnvFile
        if ($Mode -eq 'Ai') { Ensure-Ollama } else { Check-AiKey }
    } elseif ($Mode -eq 'Perf') {
        Ensure-K6
        Say '[OK] k6 ready. See SPRINT3_AI.md for a test with synthetic data; no paid API requests were made.'
    } else {
        Ensure-Jdk
        Ensure-EnvFile
        $docker = Ensure-Docker -SkipCompose:($Mode -eq 'DbTest')
        # Maven Wrapper installs the pinned Maven distribution if absent. Maven
        # resolves and checks project dependencies during the build automatically.
        Maven @('-v')
        if ($Mode -eq 'Setup') {
            Say '[BUILD] Resolving dependencies, compiling, running JUnit and quality gates.'
            # Keep mock/H2 tests independent of any externally configured PG test.
            $savedPg = [Environment]::GetEnvironmentVariable('AI_PG_TEST_URL','Process')
            try {
                [Environment]::SetEnvironmentVariable('AI_PG_TEST_URL',$null,'Process')
                Maven @('-B','-ntp','clean','verify')
            } finally { [Environment]::SetEnvironmentVariable('AI_PG_TEST_URL',$savedPg,'Process') }
            Test-Postgres $docker
            if (Test-LocalDbAuth $docker) {
                Set-LocalDatasource $docker
                Test-HostDb
                Say '[PASS] Setup and automated checks completed. Run setup.cmd starttest or setup.cmd startprod.'
            } else {
                throw 'Automated tests passed, but this isolated DB failed authentication. Check this folder''s .env and Docker service; no previous database is needed.'
            }
        } elseif ($Mode -eq 'DbTest') {
            Test-Postgres $docker
        } elseif ($Mode -in @('Start','StartDev','StartTest','StartProd')) {
            if (-not (Test-LocalDbAuth $docker)) { throw 'This isolated database rejected authentication. No previous database or .env is needed.' }
            if ($Mode -in @('StartDev','StartTest','StartProd')) {
                if ($Mode -eq 'StartProd') { $env:DEMO_EXPANDED='false' } else { $env:DEMO_EXPANDED='true' }
                $env:AI_EMBEDDING_PROVIDER='ollama'
                $env:AI_OLLAMA_EMBEDDING_MODEL='qwen3-embedding:0.6b'
                $env:AI_EMBEDDING_DIMENSIONS='1024'
                $env:AI_SIMILARITY_THRESHOLD='0.55'
                if ($Mode -eq 'StartProd') {
                    $null = Require-GroqKey
                    Ensure-Ollama -EmbeddingOnly
                    $env:AI_CHAT_PROVIDER='groq'; $env:AI_CLOUD_FALLBACK='false'
                } else {
                    $env:AI_CHAT_PROVIDER='ollama'; $env:AI_OLLAMA_CHAT_MODEL='qwen3:8b'
                    if ($Mode -eq 'StartTest') {
                        $null = Require-GroqKey
                        $env:AI_CLOUD_FALLBACK='true'
                        Say '[NOTE] TEST cloud fallback enabled. Use synthetic data only: prompts may be sent to Groq.'
                        Ensure-Ollama -AllowChatFailure
                    } else {
                        $env:AI_CLOUD_FALLBACK='false'
                        Ensure-Ollama
                    }
                }
            }
            Set-LocalDatasource $docker
            Maven @('-B','-ntp','-DskipTests','package')
            Test-HostDb
            Say '[START] Local app: http://127.0.0.1:8080 (Ctrl+C to stop). Keep this window open.'
            Native (Join-Path $env:JAVA_HOME 'bin\java.exe') @('-Dfile.encoding=UTF-8','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-jar',(App-Jar))
            Say '[STOP] Application process exited; the web server is no longer running.'
        }
    }
    Say "Log: $script:logFile"
    exit 0
} catch {
    Say "[FAILED] $($_.Exception.Message)"
    Say "Log: $script:logFile"
    Say 'Review logs for personal data and secrets before sharing. Do not send .env or your API key.'
    exit 1
}
