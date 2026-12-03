<#
.SYNOPSIS
    WinLaufen Web Setup für Windows 11.

.DESCRIPTION
    Der Installer fragt ausschließlich die Rolle (Installationsprofil) ab. Es werden zu
    keinem Zeitpunkt WinLaufen-Adressen, Target-Adressen, Hostnamen, URLs oder
    WSS-Ziele abgefragt: diese Werte gehören in die spätere Runtime-Konfiguration
    über Bridge Control.

    Unterstützte Rollen unter Windows: AllInOne, BridgeOnly und PresentationNode
    (nur Live Server, für Bridges auf anderen Rechnern).

    Die Dienste laufen als geplante Aufgaben (Scheduled Tasks) mit dem Trigger
    "Beim Systemstart" unter dem Konto LocalSystem. Damit starten sie ohne
    Anmeldung im Hintergrund und benötigen kein offenes Konsolenfenster. Diese
    Lösung ist bewusst gewählt, weil sie vollständig in Windows enthalten ist und
    keine zusätzlichen Service-Wrapper mit eigener Lizenz- und Distributionsfrage
    erfordert.

.PARAMETER Profile
    AllInOne (Standard), BridgeOnly oder PresentationNode.

.PARAMETER DistPath
    Wurzel der Distribution (mit lib\ und optional runtime\) oder eines
    Source-Checkouts (mit pom.xml und bridge\target\).
    Standard: zwei Ebenen über diesem Skript, also das Verzeichnis, das
    installer\ enthält.

.PARAMETER StagingRoot
    Nur für Tests: installiert in ein Verzeichnis statt in die Systempfade und
    legt keine geplanten Aufgaben an.

.EXAMPLE
    .\dist\installer\windows\Install-WinLaufenWeb.ps1
    .\installer\windows\Install-WinLaufenWeb.ps1 -Profile BridgeOnly
    .\installer\windows\Install-WinLaufenWeb.ps1 -Profile PresentationNode
#>

# Diese Datei ist UTF-8 MIT BOM gespeichert, und das muss so bleiben.
# Windows PowerShell 5.1 liest ein .ps1 ohne BOM nicht als UTF-8, sondern in der
# ANSI-Codepage des Systems. Jeder Umlaut wird dann als zwei falsche Zeichen
# gelesen, und zwar bereits beim Parsen und nicht erst bei der Ausgabe. Ein
# Editor, der den BOM entfernt, bringt den Fehler also zurueck. PowerShell 7
# kommt mit BOM ebenso zurecht. Siehe Issue #5; die Installer-Tests pruefen es.
[CmdletBinding()]
param(
    [ValidateSet('AllInOne', 'BridgeOnly', 'PresentationNode')]
    [string]$Profile,

    [string]$DistPath,

    [string]$StagingRoot,

    [switch]$SkipTasks
)

$ErrorActionPreference = 'Stop'

# ------------------------------------------------------------ Kenngrößen
# Diese Werte stammen aus installer/common/dist-manifest.env und damit aus dem
# Anwendungscode. Sie dürfen hier nicht abweichen.

$ProductName          = 'Sprecher-Web'   # Anzeigename (PRODUCT_SPEC §1); Pfade und Aufgaben behalten 'WinLaufen Web'
$JavaRelease          = 25
$BridgeJar            = 'winlaufen-web-bridge.jar'
$LiveJar              = 'winlaufen-web-live-server.jar'
$SourcePort           = 4444
$DefaultSourceHost    = '127.0.0.1'
$ControlBind          = '0.0.0.0'
$ControlPort          = 44442
$LiveHttpBind         = '0.0.0.0'
$LiveHttpPort         = 44440
$LiveWsBind           = '0.0.0.0'
$LiveWsPort           = 44441
$LiveChannel          = 'local'
$IngestPathPrefix     = '/bridge/v1/channels/'
$DefaultSecret        = 'local-development-secret'
$BridgeConfigProperty = 'winlaufen.bridge.config'
$LiveConfigProperty   = 'winlaufen.live.config'

$BridgeTaskName = 'WinLaufen Web Bridge'
$LiveTaskName   = 'WinLaufen Web Live Server'
$FirewallGroup  = 'WinLaufen Web'
# Die Ergebnisanzeige (44440, 44441) gilt auch im Profil Public, dort nur für das
# lokale Subnetz: Windows stuft ein neu verbundenes Veranstaltungsnetz zunächst als
# Public ein (#134). Bridge Control (44442) bleibt bei Private und Domain.
$FirewallRules  = @(
    [pscustomobject]@{ Name = 'WinLaufenWeb-HTTP-44440'; Port = 44440; Role = 'Live'; Profiles = 'Private,Domain'; Remote = 'Any'; Display = 'WinLaufen Web - Web View / HTTP (TCP 44440)' },
    [pscustomobject]@{ Name = 'WinLaufenWeb-WebSocket-44441'; Port = 44441; Role = 'Live'; Profiles = 'Private,Domain'; Remote = 'Any'; Display = 'WinLaufen Web - Live WebSocket / Bridge Ingest (TCP 44441)' },
    [pscustomobject]@{ Name = 'WinLaufenWeb-BridgeControl-44442'; Port = 44442; Role = 'Bridge'; Profiles = 'Private,Domain'; Remote = 'Any'; Display = 'WinLaufen Web - Bridge Control (TCP 44442)' },
    [pscustomobject]@{ Name = 'WinLaufenWeb-HTTP-44440-Public'; Port = 44440; Role = 'Live'; Profiles = 'Public'; Remote = 'LocalSubnet'; Display = 'WinLaufen Web - Web View / HTTP, lokales Subnetz (TCP 44440)' },
    [pscustomobject]@{ Name = 'WinLaufenWeb-WebSocket-44441-Public'; Port = 44441; Role = 'Live'; Profiles = 'Public'; Remote = 'LocalSubnet'; Display = 'WinLaufen Web - Live WebSocket, lokales Subnetz (TCP 44441)' }
)

function Write-Note { param([string]$Text) Write-Host "  $Text" }

function Get-StagedPath {
    param([string]$Path)
    if ([string]::IsNullOrWhiteSpace($StagingRoot)) { return $Path }
    $qualifier = [System.IO.Path]::GetPathRoot($Path)
    $relative = $Path.Substring($qualifier.Length)
    return (Join-Path $StagingRoot $relative)
}

# Die Live-Server-Datei enthaelt das Ingest-Secret. Unter ProgramData duerfen
# lokale Benutzer geerbt lesen; deshalb bekommt die Datei eigene Rechte nur fuer
# SYSTEM, das Konto der geplanten Aufgaben, und die Administratoren (#31).
function Protect-SecretFile {
    param([string]$Path)
    if (-not [string]::IsNullOrWhiteSpace($StagingRoot)) { return }
    & icacls.exe $Path /inheritance:r /grant:r '*S-1-5-18:(F)' '*S-1-5-32-544:(F)' | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "Rechte fuer $Path konnten nicht gesetzt werden (icacls, Code $LASTEXITCODE)."
    }
}

# Der Konfigurationsordner enthält Schlüssel, Konten und Veranstaltungsdaten. Er
# erbt nicht von ProgramData (dort dürfen alle Benutzer lesen), sondern gewährt nur
# SYSTEM und Administratoren Zugriff; alle Dateien darin erben das, auch die später
# von Bridge und Live Server geschriebenen.
function Protect-ConfigDirectory {
    param([string]$Path)
    if (-not [string]::IsNullOrWhiteSpace($StagingRoot)) { return }
    & icacls.exe $Path /inheritance:r /grant:r '*S-1-5-18:(OI)(CI)(F)' '*S-1-5-32-544:(OI)(CI)(F)' | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "Rechte fuer $Path konnten nicht gesetzt werden (icacls, Code $LASTEXITCODE)."
    }
}

function Test-Administrator {
    $identity = [Security.Principal.WindowsIdentity]::GetCurrent()
    $principal = New-Object Security.Principal.WindowsPrincipal($identity)
    return $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}

