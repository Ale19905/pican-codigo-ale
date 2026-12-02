# PICAN 1.0.0 - Windows 11. PostgreSQL local debe estar instalado.
# Ejecutar con el usuario normal de Windows, no como administrador del sistema.
[CmdletBinding()]
param([switch]$SoloBD, [switch]$NoAbrir)
$ErrorActionPreference = 'Stop'
$Root = $PSScriptRoot
$SqlDir = Join-Path $Root 'instalacion\sql'
$HomeConf = Join-Path $HOME 'PICAN'
$Utf8 = New-Object System.Text.UTF8Encoding($false)
function Fail([string]$Message) { throw $Message }
function Write-NewFile([string]$Path, [string]$Content) {
    if (Test-Path -LiteralPath $Path) { return }
    $bytes = $Utf8.GetBytes($Content)
    $stream = [IO.File]::Open($Path, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write, [IO.FileShare]::None)
    try { $stream.Write($bytes, 0, $bytes.Length) } finally { $stream.Dispose() }
}
function Invoke-Psql {
    param([string]$User, [string]$Database, [string]$Password, [string[]]$Arguments, [string]$InputSql)
    $env:PGPASSWORD = $Password
    try {
        if ($PSBoundParameters.ContainsKey('InputSql')) {
            $result = $InputSql | & $Psql -X -w -h 127.0.0.1 -p 5432 -U $User -d $Database -v ON_ERROR_STOP=1 @Arguments
        } else {
            $result = & $Psql -X -w -h 127.0.0.1 -p 5432 -U $User -d $Database -v ON_ERROR_STOP=1 @Arguments
        }
        if ($LASTEXITCODE -ne 0) { Fail "psql fallo en $Database (codigo $LASTEXITCODE). No se eliminaron bases." }
        return $result
    } finally { Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue }
}
function Admin([string]$Query) { return (Invoke-Psql -User postgres -Database postgres -Password $AdminPassword -Arguments @('-Atq','-c',$Query)) }
function AppQuery([string]$Database,[string]$Query) { return (Invoke-Psql -User pican_app -Database $Database -Password $Secret -Arguments @('-Atq','-c',$Query)) }
if (-not (Test-Path -LiteralPath (Join-Path $Root 'pom.xml'))) { Fail 'Copia este instalador en la raiz del repositorio, junto a pom.xml.' }
foreach ($file in @('01_cargar_central.sql','02_cargar_ueb.sql','verificar.sql')) {
    if (-not (Test-Path -LiteralPath (Join-Path $SqlDir $file))) { Fail "Falta instalacion/sql/$file" }
}
foreach ($name in @('PICAN_DB_URL','PICAN_DB_USUARIO','PICAN_DB_CONTRASENA')) {
    if (Test-Path "Env:$name") { Fail "Desactiva la variable $name antes de ejecutar este script." }
}
# Evitar conexiones a servicios definidos fuera del instalador.
foreach ($name in @('PGHOST','PGHOSTADDR','PGPORT','PGDATABASE','PGUSER','PGPASSWORD','PGSERVICE','PGSERVICEFILE','PGOPTIONS')) { Remove-Item "Env:$name" -ErrorAction SilentlyContinue }
$env:PGCLIENTENCODING = 'UTF8'
Write-Host '[1/5] Requisitos del sistema'
$PsqlCmd = Get-Command psql.exe -ErrorAction SilentlyContinue
if ($PsqlCmd) { $Psql = $PsqlCmd.Source } else {
    $pgRoot = Join-Path $env:ProgramFiles 'PostgreSQL'
    $candidate = Get-ChildItem -LiteralPath $pgRoot -Directory -ErrorAction SilentlyContinue | Sort-Object { try { [version]$_.Name } catch { [version]'0.0' } } -Descending | ForEach-Object { Join-Path $_.FullName 'bin\psql.exe' } | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
    if (-not $candidate) { Fail 'Instala PostgreSQL para Windows, puerto 5432, y deja el servicio iniciado. No hace falta pgAdmin.' }
    $Psql = $candidate
}
$ExistingExe = Join-Path $Root 'target\distribucion\PICAN\PICAN.exe'
$Build = -not $SoloBD -and -not (Test-Path -LiteralPath $ExistingExe)
if ($Build) {
    $MvnCmd = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if (-not $MvnCmd) { Fail 'No hay distribucion portable ni Maven en PATH. Instala Maven y JDK 21, o ejecuta con -SoloBD para preparar solo PostgreSQL.' }
    $Mvn = $MvnCmd.Source
    if (-not $env:JAVA_HOME -or -not (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\jpackage.exe'))) { Fail 'Define JAVA_HOME apuntando a un JDK 21 completo, con jpackage.' }
    $javaVersion = & (Join-Path $env:JAVA_HOME 'bin\javac.exe') -version 2>&1 | Out-String
    if ($javaVersion -notmatch 'javac 21(\.|\s|$)') { Fail 'JAVA_HOME debe apuntar al JDK 21.' }
}
$secure = Read-Host 'Contrasena del usuario administrador postgres (no la de PICAN)' -AsSecureString
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try { $AdminPassword = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
try {
    $null = Admin 'SELECT 1'
    Write-Host '[2/5] Usuario tecnico y configuracion privada'
    $null = New-Item -ItemType Directory -Path $HomeConf -Force
    $LocalConfig = Join-Path $HomeConf 'configuracion.properties'
    $RepoConfig = Join-Path $Root 'configuracion.properties'
    $Secret = ''
    foreach ($file in @($LocalConfig,$RepoConfig)) {
        if (Test-Path -LiteralPath $file) {
            $content = [IO.File]::ReadAllText($file, $Utf8)
            $url = [regex]::Match($content,'(?m)^db\.url=([^\r\n]+)').Groups[1].Value
            $user = [regex]::Match($content,'(?m)^db\.usuario=([^\r\n]+)').Groups[1].Value
            $pass = [regex]::Match($content,'(?m)^db\.contrasena=([^\r\n]+)').Groups[1].Value
            if ($url -notmatch '^jdbc:postgresql://(localhost|127\.0\.0\.1):5432/pican_(central|ueb_01)$' -or $user -cne 'pican_app' -or $pass -notmatch '^[a-zA-Z0-9_.@!+\-]+$') { Fail "Configuracion existente incompatible: $file. No se sobrescribe." }
            if ($Secret -and $Secret -cne $pass) { Fail 'Las configuraciones tienen contrasenas distintas. No se sobrescriben.' }
            $Secret = $pass
        }
    }
    $roleExists = Admin "SELECT 1 FROM pg_roles WHERE rolname='pican_app'"
    if (-not $Secret) {
        if ($roleExists -eq '1') { Fail 'pican_app ya existe sin configuracion local compatible. No se modifica su contrasena.' }
        $random = New-Object byte[] 24
        $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($random) } finally { $rng.Dispose() }
        $Secret = ([BitConverter]::ToString($random)).Replace('-','').ToLowerInvariant()
    }
    $config = "db.url=jdbc:postgresql://127.0.0.1:5432/pican_central`ndb.usuario=pican_app`ndb.contrasena=$Secret`n"
    Write-NewFile $LocalConfig $config
    Write-NewFile $RepoConfig $config
    if ($roleExists -ne '1') {
        $null = Invoke-Psql -User postgres -Database postgres -Password $AdminPassword -Arguments @('-q') -InputSql "CREATE ROLE pican_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD '$Secret';"
    }
    $null = AppQuery postgres 'SELECT 1'
    Write-Host '[3/5] Preparar Central y UEB'
    foreach ($item in @(@{Db='pican_central';File='01_cargar_central.sql'},@{Db='pican_ueb_01';File='02_cargar_ueb.sql'})) {
        $db = $item.Db
        $exists = Admin "SELECT 1 FROM pg_database WHERE datname='$db'"
        if ($exists -ne '1') { $null = Admin "CREATE DATABASE $db OWNER pican_app" }
        $owner = Admin "SELECT pg_get_userbyid(datdba) FROM pg_database WHERE datname='$db'"
        $tables = AppQuery $db "SELECT count(*) FROM pg_catalog.pg_tables WHERE schemaname='public'"
        if ($tables -eq '0') {
            if ($owner -ne 'pican_app') { Fail "$db esta vacia pero tiene otro propietario. No se modifica." }
            Invoke-Psql -User pican_app -Database $db -Password $Secret -Arguments @('-f',(Join-Path $SqlDir $item.File)) | Out-Host
        } else { Write-Host "$db ya contiene tablas; se conserva." }
        Invoke-Psql -User pican_app -Database $db -Password $Secret -Arguments @('-f',(Join-Path $SqlDir 'verificar.sql')) | Out-Host
    }
    # La propia aplicacion carga UTF-8. Usar el acento por codigo para que Windows PowerShell 5.1 lea este script ASCII.
    $profiles = "cantidad=2`nperfil.1.nombre=Direcci$([char]0x00f3)n Central`nperfil.1.base=pican_central`nperfil.2.nombre=UEB 01`nperfil.2.base=pican_ueb_01`n"
    foreach ($file in @((Join-Path $HomeConf 'instalaciones.properties'),(Join-Path $Root 'instalaciones.properties'))) {
        if (Test-Path -LiteralPath $file) {
            Write-Host "Se conserva el selector existente: $file"
            $current = [IO.File]::ReadAllText($file,$Utf8)
            if ($current -notmatch '=pican_central' -or $current -notmatch '=pican_ueb_01') { Write-Warning 'Agrega las conexiones faltantes desde el selector.' }
        } else { Write-NewFile $file $profiles }
    }
    Write-Host '[4/5] Aplicacion'
    if ($Build) {
        Push-Location $Root
        try { & $Mvn -B clean package -Pdistribucion '-Dmaven.test.skip=true'; if ($LASTEXITCODE -ne 0) { Fail 'Maven no pudo empaquetar PICAN.' } } finally { Pop-Location }
        if (-not (Test-Path -LiteralPath $ExistingExe)) { Fail 'No se genero PICAN.exe.' }
    }
    Write-Host '[5/5] Preparacion terminada. Las cuentas internas se crean en el asistente de PICAN.'
    if (-not $SoloBD) {
        Write-Host "Ejecutable: $ExistingExe"
        if (-not $NoAbrir) { Start-Process -FilePath $ExistingExe }
    }
} finally {
    Remove-Variable AdminPassword,Secret,pass,config,content -ErrorAction SilentlyContinue
    Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
}
