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
;   /REPORT=<Datei>   Bericht des Installers in diese Datei (für winlaufen-web --upgrade)
;   Deinstallation: /PURGE=yes entfernt bei /SILENT auch Konfiguration und Daten.
;
; Die Setup-EXE legt das Verwaltungskommando winlaufen-web (PATH) und zwei
; Startmenü-Einträge an, die es aufrufen: aktualisieren und Passwort ändern.
; Mit Bridge registriert sie dazu die Adresse winlaufen-web-upgrade: für die
; Aktualisierung aus Bridge Control (Abschnitt [Registry]).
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
AppName=Sprecher-Web
AppVersion={#AppVersion}
AppVerName=Sprecher-Web {#AppVersion}
; Eigener Ordner für Deinstallationsprogramm und Skriptkopie: Die Programmdateien
; unter „WinLaufen Web“ verwaltet allein der PowerShell-Installer. Läge das
; Deinstallationsprogramm dort, wäre es beim Löschen des Ordners gesperrt.
DefaultDirName={commonpf64}\WinLaufen Web Setup
DisableDirPage=yes
UsePreviousAppDir=no
DisableProgramGroupPage=yes
DisableReadyMemo=no
UninstallDisplayName=Sprecher-Web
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
ChangesEnvironment=yes

[Languages]
Name: "de"; MessagesFile: "compiler:Languages\German.isl"

[Files]
; Die Distribution wird nur vorübergehend entpackt; installiert wird sie vom
; PowerShell-Installer (siehe PrepareToInstall).
Source: "{#DistDir}\*"; DestDir: "{tmp}\dist"; Excludes: "\installer\linux\*,\installer\common\*.sh"; Flags: dontcopy recursesubdirs
; Für die Deinstallation über „Apps“.
Source: "{#DistDir}\installer\windows\Uninstall-WinLaufenWeb.ps1"; DestDir: "{app}"; Flags: ignoreversion
; Verwaltungskommando winlaufen-web (--upgrade, --reset-admin-password). Im PATH liegt nur
; winlaufen-web.cmd; läge das Skript daneben, nähme die PowerShell das Skript und scheiterte
; an der Ausführungsrichtlinie von Windows.
Source: "{#DistDir}\installer\windows\winlaufen-web.ps1"; DestDir: "{app}\command"; Flags: ignoreversion
Source: "{#DistDir}\installer\windows\winlaufen-web.cmd"; DestDir: "{app}"; Flags: ignoreversion

[InstallDelete]
; Der Startmenü-Ordner wird bei jeder Installation neu angelegt, passend zur Rolle.
; Früherer Name des Startmenü-Ordners (vor 0.5.1).
Type: filesandordirs; Name: "{autoprograms}\WinLaufen Web"
Type: filesandordirs; Name: "{autoprograms}\Sprecher-Web"
; Frühere Versionen legten das Skript des Kommandos in den PATH (siehe [Files]).
Type: files; Name: "{app}\winlaufen-web.ps1"

[Icons]
; Alle Einträge beginnen mit dem Anzeigenamen „Sprecher-Web“ (PRODUCT_SPEC §1), damit die
; Suche im Startmenü sie findet. Ordner, Aufgaben und Kommando behalten ihre technischen Namen.
Name: "{autoprograms}\Sprecher-Web\Sprecher-Web – Bridge Control öffnen"; Filename: "http://127.0.0.1:44442/"; Comment: "Veranstalter-Oberfläche im Browser öffnen"; Check: HasBridge
Name: "{autoprograms}\Sprecher-Web\Sprecher-Web – Ergebnisanzeige öffnen"; Filename: "http://127.0.0.1:44440/"; Comment: "Web View im Browser öffnen"; Check: HasLiveServer
Name: "{autoprograms}\Sprecher-Web\Sprecher-Web – aktualisieren"; Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -ExecutionPolicy Bypass -File ""{app}\command\winlaufen-web.ps1"" --upgrade --start-menu"; WorkingDir: "{app}"; Comment: "Neuestes Release von Sprecher-Web installieren"
Name: "{autoprograms}\Sprecher-Web\Sprecher-Web – Passwort ändern"; Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -ExecutionPolicy Bypass -File ""{app}\command\winlaufen-web.ps1"" --reset-admin-password --start-menu"; WorkingDir: "{app}"; Comment: "Passwort für die Anmeldung an Bridge Control setzen"; Check: HasBridge

[Registry]
; Adresse winlaufen-web-upgrade: für die Aktualisierung aus Bridge Control (#13, Weg B).
; Der Befehl enthält keinen Platzhalter für den Link: Dessen Inhalt erreicht das Kommando nicht. FriendlyAppName ist der Name,
; den der Browser in seiner Rückfrage nennt („… versucht, Sprecher-Web zu öffnen“).
Root: HKLM; Subkey: "Software\Classes\winlaufen-web-upgrade"; ValueType: none; Flags: deletekey; Check: not HasBridge
Root: HKLM; Subkey: "Software\Classes\winlaufen-web-upgrade"; ValueType: string; ValueName: ""; ValueData: "URL:Sprecher-Web aktualisieren"; Flags: uninsdeletekey; Check: HasBridge
Root: HKLM; Subkey: "Software\Classes\winlaufen-web-upgrade"; ValueType: string; ValueName: "URL Protocol"; ValueData: ""; Check: HasBridge
Root: HKLM; Subkey: "Software\Classes\winlaufen-web-upgrade\shell\open"; ValueType: string; ValueName: "FriendlyAppName"; ValueData: "Sprecher-Web"; Check: HasBridge
Root: HKLM; Subkey: "Software\Classes\winlaufen-web-upgrade\shell\open\command"; ValueType: string; ValueName: ""; ValueData: """{sys}\WindowsPowerShell\v1.0\powershell.exe"" -NoProfile -ExecutionPolicy Bypass -File ""{app}\command\winlaufen-web.ps1"" --upgrade --from-browser"; Check: HasBridge

[Run]
Filename: "http://127.0.0.1:44442/"; Description: "Bridge Control im Browser öffnen"; Flags: postinstall shellexec nowait skipifsilent; Check: HasBridge
Filename: "http://127.0.0.1:44440/"; Description: "Ergebnisanzeige im Browser öffnen"; Flags: postinstall shellexec nowait skipifsilent unchecked; Check: HasLiveServer

[Code]
const
  BridgeTask = 'WinLaufen Web Bridge';
  LiveTask = 'WinLaufen Web Live Server';
  StatusUrl = 'http://127.0.0.1:44442/api/v1/status';

var
  RolePage: TInputOptionWizardPage;
  ReportPage: TOutputMsgMemoWizardPage;
  ProgressPage: TOutputProgressWizardPage;
  AccountPage: TWizardPage;
  AccountUser, AccountPassword: TNewEdit;
  AccountNoted: TNewCheckBox;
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

function HasBridge: Boolean;
begin
  Result := SelectedProfile <> 2;
end;

function HasLiveServer: Boolean;
begin
  Result := SelectedProfile <> 1;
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

procedure AccountNotedClick(Sender: TObject);
begin
  WizardForm.NextButton.Enabled := AccountNoted.Checked;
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
      'Einstellungen, Zugangsdaten und die importierte Startliste bleiben erhalten.';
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

  ProgressPage := CreateOutputProgressPage('Sprecher-Web wird eingerichtet',
    'Bitte warten, das dauert etwa eine Minute.');

  // Eigene Seite für ein neu angelegtes Konto: Im langen Bericht würde das
  // Passwort leicht überlesen. Weiter erst nach dem Häkchen.
  AccountPage := CreateCustomPage(wpInfoAfter, 'Anmeldung an Bridge Control',
    'Bitte jetzt notieren: Das Passwort wird nur dieses eine Mal angezeigt.');
  with TNewStaticText.Create(AccountPage) do
  begin
    Parent := AccountPage.Surface;
    WordWrap := True;
    Width := AccountPage.SurfaceWidth;
    Caption := 'Ohne diese Anmeldung lassen sich in Bridge Control keine Einstellungen speichern, ' +
      'etwa die Adresse von WinLaufen oder eine Startliste.';
  end;
  with TNewStaticText.Create(AccountPage) do
  begin
    Parent := AccountPage.Surface;
    Top := ScaleY(48);
    Caption := 'Benutzer:';
  end;
  AccountUser := TNewEdit.Create(AccountPage);
  AccountUser.Parent := AccountPage.Surface;
  AccountUser.Top := ScaleY(66);
  AccountUser.Width := AccountPage.SurfaceWidth;
  AccountUser.ReadOnly := True;
  AccountUser.Font.Name := 'Consolas';
  AccountUser.Font.Size := 14;
  with TNewStaticText.Create(AccountPage) do
  begin
    Parent := AccountPage.Surface;
    Top := ScaleY(108);
    Caption := 'Passwort:';
  end;
  AccountPassword := TNewEdit.Create(AccountPage);
  AccountPassword.Parent := AccountPage.Surface;
  AccountPassword.Top := ScaleY(126);
  AccountPassword.Width := AccountPage.SurfaceWidth;
  AccountPassword.ReadOnly := True;
  AccountPassword.Font.Name := 'Consolas';
  AccountPassword.Font.Size := 14;
  AccountNoted := TNewCheckBox.Create(AccountPage);
  AccountNoted.Parent := AccountPage.Surface;
  AccountNoted.Top := ScaleY(176);
  AccountNoted.Width := AccountPage.SurfaceWidth;
  AccountNoted.Caption := 'Ich habe Benutzer und Passwort notiert.';
  AccountNoted.OnClick := @AccountNotedClick;

  ReportPage := CreateOutputMsgMemoPage(AccountPage.ID, 'Ergebnis',
    'Bericht des Installers', 'Der vollständige Bericht des PowerShell-Installers.', '');
end;

function ShouldSkipPage(PageID: Integer): Boolean;
begin
  Result := (AccountPage <> nil) and (PageID = AccountPage.ID) and (AccountPassword.Text = '');
end;

procedure CurPageChanged(CurPageID: Integer);
begin
  if (AccountPage <> nil) and (CurPageID = AccountPage.ID) then
    WizardForm.NextButton.Enabled := AccountNoted.Checked;
  // WinLaufen gibt seine Daten erst nach „Verbinden“ heraus; das kann WinLaufen
  // Web nicht selbst auslösen.
  if (CurPageID = wpFinished) and HasBridge then
    WizardForm.FinishedLabel.Caption := 'Sprecher-Web läuft im Hintergrund und startet mit Windows.' + #13#10#13#10 +
      'Nächster Schritt: In WinLaufen die Wettkampfdatei öffnen und ' +
      'Abwicklung → Sprecher-PC… → Verbinden wählen. Die Bridge verbindet sich danach von selbst, ' +
      'nach wenigen Sekunden; Bridge Control zeigt den Zustand.' + #13#10#13#10 +
      'Bridge Control und Ergebnisanzeige finden Sie im Startmenü unter „Sprecher-Web“.';
  // Der längere Text braucht mehr Höhe; die Häkchen darunter rücken nach, statt
  // den letzten Satz zu überdecken.
  if CurPageID = wpFinished then
  begin
    WizardForm.AdjustLabelHeight(WizardForm.FinishedLabel);
    WizardForm.RunList.Top := WizardForm.FinishedLabel.Top + WizardForm.FinishedLabel.Height + ScaleY(12);
  end;
end;

// Der PowerShell-Installer gibt ein neu angelegtes Konto als Zeile
// "Benutzer <Name>, Passwort <Passwort>" unter dieser Überschrift aus
// (AccountCommand, Install-WinLaufenWeb.ps1).
procedure ReadNewAccount(Lines: TStringList);
var
  I, Comma: Integer;
  Line: String;
begin
  for I := 0 to Lines.Count - 2 do
    if Pos('Anmeldung an Bridge Control (wird nur jetzt angezeigt', Lines[I]) = 1 then
    begin
      Line := Trim(Lines[I + 1]);
      Comma := Pos(', Passwort ', Line);
      if (Pos('Benutzer ', Line) = 1) and (Comma > 0) then
      begin
        AccountUser.Text := Copy(Line, 10, Comma - 10);
        AccountPassword.Text := Trim(Copy(Line, Comma + 11, Length(Line)));
      end;
    end;
end;

function UpdateReadyMemo(Space, NewLine, MemoUserInfoInfo, MemoDirInfo, MemoTypeInfo,
  MemoComponentsInfo, MemoGroupInfo, MemoTasksInfo: String): String;
begin
  Result := 'Rolle:' + NewLine + Space + RoleLabel(SelectedProfile) + NewLine + NewLine +
    'Version:' + NewLine + Space + '{#AppVersion}';
  if ExistingInstallation then
    Result := Result + NewLine + NewLine + 'Vorhandene Installation:' + NewLine + Space +
      InstalledVersion + NewLine + Space + 'Einstellungen, Zugangsdaten und die importierte Startliste bleiben erhalten.';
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
  Dist, Script, LogFile, Params, ReportFile: String;
  Code: Integer;
  Output: TStringList;
begin
  Result := '';
  ReportFile := ExpandConstant('{param:REPORT|}');
  if SourceDeliversData then
    if SuppressibleMsgBox('WinLaufen liefert gerade Daten an Sprecher-Web, vermutlich läuft ein Wettkampf.' + #13#10#13#10 +
      'Während der Einrichtung (etwa eine Minute) sind die Live-Ergebnisse von Sprecher-Web nicht erreichbar. ' +
      'WinLaufen und die Zeitnahme laufen ungestört weiter; in WinLaufen muss nichts bestätigt werden. ' +
      'Sprecher-Web verbindet sich danach von selbst wieder. ' +
      'Die Ergebnisliste erscheint danach erst wieder mit der nächsten Zeitnahme.' + #13#10#13#10 +
      'Trotzdem fortfahren?',
      mbConfirmation, MB_YESNO or MB_DEFBUTTON2, IDNO) <> IDYES then
    begin
      Result := 'Abgebrochen, weil WinLaufen gerade Daten liefert. Bitte nach dem Wettkampf erneut starten.';
      if ReportFile <> '' then SaveStringToFile(ReportFile, Result + #13#10, False);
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
    // winlaufen-web --upgrade zeigt den Bericht im Terminal und löscht die Datei.
    if (ReportFile <> '') and FileExists(LogFile) then FileCopy(LogFile, ReportFile, False);
    DeleteFile(LogFile);
    if Code <> 0 then
    begin
      Result := 'Die Einrichtung ist fehlgeschlagen. Ende des Berichts:' + #13#10#13#10 + LastLines(Output, 20);
      exit;
    end;
    ReportPage.RichEditViewer.Lines.Assign(Output);
    ReadNewAccount(Output);
  finally
    Output.Free;
    ProgressPage.Hide;
  end;
end;

// Das Programmverzeichnis der Setup-Dateien steht im PATH, damit
// winlaufen-web in jedem Terminal erreichbar ist.
const
  EnvironmentKey = 'SYSTEM\CurrentControlSet\Control\Session Manager\Environment';

function PathContains(const Paths, Dir: String): Boolean;
begin
  Result := Pos(';' + Uppercase(Dir) + ';', ';' + Uppercase(Paths) + ';') > 0;
end;

procedure AddToPath(const Dir: String);
var
  Paths: String;
begin
  if not RegQueryStringValue(HKLM, EnvironmentKey, 'Path', Paths) then Paths := '';
  if PathContains(Paths, Dir) then exit;
  if (Paths <> '') and (Copy(Paths, Length(Paths), 1) <> ';') then Paths := Paths + ';';
  RegWriteExpandStringValue(HKLM, EnvironmentKey, 'Path', Paths + Dir);
end;

procedure RemoveFromPath(const Dir: String);
var
  Paths: String;
begin
  if not RegQueryStringValue(HKLM, EnvironmentKey, 'Path', Paths) then exit;
  if not PathContains(Paths, Dir) then exit;
  Paths := ';' + Paths + ';';
  StringChangeEx(Paths, ';' + Dir + ';', ';', True);
  RegWriteExpandStringValue(HKLM, EnvironmentKey, 'Path', Copy(Paths, 2, Length(Paths) - 2));
end;

procedure CurStepChanged(CurStep: TSetupStep);
begin
  if CurStep = ssPostInstall then AddToPath(ExpandConstant('{app}'));
end;

procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
var
  Purge: Boolean;
  Params: String;
  Code: Integer;
begin
  if CurUninstallStep = usPostUninstall then RemoveFromPath(ExpandConstant('{app}'));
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