# Ermittelt die Java-Major-Version ausschließlich über den Konsolen-Launcher
# java.exe. javaw.exe ist ein GUI-Subsystem-Programm; ob es seine Ausgabe an
# umgeleitete Handles schreibt, ist nicht zugesichert und darf deshalb nie als
# Versionsprobe dienen, sondern nur als Startprogramm.
#
# Der Prozess wird bewusst über System.Diagnostics.Process gestartet und nicht
# über den PowerShell-Operator "&". Java schreibt -XshowSettings:properties auf
# stderr; Windows PowerShell 5.1 verpackt native stderr-Zeilen in ErrorRecords,
# und unter dem global gesetzten $ErrorActionPreference = 'Stop' löst bereits die
# erste dieser Zeilen einen abbrechenden Fehler aus. Eine korrekt installierte
# Java-25-Runtime wurde dadurch verworfen. Mit eigenen umgeleiteten Strömen ist
# die Probe von der PowerShell-Fehlerstromsemantik vollständig unabhängig.
#
# @return die Major-Version oder 0, wenn sie nicht ermittelt werden konnte.
function Get-JavaMajorVersion {
    param([string]$JavaExe)

    if ([string]::IsNullOrWhiteSpace($JavaExe) -or
            -not (Test-Path -LiteralPath $JavaExe -PathType Leaf)) {
        return 0
    }

    $process = $null
    $standardOutput = ''
    $standardError = ''
    try {
        $startInfo = New-Object System.Diagnostics.ProcessStartInfo
        $startInfo.FileName = $JavaExe
        $startInfo.Arguments = '-XshowSettings:properties -version'
        $startInfo.UseShellExecute = $false
        $startInfo.RedirectStandardOutput = $true
        $startInfo.RedirectStandardError = $true
        $startInfo.CreateNoWindow = $true

        $process = [System.Diagnostics.Process]::Start($startInfo)
        # Beide Ströme asynchron lesen, bevor gewartet wird. Sequenzielles
        # ReadToEnd() könnte blockieren, sobald der andere Puffer volläuft.
        $outputReader = $process.StandardOutput.ReadToEndAsync()
        $errorReader = $process.StandardError.ReadToEndAsync()
        $process.WaitForExit()
        $standardOutput = $outputReader.Result
        $standardError = $errorReader.Result
    } catch {
        return 0
    } finally {
        if ($process) {
            $process.Dispose()
        }
    }

    # stderr ist hier der eigentliche Informationsträger, nicht ein Fehlersignal.
    # Deshalb werden beide Ströme zusammengeführt und der Exit-Code bewusst nicht
    # als Ausschlusskriterium verwendet: entscheidend ist eine lesbare Version.
    $match = [regex]::Match("$standardOutput`n$standardError",
        'java\.specification\.version\s*=\s*(\d+)')
    if (-not $match.Success) {
        return 0
    }
    return [int]$match.Groups[1].Value
}

# Wählt zu einer geprüften java.exe das Startprogramm aus DERSELBEN Installation.
# javaw.exe startet ohne Konsolenfenster und wird bevorzugt; fehlt es, bleibt es
# bei der geprüften java.exe. Es werden nie zwei Java-Installationen gemischt.
function Select-RuntimeLauncher {
    param([string]$JavaExe)

    $launcher = Join-Path (Split-Path -Parent $JavaExe) 'javaw.exe'
    if (Test-Path -LiteralPath $launcher -PathType Leaf) {
        return $launcher
    }
    return $JavaExe
}

# System-Java-Kandidaten in fester Reihenfolge: JAVA_HOME vor PATH, immer als
# Konsolen-Launcher. Pfade mit Leerzeichen bleiben unverändert, weil ausschließlich
# Join-Path und -LiteralPath verwendet werden.
function Get-SystemJavaCandidates {
    $candidates = @()
    if (-not [string]::IsNullOrWhiteSpace($env:JAVA_HOME)) {
        $candidates += (Join-Path $env:JAVA_HOME 'bin\java.exe')
    }
    foreach ($command in @(Get-Command 'java.exe' -All -ErrorAction SilentlyContinue)) {
        if ($command.Source) {
            $candidates += $command.Source
        }
    }
    return ($candidates | Where-Object { $_ } | Select-Object -Unique)
}

function Resolve-JavaExecutable {
    param([string]$DistRoot, [string]$InstalledPrefix)

    # Eine mitgelieferte jlink-Runtime hat Vorrang, wird aber genauso geprüft wie
    # System-Java: die bloße Existenz eines Startprogramms genügt nicht.
    $bundledJava = Join-Path $DistRoot 'runtime\bin\java.exe'
    if (Test-Path -LiteralPath $bundledJava -PathType Leaf) {
        $bundledMajor = Get-JavaMajorVersion -JavaExe $bundledJava
        if ($bundledMajor -lt $JavaRelease) {
            throw @"
Die gebündelte Java-Runtime unter $DistRoot\runtime ist nicht verwendbar.
Gemeldete Java-Version: $(if ($bundledMajor -gt 0) { $bundledMajor } else { 'nicht ermittelbar' }); benötigt wird >= $JavaRelease.
Die Distribution neu bauen: installer\common\build-dist.ps1 -WithRuntime
"@
        }
        # Nach der Installation liegt dieselbe Runtime unter $InstalledPrefix.
        $bundledLauncher = Split-Path -Leaf (Select-RuntimeLauncher -JavaExe $bundledJava)
        return (Join-Path $InstalledPrefix "runtime\bin\$bundledLauncher")
    }

    foreach ($candidate in (Get-SystemJavaCandidates)) {
        if ((Get-JavaMajorVersion -JavaExe $candidate) -ge $JavaRelease) {
            return (Select-RuntimeLauncher -JavaExe $candidate)
        }
    }
    return $null
}

# ------------------------------------------------------------ Profilauswahl

if ([string]::IsNullOrWhiteSpace($StagingRoot) -and -not (Test-Administrator)) {
    throw "Administratorrechte fehlen. Bitte PowerShell als Administrator starten und den Installer erneut ausführen."
}

if (-not $Profile) {
    Write-Host ""
    Write-Host "$ProductName Setup"
    Write-Host ""
    Write-Host "Rolle dieses Rechners (Installationsprofil):"
    Write-Host ""
    Write-Host "  [1] All-in-One"
    Write-Host "      Bridge + Live Server"
    Write-Host "      Für einen Rechner im lokalen Netz, z. B. WinLaufen-PC,"
    Write-Host "      Sprecher-PC oder separater LAN-PC"
    Write-Host ""
    Write-Host "  [2] Bridge only"
    Write-Host "      Nur WinLaufen Bridge"
    Write-Host ""
    Write-Host "  [3] Presentation Node"
    Write-Host "      Nur Live Server mit Web View, für Bridges auf anderen Rechnern"
    Write-Host ""
    $answer = Read-Host "Auswahl [1]"
    switch ($answer) {
        ''  { $Profile = 'AllInOne' }
        '1' { $Profile = 'AllInOne' }
        '2' { $Profile = 'BridgeOnly' }
        '3' { $Profile = 'PresentationNode' }
        default { throw "Ungültige Auswahl: $answer" }
    }
}

$installBridge = ($Profile -ne 'PresentationNode')
$installLive = ($Profile -ne 'BridgeOnly')

# ------------------------------------------------------------ Vorbedingungen

# Dieses Skript liegt in <Wurzel>\installer\windows. Die Wurzel liegt damit zwei
# Ebenen darüber - in einer gebauten Distribution ist das dist\, in einem
# Source-Checkout das Repository. Der Linux-Installer verwendet dieselbe Tiefe.
if (-not $DistPath) {
    $DistPath = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
}
$DistPath = (Resolve-Path -LiteralPath $DistPath).Path

