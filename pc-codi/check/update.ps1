# 옛 버전을 켜면 새 버전을 받아 두고 「업데이트」가 보이는지, 한 번 누르면 바뀌어 다시 켜지는지 본다.
param([Parameter(Mandatory)][string]$Old, [Parameter(Mandatory)][string]$New, [Parameter(Mandatory)][string]$Version, [Parameter(Mandatory)][string]$Out)
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
Add-Type -AssemblyName System.Windows.Forms, System.Drawing, UIAutomationClient, UIAutomationTypes
$ui = [Windows.Automation.AutomationElement]
function Save-Screen($path) {
    $area = [Windows.Forms.SystemInformation]::VirtualScreen
    $picture = New-Object Drawing.Bitmap $area.Width, $area.Height
    [Drawing.Graphics]::FromImage($picture).CopyFromScreen($area.Location, [Drawing.Point]::Empty, $area.Size)
    $picture.Save($path)
}
function Find-Button($id, $name, $seconds) {
    for ($i = 0; $i -lt $seconds; $i++) {
        foreach ($window in $ui::RootElement.FindAll("Children", (New-Object Windows.Automation.PropertyCondition($ui::ProcessIdProperty, $id)))) {
            $button = $window.FindFirst("Descendants", (New-Object Windows.Automation.PropertyCondition($ui::NameProperty, $name)))
            if ($button -and -not $button.Current.IsOffscreen) { return $button }
        }
        Start-Sleep 1
    }
}

Get-Process CodiPC -ErrorAction SilentlyContinue | Stop-Process -Force
$port = 18768
$web = New-Item -ItemType Directory -Force "$Old/../web/update"
$zip = "$web/CodiPC-$Version.zip"
Compress-Archive "$New/*" $zip
python "$PSScriptRoot/../scripts/describe.py" $zip $Version "http://127.0.0.1:$port/update/" "$web/codi-pc.json"
if ($LASTEXITCODE -ne 0) { throw "안내를 만들지 못했습니다." }
$env:CODI_TEST_SERVER = "http://127.0.0.1:$port"
$server = Start-Process python -ArgumentList @("-m", "http.server", $port, "--bind", "127.0.0.1", "--directory", "`"$($web.Parent.FullName)`"") -PassThru -NoNewWindow -RedirectStandardOutput "$Out/update-web.log" -RedirectStandardError "$Out/update-web-error.log"
$log = "$Old/.update/log.txt"
try {
    Start-Sleep 2
    $codi = Start-Process "$Old/CodiPC.exe" -PassThru
    $null = $codi.Handle
    $button = Find-Button $codi.Id "업데이트" 90
    Save-Screen "$Out/update-button.png"
    if (-not $button) { throw "「업데이트」가 보이지 않습니다." }
    $button.GetCurrentPattern([Windows.Automation.InvokePattern]::Pattern).Invoke()
    Start-Sleep 2
    Save-Screen "$Out/update-pressed.png"
    $clock = [Diagnostics.Stopwatch]::StartNew()
    if (-not $codi.WaitForExit(30000)) { throw "코디가 닫히지 않았습니다." }
    # 새 버전이 스스로 켜지고 「잘 켜졌다」고 적으면(journal.json이 없어짐) 끝이다.
    for ($i = 0; $i -lt 150; $i++) {
        $running = Get-Process CodiPC -ErrorAction SilentlyContinue | Where-Object { $_.Path -eq (Resolve-Path "$Old/CodiPC.exe").Path } | Select-Object -First 1
        $now = (Get-Item "$Old/CodiPC.exe").VersionInfo.FileVersion
        if ($running -and $now -like "$Version*" -and -not (Test-Path "$Old/.update/journal.json")) { break }
        Start-Sleep 1
    }
    Start-Sleep 2
    Save-Screen "$Out/update-done.png"
    if (-not $running -or $now -notlike "$Version*" -or (Test-Path "$Old/.update/journal.json")) { throw "새 버전으로 켜지지 않았습니다(파일 $now, 켜짐 $([bool]$running))." }
    if (-not (Find-Button $running.Id "끄기" 20)) { throw "새 버전의 막대가 보이지 않습니다." }
    Write-Host "통과: 「업데이트」 한 번으로 $now 이 되어 다시 켜졌습니다(누른 뒤 $([int]$clock.Elapsed.TotalSeconds)초)."
}
finally {
    if (Test-Path $log) { Get-Content $log -Encoding utf8 }
    Get-Content "$Out/update-web-error.log" -ErrorAction SilentlyContinue
    Get-Process CodiPC -ErrorAction SilentlyContinue | Stop-Process -Force
    Stop-Process $server -ErrorAction SilentlyContinue
}
