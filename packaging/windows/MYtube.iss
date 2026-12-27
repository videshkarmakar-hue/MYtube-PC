; MYtube Windows wizard installer (Inno Setup 6).
; Build: .\build-wizard-installer.ps1  (or by hand: ISCC.exe /DAppVersion=1.0.5 packaging\windows\MYtube.iss)
; The app image it packs is jpackage's, from :desktop:createDistributable
; (desktop\build\compose\binaries\main\app\MYtube: MYtube.exe + app\ + runtime\,
; JRE and libmpv included, so the other PC needs no Java and no admin rights.)

#ifndef AppVersion
  #define AppVersion "1.0.17"
#endif
#ifndef AppSourceDir
  #define AppSourceDir "..\..\desktop\build\compose\binaries\main\app\MYtube"
#endif

[Setup]
; Keep in step with upgradeUuid in desktop/build.gradle.kts, so updates replace, not duplicate.
AppId={{6F1D1C8E-3C43-4A8E-9A55-1B6A8F2A7C11}
AppName=MYtube
AppVersion={#AppVersion}
AppVerName=MYtube {#AppVersion}
VersionInfoVersion={#AppVersion}
VersionInfoProductVersion={#AppVersion}
VersionInfoProductTextVersion={#AppVersion}
AppPublisher=MYtube
AppCopyright=GPL-3.0
MinVersion=10.0
; Per-user install: no admin/UAC on the other PC, in the standard per-user location.
DefaultDirName={localappdata}\Programs\MYtube
DefaultGroupName=MYtube
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
WizardStyle=modern
SetupIconFile=..\..\desktop\icon.ico
; the wizard's own logo pictures (packaging\windows): the new MYtube mark, same as desktop\icon.ico
WizardImageFile=wizard-large.bmp
WizardSmallImageFile=wizard-small.png
LicenseFile=..\..\LICENSE
UninstallDisplayIcon={app}\MYtube.exe
UninstallDisplayName=MYtube
CloseApplications=yes
RestartApplications=no
Compression=lzma2
SolidCompression=yes
OutputDir=..\..\dist
OutputBaseFilename=MYtube-{#AppVersion}-win-x64-setup

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"

[Files]
Source: "{#AppSourceDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{group}\MYtube"; Filename: "{app}\MYtube.exe"
Name: "{group}\Uninstall MYtube"; Filename: "{uninstallexe}"
Name: "{autodesktop}\MYtube"; Filename: "{app}\MYtube.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\MYtube.exe"; Description: "{cm:LaunchProgram,MYtube}"; Flags: nowait postinstall skipifsilent