# Bestimmt, aus welchem der beiden unterstützten Layouts installiert wird. Beide
# hängen an derselben Wurzel und werden an einer eindeutigen Marke erkannt statt
# geraten: eine gebaute Distribution besitzt lib\, ein Source-Checkout das
# Root-POM. Ein Release-Paket enthält immer lib\ und kann deshalb nie
# versehentlich als Source-Checkout behandelt werden.
function Resolve-ArtifactLayout {
    param([string]$Root)

    $libDir = Join-Path $Root 'lib'
    if (Test-Path -LiteralPath $libDir -PathType Container) {
        return [pscustomobject]@{
            Kind = 'Distribution'
            Bridge = Join-Path $libDir $BridgeJar
            Live = Join-Path $libDir $LiveJar
            Hint = 'installer\common\build-dist.ps1'
        }
    }
    if (Test-Path -LiteralPath (Join-Path $Root 'pom.xml') -PathType Leaf) {
        return [pscustomobject]@{
            Kind = 'SourceTree'
            Bridge = Join-Path $Root "bridge\target\$BridgeJar"
            Live = Join-Path $Root "live-server\target\$LiveJar"
            Hint = '.\mvnw.cmd package'
        }
    }
    throw @"
Unter $Root wurde weder eine gebaute Distribution noch ein Source-Checkout gefunden.

Erwartet wird entweder
  $libDir\$BridgeJar          aus installer\common\build-dist.ps1
oder
  $Root\pom.xml mit bridge\target\$BridgeJar   aus .\mvnw.cmd package

Der Installer erwartet sich selbst unter <Wurzel>\installer\windows\.
"@
}

$layout = Resolve-ArtifactLayout -Root $DistPath
$bridgeSource = $layout.Bridge
$liveSource = $layout.Live

if ($installBridge -and -not (Test-Path -LiteralPath $bridgeSource -PathType Leaf)) {
    throw "$bridgeSource fehlt (Layout: $($layout.Kind)). Zuerst $($layout.Hint) ausführen."
}
if ($installLive -and -not (Test-Path -LiteralPath $liveSource -PathType Leaf)) {
    throw "$liveSource fehlt (Layout: $($layout.Kind)). Zuerst $($layout.Hint) ausführen."
}

$InstallPrefix = Join-Path $env:ProgramFiles 'WinLaufen Web'
$ConfigDir     = Join-Path $env:ProgramData 'WinLaufen Web'
$StateDir      = Join-Path $ConfigDir 'state'
$LogDir        = Join-Path $ConfigDir 'logs'

function Stop-ExistingWinLaufenProcesses {
    if (-not [string]::IsNullOrWhiteSpace($StagingRoot)) { return }

    foreach ($taskName in @($BridgeTaskName, $LiveTaskName)) {
        if (Get-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue) {
            Stop-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue
        }
    }
    Get-CimInstance Win32_Process -Filter "Name like '%java%'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -and $_.CommandLine -like "*$InstallPrefix*" } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    Start-Sleep -Milliseconds 500
}

function Get-ListenerOwner {
    param([int]$Port)
    return Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue |
        Select-Object -First 1
}

function Test-ListenerOwnedByThisInstallation {
    param($Listener)
    if (-not $Listener -or -not $Listener.OwningProcess) { return $false }

    $owner = Get-CimInstance Win32_Process -Filter "ProcessId=$($Listener.OwningProcess)" `
        -ErrorAction SilentlyContinue | Select-Object -First 1
    return [bool]($owner -and $owner.CommandLine -and
        $owner.CommandLine -like "*$InstallPrefix*")
}

function Assert-ListenerPortAvailable {
    param([int]$Port, [string]$Purpose, [switch]$AllowInstalledListener)

    $listener = Get-ListenerOwner -Port $Port
    if (-not $listener) { return }
    if ($AllowInstalledListener -and (Test-ListenerOwnedByThisInstallation -Listener $listener)) {
        return
    }

    $processName = 'unbekannt'
    if ($listener.OwningProcess) {
        $process = Get-Process -Id $listener.OwningProcess -ErrorAction SilentlyContinue
        if ($process) { $processName = $process.ProcessName }
    }
    $serviceName = $null
    if ($listener.OwningProcess) {
        $service = Get-CimInstance Win32_Service -Filter "ProcessId=$($listener.OwningProcess)" `
            -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($service) { $serviceName = $service.Name }
    }

    $message = @"
TCP-Port $Port ist bereits belegt.

Benötigt für: $Purpose

Prozess:
  $processName (PID $($listener.OwningProcess))
"@
    if ($serviceName) {
        $message += "`nDienst:`n  $serviceName`n"
    }
    $message += "`nDie Installation wurde nicht erfolgreich abgeschlossen."
    throw $message
}

function Invoke-PortPreflight {
    param([switch]$AllowInstalledListeners)
    if ($installLive) {
        Assert-ListenerPortAvailable -Port $LiveHttpPort -Purpose 'WinLaufen Web View / HTTP' `
            -AllowInstalledListener:$AllowInstalledListeners
        Assert-ListenerPortAvailable -Port $LiveWsPort -Purpose 'Live WebSocket / Bridge Ingest' `
            -AllowInstalledListener:$AllowInstalledListeners
    }
    if ($installBridge) {
        Assert-ListenerPortAvailable -Port $ControlPort -Purpose 'Bridge Control' `
            -AllowInstalledListener:$AllowInstalledListeners
    }
}

function Get-RunningWinLaufenTasks {
    $running = @()
    if (-not [string]::IsNullOrWhiteSpace($StagingRoot)) { return $running }

    foreach ($taskName in @($BridgeTaskName, $LiveTaskName)) {
        $task = Get-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue
        if ($task -and $task.State -eq 'Running') {
            $running += $taskName
        }
    }
    return $running
}

function Restore-PreviouslyRunningTasks {
    param([string[]]$TaskNames)

    foreach ($taskName in $TaskNames) {
        if (Get-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue) {
            try {
                Start-ScheduledTask -TaskName $taskName -ErrorAction Stop
                Write-Warning "Vorher laufende Aufgabe nach Installationsfehler erneut gestartet: $taskName"
            } catch {
                Write-Warning "Vorher laufende Aufgabe konnte nicht erneut gestartet werden: $taskName ($($_.Exception.Message))"
            }
        } else {
            Write-Warning "Vorher laufende Aufgabe ist nach Installationsfehler nicht mehr registriert: $taskName"
        }
    }
}

function Assert-ConfigurationPrerequisites {
    $stagedConfigDir = Get-StagedPath $ConfigDir
    if ((Test-Path -LiteralPath $stagedConfigDir) -and
            -not (Test-Path -LiteralPath $stagedConfigDir -PathType Container)) {
        throw "Konfigurationspfad ist kein Verzeichnis: $ConfigDir"
    }

    foreach ($configPath in @(
            (Get-StagedPath (Join-Path $ConfigDir 'bridge.properties')),
            (Get-StagedPath (Join-Path $ConfigDir 'live-server.properties')))) {
        if (-not (Test-Path -LiteralPath $configPath)) { continue }
        if (-not (Test-Path -LiteralPath $configPath -PathType Leaf)) {
            throw "Konfigurationspfad ist keine Datei: $configPath"
        }
        $stream = $null
        try {
            $stream = [System.IO.File]::Open(
                $configPath,
                [System.IO.FileMode]::Open,
                [System.IO.FileAccess]::Read,
                [System.IO.FileShare]::ReadWrite
            )
        } finally {
            if ($stream) { $stream.Dispose() }
        }
    }
}

function Sync-WindowsFirewallRules {
    if (-not [string]::IsNullOrWhiteSpace($StagingRoot)) { return }

    foreach ($rule in $FirewallRules) {
        Get-NetFirewallRule -Name $rule.Name -ErrorAction SilentlyContinue |
            Remove-NetFirewallRule -ErrorAction Stop
    }
    foreach ($rule in $FirewallRules) {
        $needed = ($rule.Role -eq 'Bridge' -and $installBridge) -or
                  ($rule.Role -eq 'Live' -and $installLive)
        if (-not $needed) { continue }
        New-NetFirewallRule -Name $rule.Name -DisplayName $rule.Display `
            -Group $FirewallGroup -Enabled True -Direction Inbound -Action Allow `
            -Protocol TCP -LocalPort $rule.Port -Profile ($rule.Profiles -split ',') `
            -RemoteAddress $rule.Remote | Out-Null
        Write-Note "Windows-Firewallregel eingerichtet: $($rule.Display) ($($rule.Profiles))"
    }
}

