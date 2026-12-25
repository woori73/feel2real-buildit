# CodiPC.exe 한 개를 만든다. 쓰는 법: publish.ps1 -Source <prepare.sh로 받은 폴더> -Out <폴더>
param([Parameter(Mandatory)][string]$Source, [Parameter(Mandatory)][string]$Out, [string]$Version = "1.0.0")
$ErrorActionPreference = "Stop"
dotnet publish "$Source/windows/src/Benson.Windows/Benson.Windows.csproj" -c Release -r win-x64 --self-contained true `
    -p:PublishSingleFile=true -p:IncludeNativeLibrariesForSelfExtract=true -p:EnableCompressionInSingleFile=true `
    -p:Version=$Version -p:DebugType=none -p:DebugSymbols=false -o $Out --nologo
if ($LASTEXITCODE -ne 0) { throw "만들지 못했습니다." }
Copy-Item "$Source/windows/LICENSE-BENSON.txt" $Out
Get-Item "$Out/CodiPC.exe" | Select-Object Name, Length
