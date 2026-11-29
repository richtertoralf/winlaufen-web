; Setup-EXE für WinLaufen Web unter Windows (#13), gebaut mit Inno Setup 6.
;
; Die EXE ist nur eine Hülle: Sie fragt die Rolle ab und ruft den vorhandenen
; PowerShell-Installer auf. Die gesamte Installationslogik bleibt in
; Install-WinLaufenWeb.ps1 und Uninstall-WinLaufenWeb.ps1.
;
; Bauen aus einer fertigen Distribution (build-dist.ps1 -WithRuntime):
;   ISCC.exe /DAppVersion=1.2.3 /DDistDir=<dist> /O<Ausgabe> WinLaufenWeb-Setup.iss
;
; Befehlszeile der EXE zusätzlich zu den Inno-Setup-Parametern:
;   /PROFILE=AllInOne|BridgeOnly|PresentationNode   Rolle vorwählen
;   Deinstallation: /PURGE=yes entfernt bei /SILENT auch Konfiguration und Daten.
;
; Diese Datei ist UTF-8 mit BOM gespeichert; Inno Setup liest sie sonst nicht
; als UTF-8.

#ifndef AppVersion
  #define AppVersion "0.0.0-dev"
#endif
#ifndef DistDir
  #define DistDir "..\..\dist"
#endif

; Feste Kennung: Daran erkennt Windows eine vorhandene Installation. Nie ändern.
#define AppIdValue "{DAE494E2-DFAE-4630-969B-78AD558E7CDA}"

[Setup]
AppId={{#AppIdValue}
AppName=WinLaufen Web
AppVersion={#AppVersion}
AppVerName=WinLaufen Web {#AppVersion}
; Eigener Ordner für Deinstallationsprogramm und Skriptkopie: Die Programmdateien
; unter „WinLaufen Web“ verwaltet allein der PowerShell-Installer. Läge das
; Deinstallationsprogramm dort, wäre es beim Löschen des Ordners gesperrt.
DefaultDirName={commonpf64}\WinLaufen Web Setup
DisableDirPage=yes
UsePreviousAppDir=no
DisableProgramGroupPage=yes
DisableReadyMemo=no
UninstallDisplayName=WinLaufen Web
PrivilegesRequired=admin
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0
CloseApplications=no
RestartIfNeededByRun=no
OutputBaseFilename=winlaufen-web-{#AppVersion}-windows-x64-setup
Compression=lzma2
SolidCompression=yes
WizardStyle=modern

[Languages]
Name: "de"; MessagesFile: "compiler:Languages\German.isl"

[Files]
; Die Distribution wird nur vorübergehend entpackt; installiert wird sie vom
; PowerShell-Installer (siehe PrepareToInstall).
Source: "{#DistDir}\*"; DestDir: "{tmp}\dist"; Excludes: "\installer\linux\*,\installer\common\*.sh"; Flags: dontcopy recursesubdirs
; Für die Deinstallation über „Apps“.
Source: "{#DistDir}\installer\windows\Uninstall-WinLaufenWeb.ps1"; DestDir: "{app}"; Flags: ignoreversion

[Code]
const
  BridgeTask = 'WinLaufen Web Bridge';
  LiveTask = 'WinLaufen Web Live Server';
  StatusUrl = 'http://127.0.0.1:44442/api/v1/status';

var
  RolePage: TInputOptionWizardPage;
  ReportPage: TOutputMsgMemoWizardPage;
  ProgressPage: TOutputProgressWizardPage;
  DetectedRole: Integer;

function PowerShellExe: String;
begin
  Result := ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe');
end;

function Quote(const S: String): String;
var
  Value: String;
begin
  Value := S;
  StringChangeEx(Value, '''', '''''', True);
  Result := '''' + Value + '''';
end;

function TaskExists(const Name: String): Boolean;
var
  Code: Integer;
begin
  Result := Exec(ExpandConstant('{sys}\schtasks.exe'), '/Query /TN "' + Name + '"', '',
    SW_HIDE, ewWaitUntilTerminated, Code) and (Code = 0);
end;

// 0 All-in-One, 1 Bridge only, 2 Presentation Node, -1 keine Installation.
function FindInstalledRole: Integer;
var
  Bridge, Live: Boolean;
begin
  Bridge := TaskExists(BridgeTask);
  Live := TaskExists(LiveTask);
  if Bridge and Live then Result := 0
  else if Bridge then Result := 1
  else if Live then Result := 2
  else Result := -1;
end;

function ProfileName(Index: Integer): String;
begin
  case Index of
    1: Result := 'BridgeOnly';
    2: Result := 'PresentationNode';
  else
    Result := 'AllInOne';
  end;
end;

function RoleLabel(Index: Integer): String;
begin
  case Index of
    1: Result := 'Bridge only';
    2: Result := 'Presentation Node';
  else
    Result := 'All-in-One';
  end;
end;

function InstalledVersion: String;
begin
  if not RegQueryStringValue(HKLM, 'Software\Microsoft\Windows\CurrentVersion\Uninstall\{#AppIdValue}_is1',
    'DisplayVersion', Result) then
    Result := 'unbekannt (Installation aus dem ZIP-Paket)';
end;

function ExistingInstallation: Boolean;
begin
  Result := (DetectedRole >= 0) or DirExists(ExpandConstant('{commonpf64}\WinLaufen Web\lib'));
end;

function ProfileIndexFromParam: Integer;
var
  Value: String;
begin
  Value := Lowercase(ExpandConstant('{param:PROFILE|}'));
  if Value = 'allinone' then Result := 0
  else if Value = 'bridgeonly' then Result := 1
  else if Value = 'presentationnode' then Result := 2
  else Result := -1;
end;

function SelectedProfile: Integer;
begin
  if RolePage <> nil then Result := RolePage.SelectedValueIndex
  else Result := 0;
end;

// Liefert die WinLaufen-Quelle gerade Daten an die lokale Bridge?
function SourceDeliversData: Boolean;
var
  Http: Variant;
  Body: String;
begin
  Result := False;
  try
    Http := CreateOleObject('WinHttp.WinHttpRequest.5.1');
    Http.SetTimeouts(2000, 2000, 2000, 2000);
    Http.Open('GET', StatusUrl, False);
    Http.Send('');
    if Http.Status = 200 then
    begin
      Body := Http.ResponseText;
      StringChangeEx(Body, ' ', '', True);
      Result := Pos('"sourceHealth":"CONNECTED"', Body) > 0;
    end;
  except
    Result := False;
  end;
end;

procedure InitializeWizard;
var
  Info: String;
  Preselect: Integer;
begin
  DetectedRole := FindInstalledRole;
  if ExistingInstallation then
  begin
    Info := 'Vorhandene Installation: Version ' + InstalledVersion;
    if DetectedRole >= 0 then Info := Info + ', Rolle ' + RoleLabel(DetectedRole);
    Info := Info + '.' + #13#10 + 'Neue Version: {#AppVersion}.' + #13#10 +
      'Konfiguration, Startliste und Veranstaltungsdaten bleiben erhalten.';
  end else
    Info := 'Erstinstallation, Version {#AppVersion}.';

  RolePage := CreateInputOptionPage(wpWelcome, 'Rolle dieses Rechners',
    'Welche Aufgabe übernimmt dieser Rechner?', Info, True, False);
  RolePage.Add('All-in-One: Bridge und Live Server auf diesem Rechner');
  RolePage.Add('Bridge only: nur die Bridge, der Live Server läuft auf einem anderen Rechner');
  RolePage.Add('Presentation Node: nur Live Server mit Web View, für Bridges auf anderen Rechnern');

  Preselect := ProfileIndexFromParam;
  if Preselect < 0 then Preselect := DetectedRole;
  if Preselect < 0 then Preselect := 0;
  RolePage.SelectedValueIndex := Preselect;

  ProgressPage := CreateOutputProgressPage('WinLaufen Web wird eingerichtet',
    'Bitte warten, das dauert etwa eine Minute.');

  ReportPage := CreateOutputMsgMemoPage(wpInfoAfter, 'Ergebnis',
    'Bericht des Installers',
    'Wird hier eine Anmeldung an Bridge Control angezeigt, bitte jetzt notieren: ' +
    'Sie erscheint nur dieses eine Mal.', '');
end;

function UpdateReadyMemo(Space, NewLine, MemoUserInfoInfo, MemoDirInfo, MemoTypeInfo,
  MemoComponentsInfo, MemoGroupInfo, MemoTasksInfo: String): String;
begin
  Result := 'Rolle:' + NewLine + Space + RoleLabel(SelectedProfile) + NewLine + NewLine +
    'Version:' + NewLine + Space + '{#AppVersion}';
  if ExistingInstallation then
    Result := Result + NewLine + NewLine + 'Vorhandene Installation:' + NewLine + Space +
      InstalledVersion + NewLine + Space + 'Konfiguration und Daten bleiben erhalten.';
end;

function LastLines(Lines: TStringList; Count: Integer): String;
var
  I, First: Integer;
begin
  Result := '';
  First := Lines.Count - Count;
  if First < 0 then First := 0;
  for I := First to Lines.Count - 1 do
    Result := Result + Lines[I] + #13#10;
end;

// Der PowerShell-Installer läuft vor dem Kopieren der eigenen Dateien. Scheitert
// er, bricht das Setup ab, ohne sich unter „Apps“ einzutragen.
function PrepareToInstall(var NeedsRestart: Boolean): String;
var
  Dist, Script, LogFile, Params: String;
  Code: Integer;
  Output: TStringList;
begin
  Result := '';
  if SourceDeliversData then
    if SuppressibleMsgBox('WinLaufen liefert gerade Daten an WinLaufen Web, vermutlich läuft ein Wettkampf.' + #13#10#13#10 +
      'Die Einrichtung unterbricht die Live-Anzeige für etwa eine Minute. Trotzdem fortfahren?',
      mbConfirmation, MB_YESNO or MB_DEFBUTTON2, IDNO) <> IDYES then
    begin
      Result := 'Abgebrochen, weil WinLaufen gerade Daten liefert. Bitte nach dem Wettkampf erneut starten.';
      exit;
    end;

  ProgressPage.SetText('Der PowerShell-Installer richtet Programm, Dienste und Firewallregeln ein.', '');
  ProgressPage.ProgressBar.Style := npbstMarquee;
  ProgressPage.Show;
  Output := TStringList.Create;
  try
    ExtractTemporaryFiles('{tmp}\dist\*');
    Dist := ExpandConstant('{tmp}\dist');
    Script := Dist + '\installer\windows\Install-WinLaufenWeb.ps1';
    LogFile := ExpandConstant('{tmp}\install.log');
    Params := '-NoProfile -ExecutionPolicy Bypass -Command "try { & ' + Quote(Script) +
      ' -Profile ' + ProfileName(SelectedProfile) + ' -DistPath ' + Quote(Dist) +
      ' *>&1 | Out-File -LiteralPath ' + Quote(LogFile) + ' -Encoding utf8; exit 0 }' +
      ' catch { $_ | Out-File -LiteralPath ' + Quote(LogFile) + ' -Append -Encoding utf8; exit 1 }"';
    if not Exec(PowerShellExe, Params, Dist, SW_HIDE, ewWaitUntilTerminated, Code) then
    begin
      Result := 'PowerShell konnte nicht gestartet werden: ' + SysErrorMessage(Code);
      exit;
    end;
    if FileExists(LogFile) then Output.LoadFromFile(LogFile);
    DeleteFile(LogFile);
    if Code <> 0 then
    begin
      Result := 'Die Einrichtung ist fehlgeschlagen. Ende des Berichts:' + #13#10#13#10 + LastLines(Output, 20);
      exit;
    end;
    ReportPage.RichEditViewer.Lines.Assign(Output);
  finally
    Output.Free;
    ProgressPage.Hide;
  end;
end;

procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
var
  Purge: Boolean;
  Params: String;
  Code: Integer;
begin
  if CurUninstallStep <> usUninstall then exit;
  if UninstallSilent then
    Purge := Lowercase(ExpandConstant('{param:PURGE|no}')) = 'yes'
  else
    Purge := MsgBox('Sollen auch Konfiguration, Startliste und Veranstaltungsdaten entfernt werden?' + #13#10#13#10 +
      ExpandConstant('{commonappdata}\WinLaufen Web') + #13#10#13#10 +
      'Nein: Sie bleiben für eine spätere Neuinstallation erhalten.',
      mbConfirmation, MB_YESNO or MB_DEFBUTTON2) = IDYES;
  Params := '-NoProfile -ExecutionPolicy Bypass -File "' +
    ExpandConstant('{app}\Uninstall-WinLaufenWeb.ps1') + '"';
  if Purge then Params := Params + ' -Purge';
  if not Exec(PowerShellExe, Params, ExpandConstant('{sys}'), SW_HIDE, ewWaitUntilTerminated, Code) or (Code <> 0) then
    SuppressibleMsgBox('Die Deinstallation hat einen Fehler gemeldet (Code ' + IntToStr(Code) + '). ' +
      'Bitte Uninstall-WinLaufenWeb.ps1 aus dem ZIP-Paket als Administrator ausführen.',
      mbError, MB_OK, IDOK);
end;