$javaExe = Resolve-JavaExecutable -DistRoot $DistPath -InstalledPrefix $InstallPrefix
if (-not $javaExe) {
    $searched = (Get-SystemJavaCandidates) -join "`n  "
    throw @"
Keine passende Java-Runtime gefunden (benötigt Java >= $JavaRelease).

Geprüft wurden (jeweils java.exe, nicht javaw.exe):
  $(if ($searched) { $searched } else { '(weder JAVA_HOME noch java.exe im PATH)' })

Entweder ein JDK/JRE >= $JavaRelease installieren und JAVA_HOME bzw. PATH setzen
oder eine Distribution mit gebündelter Runtime verwenden:
installer\common\build-dist.ps1 -WithRuntime
"@
}

# Fremde Portbelegungen und alle übrigen gefahrlosen Voraussetzungen werden
# geprüft, solange eine vorhandene Installation noch läuft. Eigene Listener
# sind in diesem ersten Preflight zulässig. TCP 4444 ist ein entferntes Ziel.
Assert-ConfigurationPrerequisites
Invoke-PortPreflight -AllowInstalledListeners
$previouslyRunningTasks = @(Get-RunningWinLaufenTasks)
$installationWasStopped = $false
$localRuntimeValidated = $false
$bridgeDiagnostic = $null

