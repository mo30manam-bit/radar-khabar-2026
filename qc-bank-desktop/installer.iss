#define MyAppName "QC BANK"
#define MyAppVersion "1.0.7"
#define MyAppPublisher "QC BANK"

[Setup]
AppId={{4F35F5D8-1E4E-4F29-9C4B-9D8F3A25B712}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppPublisher={#MyAppPublisher}
DefaultDirName={localappdata}\Programs\QC BANK
DefaultGroupName=QC BANK
UninstallDisplayName=QC BANK
UninstallDisplayIcon={app}\QC-BANK.exe
OutputDir=..\dist
OutputBaseFilename=QC-BANK-Desktop-Setup
ArchitecturesInstallIn64BitMode=x64
; Previous installations may be under Program Files. Elevation prevents Win32 error 5
; when updating files in that existing installation directory.
PrivilegesRequired=admin
Uninstallable=yes
UsePreviousAppDir=yes
CloseApplications=yes
RestartApplications=no
SetupLogging=yes
Compression=lzma2
SolidCompression=yes
WizardStyle=modern

[Files]
; Install the complete self-contained publish folder, including WPF native dependencies.
Source: "bin\Release\net8.0-windows10.0.26100.0\win-x64\publish\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{group}\QC BANK"; Filename: "{app}\QC-BANK.exe"
Name: "{autodesktop}\QC BANK"; Filename: "{app}\QC-BANK.exe"; Tasks: desktopicon

[Tasks]
Name: "desktopicon"; Description: "ساخت میانبر روی دسکتاپ"; GroupDescription: "میانبرها:"

[Run]
Filename: "{app}\QC-BANK.exe"; Description: "اجرای QC BANK"; Flags: postinstall nowait skipifsilent
