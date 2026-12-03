<#
.SYNOPSIS
    Verwaltungskommando von WinLaufen Web unter Windows (#13, #56).

.DESCRIPTION
    winlaufen-web --help | --version | --upgrade [SETUP-EXE] [--yes]
                  | --reset-admin-password [BENUTZER]

    --upgrade lädt die Setup-EXE des neuesten GitHub Release, prüft sie gegen
    SHA256SUMS und führt sie aus; mit einer angegebenen Setup-EXE wird diese
    verwendet. Die Setup-EXE ruft Install-WinLaufenWeb.ps1 auf; dieses Skript
    installiert nichts selbst. Die Startmenü-Einträge rufen dieses Skript mit
    --start-menu auf: Dann startet der Setup-Assistent mit Oberfläche, und das
    Fenster bleibt am Ende offen.

    Die Adresse winlaufen-web-upgrade: (Aktualisierung aus Bridge Control, #13)
    ruft --upgrade --from-browser auf. Das Kommando fragt dann nur nach, wenn
    Bridge Control keinen frischen Auftrag meldet (update.requestPending im
    Status), und führt das Setup mit Fortschrittsanzeige ohne die Seiten des
    Assistenten aus; die Rückfrage des Setups, solange WinLaufen Daten liefert,
    bleibt. Das Fenster bleibt am Ende offen und nennt das Ergebnis.

    Rückgabecodes: 0 Erfolg oder nichts zu tun, 1 Fehler, 2 ungültiger Aufruf.
#>

# Diese Datei ist UTF-8 MIT BOM gespeichert, und das muss so bleiben.
# Windows PowerShell 5.1 liest ein .ps1 ohne BOM nicht als UTF-8, sondern in der
# ANSI-Codepage des Systems. Jeder Umlaut wird dann als zwei falsche Zeichen
# gelesen, und zwar bereits beim Parsen und nicht erst bei der Ausgabe. Ein
# Editor, der den BOM entfernt, bringt den Fehler also zurueck. PowerShell 7
# kommt mit BOM ebenso zurecht. Siehe Issue #5; die Installer-Tests pruefen es.

$ErrorActionPreference = 'Stop'

$Repository    = 'richtertoralf/winlaufen-web'
$UninstallKey  = 'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\{DAE494E2-DFAE-4630-969B-78AD558E7CDA}_is1'
$InstallPrefix = Join-Path $env:ProgramFiles 'WinLaufen Web'
$BridgeConfig  = Join-Path $env:ProgramData 'WinLaufen Web\bridge.properties'
$BridgeJar     = Join-Path $InstallPrefix 'lib\winlaufen-web-bridge.jar'
$Headers       = @{ 'User-Agent' = 'winlaufen-web-update'; 'Accept' = 'application/vnd.github+json' }

$Usage = @'
Verwendung: winlaufen-web BEFEHL

  --help                              diese Hilfe
  --version                           installierte Version
  --upgrade [SETUP-EXE] [--yes]       neuestes Release (oder diese Setup-EXE)
                                      installieren; --yes ohne Rückfrage
  --reset-admin-password [BENUTZER]   Passwort für Bridge Control setzen
                                      (als Administrator)
'@

# ------------------------------------------------------------ Hilfsfunktionen

$StartMenu = $false
$FromBrowser = $false
$StatusUrl = 'http://127.0.0.1:44442/api/v1/status'

function Exit-Command {
    param([int]$Code)
    if ($StartMenu) { [void](Read-Host "`nEnter schließt dieses Fenster") }
    exit $Code
}

# Hat Bridge Control die Aktualisierung gerade angefordert (#13)? Nur lesend; ohne
# Antwort oder ohne das Feld gilt: kein Auftrag, also mit Rückfrage.
function Test-UpdateRequested {
    try {
        $status = Invoke-RestMethod -Uri $StatusUrl -TimeoutSec 3 -UseBasicParsing
        return ($status.update.requestPending -eq $true)
    } catch {
        return $false
    }
}

function Get-InstalledVersion {
    (Get-ItemProperty -LiteralPath $UninstallKey -ErrorAction SilentlyContinue).DisplayVersion
}

function ConvertTo-ReleaseVersion {
    param([string]$Text)
    $parsed = $null
    if ([version]::TryParse(($Text -replace '^v', ''), [ref]$parsed)) { return $parsed }
    return $null
}

function Test-Administrator {
    $principal = New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())
    return $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}

function Get-LatestSetup {
    [Net.ServicePointManager]::SecurityProtocol =
        [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
    $release = Invoke-RestMethod -Uri "https://api.github.com/repos/$Repository/releases/latest" `
                                 -Headers $Headers -TimeoutSec 30
    $latest = $release.tag_name -replace '^v', ''
    if (-not (ConvertTo-ReleaseVersion $latest)) { throw "Unerwartete Release-Kennung: $($release.tag_name)" }
    $setupName = "winlaufen-web-$latest-windows-x64-setup.exe"
    $setupAsset = $release.assets | Where-Object { $_.name -eq $setupName } | Select-Object -First 1
    $sumsAsset = $release.assets | Where-Object { $_.name -eq 'SHA256SUMS' } | Select-Object -First 1
    if (-not $setupAsset -or -not $sumsAsset) {
        throw "Das Release $latest enthält keine Setup-Datei für Windows ($setupName)."
    }
    [pscustomobject]@{ Version = $latest; Name = $setupName; Setup = $setupAsset; Sums = $sumsAsset }
}

function Save-VerifiedSetup {
    param($Latest)
    $workDir = Join-Path $env:TEMP ("winlaufen-web-update-" + [guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $workDir | Out-Null
    $setupPath = Join-Path $workDir $Latest.Name
    $sumsPath = Join-Path $workDir 'SHA256SUMS'
    Write-Host "Lade $($Latest.Name) ..."
    Invoke-WebRequest -Uri $Latest.Setup.browser_download_url -OutFile $setupPath -Headers $Headers -UseBasicParsing
    Invoke-WebRequest -Uri $Latest.Sums.browser_download_url -OutFile $sumsPath -Headers $Headers -UseBasicParsing

    $expected = $null
    foreach ($line in (Get-Content -LiteralPath $sumsPath)) {
        $fields = $line.Trim() -split '\s+'
        if ($fields.Count -eq 2 -and $fields[1].TrimStart('*') -eq $Latest.Name) { $expected = $fields[0] }
    }
    if (-not $expected) { throw "SHA256SUMS nennt $($Latest.Name) nicht." }
    if ((Get-FileHash -LiteralPath $setupPath -Algorithm SHA256).Hash -ne $expected.ToUpperInvariant()) {
        Remove-Item -LiteralPath $setupPath -Force
        throw "Prüfsumme der Setup-Datei stimmt nicht. Die Datei wurde gelöscht; nichts wurde installiert."
    }
    Write-Host "Prüfsumme in Ordnung."
    return $setupPath
}

# ------------------------------------------------------------ Befehle

function Invoke-Upgrade {
    param([string]$Package, [bool]$Yes)
    $installed = Get-InstalledVersion
    Write-Host "Installiert:      $(if ($installed) { $installed } else { 'unbekannt' })"

    if ($Package) {
        if (-not (Test-Path -LiteralPath $Package -PathType Leaf)) { throw "Setup-Datei nicht gefunden: $Package" }
        $setupPath = (Resolve-Path -LiteralPath $Package).Path
        Write-Host "Setup-Datei:      $setupPath"
    } else {
        $latest = Get-LatestSetup
        Write-Host "Neuestes Release: $($latest.Version)"
        $installedVersion = ConvertTo-ReleaseVersion $installed
        if ($installedVersion -and $installedVersion -ge (ConvertTo-ReleaseVersion $latest.Version)) {
            Write-Host "Sprecher-Web ist aktuell. Nichts zu tun."
            return 0
        }
    }

    if ($FromBrowser -and -not $Yes) {
        if (Test-UpdateRequested) {
            Write-Host "Aktualisierung in Bridge Control bestätigt."
            $Yes = $true
        } else {
            Write-Host "Bridge Control hat keine Aktualisierung angefordert; deshalb hier die Rückfrage."
        }
    }

    if (-not $Yes) {
        Write-Host ""
        Write-Host "Die Aktualisierung unterbricht die Live-Anzeige für etwa eine Minute."
        Write-Host "Einstellungen, Zugangsdaten und die importierte Startliste bleiben erhalten."
        $answer = Read-Host "Jetzt aktualisieren? [j/N]"
        if ($answer -notmatch '^\s*(j|ja)\s*$') {
            Write-Host "Nichts geändert."
            return 0
        }
    }
    if (-not $Package) { $setupPath = Save-VerifiedSetup $latest }

    if ($FromBrowser) {
        # Fortschrittsanzeige ohne die Seiten des Assistenten. Ohne /SUPPRESSMSGBOXES,
        # damit die Rückfrage des Setups erscheint, solange WinLaufen Daten liefert.
        $report = Join-Path $env:TEMP ("winlaufen-web-report-" + [guid]::NewGuid().ToString('N') + '.txt')
        Write-Host "Das Setup startet; bitte die Windows-Abfrage bestätigen. Das dauert etwa eine Minute."
        try {
            $process = Start-Process -FilePath $setupPath -Wait -PassThru `
                -ArgumentList '/SILENT', '/NORESTART', "/REPORT=`"$report`""
            if (Test-Path -LiteralPath $report) { Get-Content -LiteralPath $report -Encoding UTF8 | Write-Host }
        } finally {
            Remove-Item -LiteralPath $report -Force -ErrorAction SilentlyContinue
        }
        switch ($process.ExitCode) {
            0 { Write-Host "Aktualisierung abgeschlossen: Sprecher-Web $(Get-InstalledVersion)."; return 0 }
            2 { Write-Host "Nicht aktualisiert: abgebrochen, bevor die Einrichtung begann (zum Beispiel die Windows-Abfrage abgelehnt)."; return 1 }
            7 { Write-Host "Nicht aktualisiert: WinLaufen liefert gerade Daten, oder die Einrichtung ist fehlgeschlagen (siehe oben)." -ForegroundColor Red; return 1 }
            default { Write-Host "Nicht aktualisiert: Setup endete mit Code $($process.ExitCode)." -ForegroundColor Red; return 1 }
        }
    }

    if ($StartMenu) {
        Write-Host "Der Setup-Assistent startet; bitte die Windows-Abfrage bestätigen."
        Start-Process -FilePath $setupPath
        return 0
    }

    # Im Terminal ohne Oberfläche; den Bericht des PowerShell-Installers gibt die
    # Setup-EXE in eine Datei, die hier gezeigt und danach gelöscht wird (sie kann
    # ein neues Passwort enthalten).
    $report = Join-Path $env:TEMP ("winlaufen-web-report-" + [guid]::NewGuid().ToString('N') + '.txt')
    Write-Host "Setup läuft ohne Oberfläche; bitte die Windows-Abfrage bestätigen. Das dauert etwa eine Minute."
    try {
        $process = Start-Process -FilePath $setupPath -Wait -PassThru `
            -ArgumentList '/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', "/REPORT=`"$report`""
        if (Test-Path -LiteralPath $report) { Get-Content -LiteralPath $report -Encoding UTF8 | Write-Host }
    } finally {
        Remove-Item -LiteralPath $report -Force -ErrorAction SilentlyContinue
    }
    switch ($process.ExitCode) {
        0 { Write-Host "Aktualisierung abgeschlossen."; return 0 }
        7 { Write-Host "Abgebrochen: WinLaufen liefert gerade Daten, oder die Einrichtung ist fehlgeschlagen (siehe oben)." -ForegroundColor Red; return 1 }
        default { Write-Host "Setup endete mit Code $($process.ExitCode)." -ForegroundColor Red; return 1 }
    }
}

# Prüft die Voraussetzungen und liefert den Java-Aufruf. Aufgerufen wird Java im
# Hauptteil, damit die Ein- und Ausgabe am Terminal bleibt und nicht als
# Rückgabewert einer Funktion eingesammelt wird.
function Get-ResetAdminPasswordCommand {
    param([string]$User)
    if (-not (Test-Administrator)) {
        if ($StartMenu) {
            $arguments = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', "`"$PSCommandPath`"",
                           '--reset-admin-password', '--start-menu')
            if ($User) { $arguments += "`"$User`"" }
            Start-Process -FilePath 'powershell.exe' -ArgumentList $arguments -Verb RunAs
            exit 0
        }
        throw "Bitte das Terminal als Administrator öffnen."
    }
    if (-not (Test-Path -LiteralPath $BridgeJar) -or -not (Test-Path -LiteralPath $BridgeConfig)) {
        throw "Auf diesem Rechner ist keine Bridge installiert (zum Beispiel Rolle Presentation Node)."
    }
    $java = Join-Path $InstallPrefix 'runtime\bin\java.exe'
    if (-not (Test-Path -LiteralPath $java)) { $java = 'java.exe' }
    $commandArguments = @("-Dwinlaufen.bridge.config=$BridgeConfig", '-jar', $BridgeJar, '--reset-admin-password')
    if ($User) { $commandArguments += $User }
    return [pscustomobject]@{ Java = $java; Arguments = $commandArguments }
}

# ------------------------------------------------------------ Aufruf

$command = $null
$operand = $null
$yes = $false
$invalid = $false
foreach ($argument in $args) {
    switch ($argument) {
        '--start-menu' { $StartMenu = $true }
        # Aufruf über die Adresse winlaufen-web-upgrade: (#13); das Fenster bleibt offen.
        '--from-browser' { $FromBrowser = $true; $StartMenu = $true }
        '--yes' { $yes = $true }
        { $_ -in '--help', '--version', '--upgrade', '--reset-admin-password' } {
            if ($command) { $invalid = $true } else { $command = $argument }
        }
        default {
            if ($argument.StartsWith('--') -or $operand -or
                $command -notin '--upgrade', '--reset-admin-password') { $invalid = $true }
            else { $operand = $argument }
        }
    }
}
if ($yes -and $command -ne '--upgrade') { $invalid = $true }
if ($FromBrowser -and ($command -ne '--upgrade' -or $operand)) { $invalid = $true }
if (-not $command -or $invalid) {
    Write-Host $Usage
    Exit-Command 2
}

try {
    switch ($command) {
        '--help' { Write-Host $Usage; $code = 0 }
        '--version' {
            $installed = Get-InstalledVersion
            Write-Host "Sprecher-Web $(if ($installed) { $installed } else { 'unbekannt' })"
            $code = 0
        }
        '--upgrade' { $code = Invoke-Upgrade -Package $operand -Yes $yes }
        '--reset-admin-password' {
            $reset = Get-ResetAdminPasswordCommand -User $operand
            do {
                & $reset.Java @($reset.Arguments)
                $code = if ($LASTEXITCODE -eq 0) { 0 } else { 1 }
                # Aus dem Startmenü nach einem Tippfehler nicht neu öffnen müssen.
                $again = 'n'
                if ($code -ne 0 -and $StartMenu) { $again = Read-Host "Noch einmal versuchen? [J/n]" }
            } while ($code -ne 0 -and $again -notmatch '^\s*(n|nein)\s*$')
        }
    }
} catch {
    Write-Host "FEHLER: $($_.Exception.Message)" -ForegroundColor Red
    if ($command -eq '--upgrade') {
        Write-Host "Nichts wurde installiert. Die Setup-Datei gibt es auch auf der Release-Seite:"
        Write-Host "  https://github.com/$Repository/releases/latest"
    }
    $code = 1
}
Exit-Command $code