try {
    Stop-ExistingWinLaufenProcesses
    $installationWasStopped = $true
    # Jetzt müssen auch die vorher eigenen Listener tatsächlich freigegeben sein.
    Invoke-PortPreflight

# ------------------------------------------------ Erstinstallation oder Upgrade
#
# Ein Bediener soll nicht aus Logzeilen erraten müssen, ob gerade etwas neu
# angelegt oder eine bestehende Installation aktualisiert wird. Erkannt wird an
# drei unabhängigen Spuren, nicht an einem einzelnen Verzeichnis: ein
# installiertes Programmartefakt, eine vorhandene Konfiguration oder eine
# registrierte geplante Aufgabe. Ein leeres Verzeichnis allein zählt bewusst nicht.
function Test-ExistingInstallation {
    foreach ($artefact in @($BridgeJar, $LiveJar)) {
        if (Test-Path -LiteralPath (Get-StagedPath (Join-Path $InstallPrefix "lib\$artefact"))) {
            return $true
        }
    }
    foreach ($file in @('bridge.properties', 'live-server.properties')) {
        if (Test-Path -LiteralPath (Get-StagedPath (Join-Path $ConfigDir $file))) { return $true }
    }
    if ([string]::IsNullOrWhiteSpace($StagingRoot)) {
        foreach ($taskName in @($BridgeTaskName, $LiveTaskName)) {
            if (Get-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue) { return $true }
        }
    }
    return $false
}

$installMode = if (Test-ExistingInstallation) { 'Upgrade' } else { 'Erstinstallation' }

Write-Host ""
Write-Host "============================================================"
Write-Host "$ProductName - $installMode"
Write-Host "============================================================"
Write-Host ""
if ($installMode -eq 'Upgrade') {
    Write-Host "Bestehende $ProductName-Installation gefunden."
} else {
    Write-Host "Es wurde keine bestehende $ProductName-Installation gefunden."
}
Write-Host ""
Write-Note "Rolle:         $Profile"
Write-Note "Quelle:        $DistPath ($($layout.Kind))"
Write-Note "Java:          $javaExe"
Write-Note "Programm:      $(Get-StagedPath $InstallPrefix)"
Write-Note "Konfiguration: $(Get-StagedPath $ConfigDir)"
Write-Host ""
if ($installMode -eq 'Upgrade') {
    Write-Host "Programmdateien werden aktualisiert."
    Write-Host "Einstellungen, Zugangsdaten und die importierte Startliste bleiben erhalten."
} else {
    Write-Host "$ProductName wird neu eingerichtet."
}
Write-Host "Die vorhandene WinLaufen-Installation wird nicht verändert."

# ------------------------------------------------------------ Dateien

foreach ($dir in @((Join-Path $InstallPrefix 'lib'), $ConfigDir, $StateDir, $LogDir)) {
    New-Item -ItemType Directory -Force -Path (Get-StagedPath $dir) | Out-Null
}
Protect-ConfigDirectory -Path $ConfigDir

if ($installBridge) {
    $bridgeExisted = Test-Path -LiteralPath (Get-StagedPath (Join-Path $InstallPrefix "lib\$BridgeJar"))
    Copy-Item -LiteralPath $bridgeSource -Destination (Get-StagedPath (Join-Path $InstallPrefix "lib\$BridgeJar")) -Force
    Write-Note "$(if ($bridgeExisted) { 'AKTUALISIERT' } else { 'NEU' }): Bridge-Programm"
}
if ($installLive) {
    $liveExisted = Test-Path -LiteralPath (Get-StagedPath (Join-Path $InstallPrefix "lib\$LiveJar"))
    Copy-Item -LiteralPath $liveSource -Destination (Get-StagedPath (Join-Path $InstallPrefix "lib\$LiveJar")) -Force
    Write-Note "$(if ($liveExisted) { 'AKTUALISIERT' } else { 'NEU' }): Live-Server-Programm"
}

$runtimeSource = Join-Path $DistPath 'runtime'
if (Test-Path -LiteralPath $runtimeSource) {
    $runtimeTarget = Get-StagedPath (Join-Path $InstallPrefix 'runtime')
    $runtimeExisted = Test-Path -LiteralPath $runtimeTarget
    if ($runtimeExisted) { Remove-Item -LiteralPath $runtimeTarget -Recurse -Force }
    Copy-Item -LiteralPath $runtimeSource -Destination $runtimeTarget -Recurse -Force
    Write-Note "$(if ($runtimeExisted) { 'AKTUALISIERT' } else { 'NEU' }): gebündelte Java-Runtime"
}

# ------------------------------------------------------------ Konfiguration
#
# Vorhandene Konfiguration wird niemals überschrieben. Defaults entstehen nur bei
# einer echten Erstinstallation, damit ein Upgrade eine bereits gepflegte
# WinLaufen-Adresse oder Target-Liste nicht zurücksetzt.

$bridgeConfig = Join-Path $ConfigDir 'bridge.properties'
$liveConfig   = Join-Path $ConfigDir 'live-server.properties'
# Freigegebene Bridges (#14): je Zeile Hash des Schluessels, Kennung, Name. Der Live
# Server liest die Datei, wartende Bridges schreibt er selbst.
$approvalsFile = Join-Path $ConfigDir 'live-server-bridges'
$pendingFile   = Join-Path $ConfigDir 'live-server-pending'

# Ein Schluessel der Bridge: 256 Zufallsbits, base64url ohne Auffuellung, wie
# BridgeKey.generate() in der Bridge.
function New-BridgeKey {
    $bytes = New-Object byte[] 32
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    return [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
}

function Get-BridgeKeyHash {
    param([string]$Key)
    $digest = [System.Security.Cryptography.SHA256]::Create().ComputeHash([System.Text.Encoding]::UTF8.GetBytes($Key))
    return (($digest | ForEach-Object { $_.ToString('x2') }) -join '')
}

function Get-BridgeKeyId {
    param([string]$Hash)
    $head = $Hash.Substring(0, 8).ToUpperInvariant()
    return "$($head.Substring(0, 4))-$($head.Substring(4, 4))"
}

function Initialize-ApprovalsFile {
    $path = Get-StagedPath $approvalsFile
    if (Test-Path -LiteralPath $path) { return }
    Set-Content -LiteralPath $path -Encoding UTF8 -Value ('# Freigegebene Bridges. Verwaltet mit --approve und --revoke; je Zeile Hash ' +
        'des Schluessels, Kennung, Name. Enthaelt keinen verwendbaren Schluessel.')
}

# All-in-One: Bridge und Live Server auf demselben Rechner. Der Installer gibt die
# lokale Bridge selbst frei; ein frueherer Standardschluessel (#34) wird ersetzt.
function Register-LocalBridge {
    $config = Get-StagedPath $bridgeConfig
    if (-not (Test-Path -LiteralPath $config)) { return }
    Initialize-ApprovalsFile
    $lines = Get-Content -LiteralPath $config
    $indexes = $lines | ForEach-Object { if ($_ -match '^outputs\.(\d+)\.type=LOCAL$') { $Matches[1] } }
    foreach ($localIndex in $indexes) {
        $prefix = "outputs.$localIndex.secret="
        $keyLine = $lines | Where-Object { $_.StartsWith($prefix) } | Select-Object -First 1
        $key = if ($keyLine) { $keyLine.Substring($prefix.Length) } else { '' }
        if ([string]::IsNullOrEmpty($key) -or $key -eq $DefaultSecret) {
            $key = New-BridgeKey
            # GetNewClosure: Update-PropertiesLines hat eine eigene Variable $index.
            $replacement = "$prefix$key"
            $transform = {
                param([string]$Line)
                if ($Line.StartsWith($prefix)) { return $replacement }
                return $Line
            }.GetNewClosure()
            Update-PropertiesLines -Path $config -Transform $transform | Out-Null
            if (-not $keyLine) { Add-Content -LiteralPath $config -Value $replacement -Encoding UTF8 }
            Write-Note "Lokale Bridge: eigener Verbindungsschluessel statt des frueheren Standardschluessels"
        }
        $hash = Get-BridgeKeyHash -Key $key
        $approvals = Get-StagedPath $approvalsFile
        if (-not (Select-String -LiteralPath $approvals -Pattern "^$hash " -Quiet)) {
            Add-Content -LiteralPath $approvals -Value "$hash $(Get-BridgeKeyId -Hash $hash) lokale Bridge" -Encoding UTF8
            Write-Note "Lokale Bridge am Live Server freigegeben: Kennung $(Get-BridgeKeyId -Hash $hash)"
        }
    }
}

# #34: Der fruehere Standardschluessel wird nicht mehr angenommen; die Pfade der
# Freigaben kommen in bestehende Dateien dazu.
function Update-LiveSecurityDefaults {
    param([string]$Path)
    $removed = Update-PropertiesLines -Path $Path -Transform {
        param([string]$Line)
        if ($Line -eq "winlaufen.live.secret=$DefaultSecret") {
            return '# Frueherer Standardschluessel entfernt; Bridges brauchen eine Freigabe.'
        }
        return $Line
    }
    if ($removed) {
        Write-Note "Früheren Standardschlüssel aus live-server.properties entfernt; Bridges auf anderen Rechnern brauchen eine Freigabe."
    }
    $text = Get-Content -LiteralPath $Path -Raw
    if ($text -notmatch '(?m)^winlaufen\.live\.approvals=') {
        Add-Content -LiteralPath $Path -Value "winlaufen.live.approvals=$approvalsFile" -Encoding UTF8
    }
    if ($text -notmatch '(?m)^winlaufen\.live\.pending=') {
        Add-Content -LiteralPath $Path -Value "winlaufen.live.pending=$pendingFile" -Encoding UTF8
    }
}

function Update-PropertiesLines {
    param([string]$Path, [scriptblock]$Transform)

    $bytes = [System.IO.File]::ReadAllBytes($Path)
    $hasUtf8Bom = $bytes.Length -ge 3 -and $bytes[0] -eq 0xEF -and
        $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF
    $offset = if ($hasUtf8Bom) { 3 } else { 0 }
    $content = [System.Text.Encoding]::UTF8.GetString($bytes, $offset, $bytes.Length - $offset)
    $newLine = if ($content.Contains("`r`n")) { "`r`n" } else { "`n" }
    $lines = [System.Text.RegularExpressions.Regex]::Split($content, '\r\n|\n')
    $changed = $false

    for ($index = 0; $index -lt $lines.Length; $index++) {
        $updatedLine = & $Transform $lines[$index]
        if ($updatedLine -ne $lines[$index]) {
            $lines[$index] = $updatedLine
            $changed = $true
        }
    }
    if (-not $changed) { return $false }

    $updated = [string]::Join($newLine, $lines)
    $encoding = New-Object System.Text.UTF8Encoding($hasUtf8Bom)
    [System.IO.File]::WriteAllText($Path, $updated, $encoding)
    return $true
}

function Update-BridgeNetworkDefaults {
    param([string]$Path)
    $changed = Update-PropertiesLines -Path $Path -Transform {
        param([string]$Line)
        if ($Line -eq 'bridge.control.bind=127.0.0.1') {
            return "bridge.control.bind=$ControlBind"
        }
        if ($Line -eq 'bridge.control.port=8090') {
            return "bridge.control.port=$ControlPort"
        }
        if ($Line -match '^outputs\.(\d+)\.endpoint=ws://127\.0\.0\.1:8081/bridge/v1/channels/local$') {
            return "outputs.$($Matches[1]).endpoint=ws://127.0.0.1:$LiveWsPort/bridge/v1/channels/local"
        }
        if ($Line -match '^outputs\.(\d+)\.endpoint=ws\\://127\.0\.0\.1\\:8081/bridge/v1/channels/local$') {
            return "outputs.$($Matches[1]).endpoint=ws\://127.0.0.1\:$LiveWsPort/bridge/v1/channels/local"
        }
        return $Line
    }
    if ($changed) {
        Write-Note "Frühere Installer-Netzwerkdefaults auf den festen Portblock migriert: $bridgeConfig"
    }
}

function Update-LiveNetworkDefaults {
    param([string]$Path)
    $changed = Update-PropertiesLines -Path $Path -Transform {
        param([string]$Line)
        if ($Line -eq 'winlaufen.live.http.port=8080') {
            return "winlaufen.live.http.port=$LiveHttpPort"
        }
        if ($Line -eq 'winlaufen.live.websocket.port=8081') {
            return "winlaufen.live.websocket.port=$LiveWsPort"
        }
        return $Line
    }
    if ($changed) {
        Write-Note "Frühere Installer-Netzwerkdefaults auf den festen Portblock migriert: $liveConfig"
    }
}

if ($installBridge) {
    $stagedBridgeConfig = Get-StagedPath $bridgeConfig
    if (Test-Path -LiteralPath $stagedBridgeConfig) {
        Update-BridgeNetworkDefaults -Path $stagedBridgeConfig
        Write-Note "BEIBEHALTEN: bestehende bridge.properties ($bridgeConfig)"
    } else {
        if ($Profile -eq 'AllInOne') {
            # All-in-One: lokaler Live Server als reguläres Output Target.
            #
            # Die Kommentare in dieser Datei sind bewusst reines ASCII. Eine
            # Properties-Datei wird von Editoren, PowerShell und java.util.Properties
            # unterschiedlich gelesen, und ein Umlaut darin ist genau die Stelle, an der
            # eine falsche Codepage sichtbar wird - ohne dass er irgendetwas erklaeren
            # wuerde, was ohne ihn unklar waere.
            $content = @"
# $ProductName - Bridge (Rolle: All-in-One)
# Erstellt bei der Installation.
# Konfiguration und Status: http://<bridge-ip>:$ControlPort/
# Erweiterte Einstellungen koennen hier direkt vorgenommen werden, zum Beispiel
# competition.timezone fuer eine Veranstaltung ausserhalb von Europe/Berlin.
config.version=2
source.type=WINLAUFEN
source.host=$DefaultSourceHost
bridge.control.bind=$ControlBind
bridge.control.port=$ControlPort
outputs.count=1
outputs.0.id=local
outputs.0.type=LOCAL
outputs.0.enabled=true
outputs.0.endpoint=ws://127.0.0.1:$LiveWsPort$IngestPathPrefix$LiveChannel
outputs.0.channelId=$LiveChannel
outputs.0.secret=$(New-BridgeKey)
presentation.showClub=true
presentation.showAssociation=true
presentation.showNation=false
presentation.showShooting=true
presentation.showMessages=false
"@
        } else {
            # Bridge only: gültig auch ohne Output Target. Kommentare wieder ASCII-only,
            # aus demselben Grund wie oben.
            $content = @"
# $ProductName - Bridge (Rolle: Bridge only)
# Erstellt bei der Installation. Noch ohne Output Target - das ist gueltig.
# Konfiguration und Status: http://<bridge-ip>:$ControlPort/
# Erweiterte Einstellungen koennen hier direkt vorgenommen werden, zum Beispiel
# competition.timezone fuer eine Veranstaltung ausserhalb von Europe/Berlin.
config.version=2
source.type=WINLAUFEN
source.host=$DefaultSourceHost
bridge.control.bind=$ControlBind
bridge.control.port=$ControlPort
outputs.count=0
presentation.showClub=true
presentation.showAssociation=true
presentation.showNation=false
presentation.showShooting=true
presentation.showMessages=false
"@
        }
        Set-Content -LiteralPath $stagedBridgeConfig -Value $content -Encoding UTF8
        Write-Note "NEU: bridge.properties ($bridgeConfig)"
    }
}

if ($installLive) {
    $stagedLiveConfig = Get-StagedPath $liveConfig
    if (Test-Path -LiteralPath $stagedLiveConfig) {
        Update-LiveNetworkDefaults -Path $stagedLiveConfig
        Update-LiveSecurityDefaults -Path $stagedLiveConfig
        Write-Note "BEIBEHALTEN: bestehende live-server.properties ($liveConfig)"
    } else {
        $content = @"
# $ProductName - Live Server
# Erstellt bei der Installation.
# Rein technische Deployment-Parameter. Keine Veranstalter-Konfiguration.
# Aenderungen wirken nach einem Neustart der geplanten Aufgabe des Live Servers.
winlaufen.live.http.bind=$LiveHttpBind
winlaufen.live.http.port=$LiveHttpPort
winlaufen.live.websocket.bind=$LiveWsBind
winlaufen.live.websocket.port=$LiveWsPort
winlaufen.live.channel=$LiveChannel
# Bridges werden einmal freigegeben; ein eigener fester Schluessel bleibt moeglich:
# winlaufen.live.secret=<wert>
winlaufen.live.approvals=$approvalsFile
winlaufen.live.pending=$pendingFile
"@
        Set-Content -LiteralPath $stagedLiveConfig -Value $content -Encoding UTF8
        Write-Note "NEU: live-server.properties ($liveConfig)"
    }
    Protect-SecretFile -Path $stagedLiveConfig
    Initialize-ApprovalsFile
    if ($installBridge) { Register-LocalBridge }
}

# Konten von Bridge Control (#56, Standard „Lokale Benutzerkonten“): Der Installer
# legt admin mit eigenem Zufallspasswort an und zeigt es genau einmal an; vorhandene
# Konten bleiben. Gehasht wird in der Bridge selbst. java.exe statt javaw.exe, weil
# nur so die Ausgabe ankommt.
$accountsFile = Join-Path $ConfigDir 'bridge-control-users'
$initialAccount = $null
if ($installBridge -and [string]::IsNullOrWhiteSpace($StagingRoot)) {
    $consoleJava = Join-Path (Split-Path -Parent $javaExe) 'java.exe'
    $accountOutput = & $consoleJava "-D$BridgeConfigProperty=$bridgeConfig" -jar (Join-Path $InstallPrefix "lib\$BridgeJar") --create-initial-account 2>&1
    if ($LASTEXITCODE -eq 0) {
        $initialAccount = ($accountOutput | Out-String).Trim()
    } elseif ($LASTEXITCODE -eq 1) {
        Write-Note "BEIBEHALTEN: Konten von Bridge Control ($accountsFile)"
    } else {
        Write-Warning "Konto für Bridge Control nicht angelegt: $($accountOutput | Out-String)"
    }
    if (Test-Path -LiteralPath $accountsFile) { Protect-SecretFile -Path $accountsFile }
}

# Die Startliste gehört dem Veranstalter und wird nie angefasst. Sie hier zu
# nennen, erspart die Frage, ob sie das Upgrade überlebt hat.
if (Test-Path -LiteralPath (Get-StagedPath (Join-Path $ConfigDir 'startlist.properties'))) {
    Write-Note "BEIBEHALTEN: importierte Startliste ($ConfigDir\startlist.properties)"
}

# ------------------------------------------------------------ Startargumente
#
# Die geplanten Aufgaben starten die Java-Prozesse DIREKT. Frueher lag dazwischen
# cmd.exe mit einer Batchdatei, und genau das war der Fehler: javaw.exe ist ein
# GUI-Subsystem-Programm, auf das cmd.exe nicht wartet. cmd war sofort fertig, die
# Aufgabe fiel auf Ready zurueck, und der Java-Prozess lief losgeloest weiter.
# Stop-ScheduledTask beendete danach nur noch eine Huelle, die es gar nicht mehr
# gab - der Dienst lief unbeirrt weiter und musste von Hand erschlagen werden.
#
# Startet die Aufgabe javaw.exe selbst, ist der verfolgte Prozess der Dienst.
# Stop beendet ihn wirklich, Start erzeugt eine neue PID, und Aufgabenzustand,
# Prozess und Portbelegung sagen dasselbe aus.

$bridgeArguments = @()
if ($installBridge) {
    $bridgeArguments = @("-D$BridgeConfigProperty=$bridgeConfig", '-jar',
        (Join-Path $InstallPrefix "lib\$BridgeJar"))
}

$liveArguments = @()
if ($installLive) {
    # Die Aufgabe nennt nur den Pfad der Datei; der Live Server liest seine Werte
    # selbst daraus. So steht das Secret weder in der Prozesskommandozeile noch in
    # der Aktion der Aufgabe, die jedes lokale Konto lesen kann (#31), und eine
    # spaetere Aenderung der Datei wirkt nach einem Neustart der Aufgabe.
    $liveArguments = @("-D$LiveConfigProperty=$liveConfig", '-jar',
        (Join-Path $InstallPrefix "lib\$LiveJar"))
}

# Aus fruheren Installationen: die Startskripte werden nicht mehr verwendet.
foreach ($stale in @('start-bridge.cmd', 'start-live-server.cmd', 'start-live-server.ps1')) {
    $stalePath = Get-StagedPath (Join-Path $InstallPrefix $stale)
    if (Test-Path -LiteralPath $stalePath) {
        Remove-Item -LiteralPath $stalePath -Force -ErrorAction SilentlyContinue
    }
}

# ------------------------------------------------------------ Geplante Aufgaben

function ConvertTo-CommandLineArgument {
    param([string]$Value)

    # Windows uebergibt Argumente als eine einzige Zeichenkette, die der Zielprozess
    # mit CommandLineToArgvW wieder zerlegt. Diese Funktion setzt genau dessen Regeln
    # um, damit Leerzeichen, Backslashes und Anfuehrungszeichen in Pfaden und Secrets
    # unveraendert beim Java-Prozess ankommen.
    if ($Value.Length -gt 0 -and $Value -notmatch '[\s"]') { return $Value }
    $builder = New-Object System.Text.StringBuilder
    [void]$builder.Append('"')
    $index = 0
    while ($index -lt $Value.Length) {
        $backslashes = 0
        while ($index -lt $Value.Length -and $Value[$index] -eq [char]'\') {
            $backslashes++
            $index++
        }
        if ($index -eq $Value.Length) {
            [void]$builder.Append('\' * ($backslashes * 2))
        } elseif ($Value[$index] -eq [char]'"') {
            [void]$builder.Append('\' * ($backslashes * 2 + 1))
            [void]$builder.Append('"')
            $index++
        } else {
            [void]$builder.Append('\' * $backslashes)
            [void]$builder.Append($Value[$index])
            $index++
        }
    }
    [void]$builder.Append('"')
    return $builder.ToString()
}

function Register-BackgroundTask {
    param([string]$TaskName, [string]$Executable, [string[]]$Arguments)

    # Kein cmd.exe und kein PowerShell dazwischen: Der Prozess, den die Aufgabe
    # startet, ist der Dienst selbst. Nur so beendet Stop-ScheduledTask ihn auch.
    $action = New-ScheduledTaskAction -Execute $Executable `
        -Argument (($Arguments | ForEach-Object { ConvertTo-CommandLineArgument $_ }) -join ' ')
    $trigger = New-ScheduledTaskTrigger -AtStartup
    $principal = New-ScheduledTaskPrincipal -UserId 'SYSTEM' -LogonType ServiceAccount -RunLevel Highest
    $settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
        -StartWhenAvailable -RestartCount 3 -RestartInterval (New-TimeSpan -Minutes 1) `
        -ExecutionTimeLimit ([TimeSpan]::Zero)

    # Idempotent: eine vorhandene Aufgabe wird ersetzt, nicht dupliziert.
    $taskExisted = [bool](Get-ScheduledTask -TaskName $TaskName -ErrorAction SilentlyContinue)
    Unregister-ScheduledTask -TaskName $TaskName -Confirm:$false -ErrorAction SilentlyContinue
    Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $trigger `
        -Principal $principal -Settings $settings -Description "$ProductName" | Out-Null
    Start-ScheduledTask -TaskName $TaskName
    Write-Note "$(if ($taskExisted) { 'AKTUALISIERT' } else { 'NEU' }): geplante Aufgabe $TaskName"
}

function Remove-BackgroundTask {
    param([string]$TaskName)
    if (Get-ScheduledTask -TaskName $TaskName -ErrorAction SilentlyContinue) {
        Stop-ScheduledTask -TaskName $TaskName -ErrorAction SilentlyContinue
        Unregister-ScheduledTask -TaskName $TaskName -Confirm:$false
        Write-Note "Nicht zur Rolle gehörenden Dienst entfernt: $TaskName"
    }
}

function Test-TaskRunning {
    param([string]$TaskName)
    $task = Get-ScheduledTask -TaskName $TaskName -ErrorAction SilentlyContinue
    return ($task -and $task.State -eq 'Running')
}

function Test-HttpEndpoint {
    param([int]$Port)
    try {
        $response = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/" -UseBasicParsing `
            -TimeoutSec 2 -ErrorAction Stop
        return ($response.StatusCode -eq 200)
    } catch {
        return $false
    }
}

function Wait-InstalledRuntime {
    param([string]$TaskName, [int[]]$Ports, [int]$HttpPort)

    $ready = $false
    foreach ($attempt in 1..20) {
        $listenersReady = $true
        foreach ($port in $Ports) {
            if (-not (Get-ListenerOwner -Port $port)) { $listenersReady = $false }
        }
        if ((Test-TaskRunning -TaskName $TaskName) -and $listenersReady -and
                (Test-HttpEndpoint -Port $HttpPort)) {
            $ready = $true
            break
        }
        Start-Sleep -Seconds 1
    }
    if (-not $ready) {
        $state = (Get-ScheduledTask -TaskName $TaskName -ErrorAction SilentlyContinue).State
        throw "Hintergrunddienst '$TaskName' wurde nicht betriebsbereit (Status: $state).`n`nDie Installation wurde nicht erfolgreich abgeschlossen."
    }

    Start-Sleep -Seconds 3
    $stable = Test-TaskRunning -TaskName $TaskName
    foreach ($port in $Ports) {
        if (-not (Get-ListenerOwner -Port $port)) { $stable = $false }
    }
    if (-not (Test-HttpEndpoint -Port $HttpPort)) { $stable = $false }
    if (-not $stable) {
        throw "Hintergrunddienst '$TaskName' blieb während der Startphase nicht betriebsbereit.`n`nDie Installation wurde nicht erfolgreich abgeschlossen."
    }
}

function Get-LocalOutputState {
    param($Status)
    if (-not $Status) { return 'UNBEKANNT' }
    $local = $Status.outputs | Where-Object { $_.targetId -eq 'local' } |
        Select-Object -First 1
    if (-not $local) { return 'UNBEKANNT' }
    return [string]$local.state
}

function Get-BridgeOperationalDiagnostic {
    try {
        $config = Invoke-RestMethod -Uri "http://127.0.0.1:$ControlPort/api/v1/config" `
            -TimeoutSec 2 -ErrorAction Stop
        $status = $null
        $attempts = if ($Profile -eq 'AllInOne') { 3 } else { 1 }
        foreach ($attempt in 1..$attempts) {
            $status = Invoke-RestMethod -Uri "http://127.0.0.1:$ControlPort/api/v1/status" `
                -TimeoutSec 2 -ErrorAction Stop
            if ($Profile -ne 'AllInOne' -or
                    (Get-LocalOutputState -Status $status) -eq 'CONNECTED') {
                break
            }
            if ($attempt -lt $attempts) { Start-Sleep -Seconds 1 }
        }
        return [pscustomobject]@{
            Available = $true
            Config = $config
            Status = $status
            Error = $null
        }
    } catch {
        return [pscustomobject]@{
            Available = $false
            Config = $null
            Status = $null
            Error = $_.Exception.Message
        }
    }
}

if ([string]::IsNullOrWhiteSpace($StagingRoot) -and -not $SkipTasks) {
    if ($installLive) {
        Register-BackgroundTask -TaskName $LiveTaskName -Executable $javaExe -Arguments $liveArguments
    }
    if ($installBridge) {
        Register-BackgroundTask -TaskName $BridgeTaskName -Executable $javaExe -Arguments $bridgeArguments
    }

    if ($installLive) {
        Wait-InstalledRuntime -TaskName $LiveTaskName `
            -Ports @($LiveHttpPort, $LiveWsPort) -HttpPort $LiveHttpPort
    }
    if ($installBridge) {
        Wait-InstalledRuntime -TaskName $BridgeTaskName `
            -Ports @($ControlPort) -HttpPort $ControlPort
    }
    $localRuntimeValidated = $true

    # Windows verwaltet ausschließlich die eigenen eingehenden Regeln. Die
    # Synchronisierung erfolgt erst nach erfolgreicher Runtime-Validierung.
    Sync-WindowsFirewallRules

    # Beim Profilwechsel bleibt die alte Aufgabe bis zum erfolgreichen Start
    # der gewünschten Runtime als einfache Rückfallmöglichkeit registriert.
    if (-not $installLive) {
        Remove-BackgroundTask -TaskName $LiveTaskName
    }
    if (-not $installBridge) {
        Remove-BackgroundTask -TaskName $BridgeTaskName
    }

    # Quellen und Output Targets werden erst nach erfolgreicher lokaler
    # Installation diagnostiziert. Ihr Verbindungszustand ist niemals ein
    # Installationsfehler.
    if ($installBridge) {
        $bridgeDiagnostic = Get-BridgeOperationalDiagnostic
    }
}

} catch {
    $installationFailure = $_
    if ($installationWasStopped -and $previouslyRunningTasks.Count -gt 0) {
        Write-Warning "Installation fehlgeschlagen; zuvor laufende WinLaufen-Web-Aufgaben werden erneut gestartet."
        Restore-PreviouslyRunningTasks -TaskNames $previouslyRunningTasks
    }
    throw $installationFailure
}

# ------------------------------------------------------------ Abschlussmeldung

function Write-BridgeOperationalDiagnostic {
    param($Diagnostic)

    if (-not $Diagnostic -or -not $Diagnostic.Available) {
        Write-Host "  WARNUNG: Der aktuelle Bridge-Verbindungsstatus konnte nicht gelesen werden."
        Write-Host "  Die lokale Installation ist erfolgreich; Betriebsstatus später in Bridge Control prüfen."
        return
    }

    $sourceState = [string]$Diagnostic.Status.sourceHealth
    $sourceHost = [string]$Diagnostic.Config.sourceHost
    $sourcePort = [int]$Diagnostic.Config.sourcePort
    Write-Host "WinLaufen-Quelle:"
    if ($sourceState -eq 'CONNECTED') {
        Write-Host "  OK: CONNECTED"
    } else {
        Write-Host "  WARNUNG: $sourceState"
    }
    Write-Host "  Ziel: ${sourceHost}:$sourcePort"
    if ($sourceState -ne 'CONNECTED') {
        Write-Host @"

  Die Bridge wurde erfolgreich installiert. WinLaufen ist derzeit nicht verbunden.
  Nächste Schritte:
  - In WinLaufen die Wettkampfdatei öffnen und Abwicklung → Sprecher-PC… → Verbinden
    wählen. Die Bridge verbindet sich danach von selbst nach wenigen
    Sekunden; Bridge Control zeigt den Zustand.
  - Host/IP in Bridge Control prüfen.
  - TCP $SourcePort zwischen Bridge und WinLaufen-PC prüfen.
  - Falls WinLaufen auf einem anderen Rechner läuft, dessen Host/IP in Bridge Control eintragen.
"@
    }

    Write-Host ""
    Write-Host "Output Targets:"
    $targets = @($Diagnostic.Config.targets)
    if ($targets.Count -eq 0) {
        Write-Host "  HINWEIS: keine Output Targets konfiguriert."
        Write-Host "  Targets können später in Bridge Control eingetragen werden."
        return
    }

    foreach ($target in $targets) {
        $runtime = $Diagnostic.Status.outputs | Where-Object {
            $_.targetId -eq $target.id
        } | Select-Object -First 1
        $state = if ($runtime) { [string]$runtime.state } else { 'UNBEKANNT' }

        Write-Host ""
        Write-Host "  Output Target:"
        Write-Host "    ID: $($target.id)"
        Write-Host "    Typ: $($target.type)"
        Write-Host "    Endpoint: $($target.endpoint)"
        try {
            $targetUri = [Uri][string]$target.endpoint
            Write-Host "    Ziel: $($targetUri.Host):$($targetUri.Port)"
        } catch {
            # Die gespeicherte URL bleibt sichtbar; ein Diagnosefehler blockiert
            # die bereits erfolgreiche lokale Installation nicht.
        }
        if (-not [bool]$target.enabled) {
            Write-Host "    Status: deaktiviert"
        } elseif ($state -eq 'CONNECTED') {
            Write-Host "    OK: CONNECTED"
        } else {
            Write-Host "    WARNUNG: $state"
            if ($Profile -eq 'AllInOne' -and $target.id -eq 'local') {
                Write-Host @"

    WARNUNG: Der lokale Datenpfad Bridge -> Live Server ist noch nicht verbunden.
    Bridge und Live Server wurden erfolgreich installiert.
    Prüfen Sie Bridge Control und die lokale Target-Konfiguration.
"@
            } else {
                Write-Host @"

    Das Target ist derzeit nicht erreichbar. Die Bridge wurde trotzdem erfolgreich installiert.
    Prüfen:
    - Presentation Node installiert und gestartet?
    - Host/IP bzw. URL korrekt?
    - TCP $LiveWsPort erreichbar?
    - Channel/Secret korrekt?
    - Firewall/VLAN/Router?
"@
            }
        }
    }
}

function Write-InstallationReport {
    Write-Host ""
    Write-Host "============================================================"
    Write-Host "$ProductName - $installMode erfolgreich"
    Write-Host "============================================================"
    if ($installMode -eq 'Upgrade') {
        Write-Host ""
        Write-Host "AKTUALISIERT"
        if ($installBridge) { Write-Host "  Bridge" }
        if ($installLive) { Write-Host "  Live Server" }
        Write-Host "  Geplante Aufgaben"
        Write-Host ""
        Write-Host "BEIBEHALTEN"
        Write-Host "  Konfiguration in $ConfigDir"
        if (Test-Path -LiteralPath (Get-StagedPath (Join-Path $ConfigDir 'startlist.properties'))) {
            Write-Host "  importierte Startliste"
        }
        Write-Host "  Veranstaltungsdaten in $StateDir"
    } else {
        Write-Host ""
        Write-Host "NEU ANGELEGT"
        if ($installBridge) { Write-Host "  Bridge" }
        if ($installLive) { Write-Host "  Live Server" }
        Write-Host "  Konfiguration in $ConfigDir"
        Write-Host "  Datenverzeichnis $StateDir"
        Write-Host "  Geplante Aufgaben"
        Write-Host "  Firewallregeln"
    }
    Write-Host ""
    Write-Host "UNVERÄNDERT"
    Write-Host "  WinLaufen"
    Write-Host ""
    Write-Host "Lokale Komponenten:"
    if ($localRuntimeValidated) {
        if ($installBridge) {
            Write-Host "  OK: Bridge Service             läuft"
            Write-Host "  OK: Bridge Control             TCP $ControlPort erreichbar"
        }
        if ($installLive) {
            Write-Host "  OK: Live Server                läuft"
            Write-Host "  OK: Web View                   TCP $LiveHttpPort erreichbar"
            Write-Host "  OK: Live WebSocket             TCP $LiveWsPort lauscht"
        }
    } else {
        if ($installBridge) { Write-Host "  HINWEIS: Bridge installiert; Startprüfung wurde übersprungen." }
        if ($installLive) { Write-Host "  HINWEIS: Live Server installiert; Startprüfung wurde übersprungen." }
    }

    Write-Host ""
    Write-Host "Verbindungen / Betriebsbereitschaft:"
    if ($installBridge -and $localRuntimeValidated) {
        Write-BridgeOperationalDiagnostic -Diagnostic $bridgeDiagnostic
    } elseif ($installBridge) {
        Write-Host "  HINWEIS: nach dem Dienststart in Bridge Control prüfen."
    }
}

Write-InstallationReport

Write-Host ""
Write-Host "Windows Defender Firewall: erforderliche eingehende TCP-Regeln wurden"
Write-Host "für die Netzwerkprofile Private und Domain eingerichtet. Die Ergebnisanzeige"
Write-Host "(TCP 44440 und 44441) ist im Profil Public nur aus dem lokalen Subnetz"
Write-Host "erreichbar; Bridge Control (TCP 44442) dort nicht."

if ($installLive) {
    Write-Host @"

Bridges auf anderen Rechnern schreiben erst nach einer Freigabe an diesen Live
Server; siehe INSTALLATION.md, Abschnitt „Bridge am Live Server freigeben“.
"@
}

if (-not $installBridge) {
    $approveJava = Join-Path $InstallPrefix 'runtime\bin\java.exe'
    if (-not (Test-Path -LiteralPath (Get-StagedPath $approveJava))) { $approveJava = $javaExe -replace 'javaw\.exe$', 'java.exe' }
    Write-Host @"

Nächster Schritt auf dem Rechner mit der Bridge: in Bridge Control als Ziel
  ws://<Adresse dieses Rechners>:$LiveWsPort$IngestPathPrefix$LiveChannel
eintragen. Die Bridge wartet dann auf die Freigabe und nennt ihre Kennung.
Freigeben hier in einer PowerShell als Administrator:
  & "$approveJava" ``
    "-D$LiveConfigProperty=$liveConfig" ``
    -jar "$(Join-Path $InstallPrefix "lib\$LiveJar")" --approve <Kennung>
"@
}

# Ein neu angelegtes Konto steht als letzter, eingerahmter Block da, damit es im
# Terminal nicht überlesen wird. Überschrift und Kontozeile liest die Setup-EXE
# aus (WinLaufenWeb-Setup.iss); beide bleiben wörtlich so.
if ($initialAccount) {
    Write-Host @"

============================================================
  BITTE NOTIEREN: Anmeldung an Bridge Control
============================================================
Anmeldung an Bridge Control (wird nur jetzt angezeigt, bitte notieren):
  $($initialAccount -replace '^Bridge Control: ', '')
Ändern: winlaufen-web --reset-admin-password (Terminal als Administrator)
        oder Startmenü → „Sprecher-Web – Passwort ändern“;
        siehe INSTALLATION.md, Abschnitt „Bridge Control: Anmeldung“.
============================================================
"@ -ForegroundColor Yellow
}
