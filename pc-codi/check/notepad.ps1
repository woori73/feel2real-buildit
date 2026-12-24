# 만든 프로그램을 실제로 켜서 메모장에 한글이 써지는지 본다. 결과(화면 사진·기록)는 -Out에 남긴다.
param([Parameter(Mandatory)][string]$Exe, [Parameter(Mandatory)][string]$Out)
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
New-Item -ItemType Directory -Force $Out | Out-Null
$text = "코디가 메모장에 한글로 적었어요 123"
$port = 18765
$brain = Start-Process python -ArgumentList @("$PSScriptRoot/fake_brain.py", $port, "`"$text`"") -PassThru -NoNewWindow -RedirectStandardOutput "$Out/brain.log" -RedirectStandardError "$Out/brain-error.log"
try {
    Start-Sleep 2
    $env:CODI_TEST_SERVER = "http://127.0.0.1:$port"
    $env:BENSON_API_KEY = "f2rpc_test"
    $env:BENSON_PROVIDER = "anthropic"
    & $Exe --run "메모장을 열고 인사말을 적어 줘" --max-turns 6 --timeout 120 --json 2> "$Out/run-error.log" | Tee-Object "$Out/run.json"
    $code = $LASTEXITCODE

    Add-Type -AssemblyName System.Windows.Forms, System.Drawing, UIAutomationClient, UIAutomationTypes
    $area = [Windows.Forms.SystemInformation]::VirtualScreen
    $picture = New-Object Drawing.Bitmap $area.Width, $area.Height
    [Drawing.Graphics]::FromImage($picture).CopyFromScreen($area.Location, [Drawing.Point]::Empty, $area.Size)
    $picture.Save("$Out/screen.png")

    $found = @()
    foreach ($notepad in Get-Process notepad -ErrorAction SilentlyContinue | Where-Object MainWindowHandle -ne 0) {
        $window = [Windows.Automation.AutomationElement]::FromHandle($notepad.MainWindowHandle)
        foreach ($part in $window.FindAll("Descendants", [Windows.Automation.Condition]::TrueCondition)) {
            $pattern = $null
            if ($part.TryGetCurrentPattern([Windows.Automation.ValuePattern]::Pattern, [ref]$pattern)) { $found += $pattern.Current.Value }
            if ($part.TryGetCurrentPattern([Windows.Automation.TextPattern]::Pattern, [ref]$pattern)) { $found += $pattern.DocumentRange.GetText(2000) }
        }
    }
    Get-Content "$Out/brain.log", "$Out/brain-error.log", "$Out/run-error.log" -Encoding utf8
    Write-Host "메모장 글: $($found -join ' | ')"
    if (-not ($found | Where-Object { $_ -like "*$text*" })) { throw "메모장에 글이 없습니다." }
    if ($code -ne 0) { throw "작업이 끝났다고 나오지 않았습니다($code)." }
    Write-Host "통과: 메모장에 한글이 적혔고 작업이 끝났습니다."
}
finally { Stop-Process $brain -ErrorAction SilentlyContinue }
