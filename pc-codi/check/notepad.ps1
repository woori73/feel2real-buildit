# 만든 프로그램을 실제로 켜서 메모장에 한글이 써지는지 본다. 결과(화면 사진·기록)는 -Out에 남긴다.
param([Parameter(Mandatory)][string]$Exe, [Parameter(Mandatory)][string]$Out)
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
New-Item -ItemType Directory -Force $Out | Out-Null
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
Add-Type -TypeDefinition @"
using System; using System.Runtime.InteropServices; using System.Text;
public static class CodiCheck {
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern IntPtr FindWindowEx(IntPtr parent, IntPtr after, string cls, string title);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern IntPtr SendMessage(IntPtr window, int message, IntPtr size, StringBuilder text);
    public static string NotepadText() {
        var edit = FindWindowEx(FindWindowEx(IntPtr.Zero, IntPtr.Zero, "Notepad", null), IntPtr.Zero, "Edit", null);
        var text = new StringBuilder(2000);
        if (edit != IntPtr.Zero) SendMessage(edit, 0x000D, (IntPtr)text.Capacity, text);
        return text.ToString();
    }
}
"@
function Save-Screen($path) {
    $area = [Windows.Forms.SystemInformation]::VirtualScreen
    $picture = New-Object Drawing.Bitmap $area.Width, $area.Height
    [Drawing.Graphics]::FromImage($picture).CopyFromScreen($area.Location, [Drawing.Point]::Empty, $area.Size)
    $picture.Save($path)
}

# 1. 처음 켜면 로그인 창이 뜬다.
$first = Start-Process $Exe -PassThru
for ($i = 0; $i -lt 40 -and $first.MainWindowTitle -ne "코디"; $i++) { Start-Sleep 1; $first.Refresh() }
Start-Sleep 2
Save-Screen "$Out/first-window.png"
$title = $first.MainWindowTitle
$alive = -not $first.HasExited
if ($alive) { Stop-Process $first }
if (-not $alive -or $title -ne "코디") { throw "첫 창이 뜨지 않았습니다(켜져 있음: $alive, 제목: $title)." }
Write-Host "통과: 첫 창이 떴습니다."

# 2. 시키면 메모장에 한글을 쓴다.
$text = "코디가 메모장에 한글로 적었어요 123"
$port = 18765
$brain = Start-Process python -ArgumentList @("$PSScriptRoot/fake_brain.py", $port, "`"$text`"") -PassThru -NoNewWindow -RedirectStandardOutput "$Out/brain.log" -RedirectStandardError "$Out/brain-error.log"
try {
    Start-Sleep 2
    $env:CODI_TEST_SERVER = "http://127.0.0.1:$port"
    $env:BENSON_API_KEY = "f2rpc_test"
    $env:BENSON_PROVIDER = "anthropic"
    # 메모장이 출력 통로를 물려받으면 파이프가 닫히지 않으므로 파일로 받고, 이 프로그램이 끝나는 것만 기다린다.
    $codi = Start-Process $Exe -ArgumentList '--run "메모장을 열고 인사말을 적어 줘" --max-turns 6 --timeout 120 --json' -PassThru -NoNewWindow -RedirectStandardOutput "$Out/run.json" -RedirectStandardError "$Out/run-error.log"
    $null = $codi.Handle
    $ended = $codi.WaitForExit(180000)
    $code = if ($ended) { $codi.ExitCode } else { Stop-Process $codi; "3분 안에 안 끝남" }

    Save-Screen "$Out/screen.png"
    $found = [CodiCheck]::NotepadText()
    Get-Content "$Out/run.json", "$Out/brain.log", "$Out/brain-error.log", "$Out/run-error.log" -Encoding utf8
    Write-Host "메모장 글: $found"
    if (-not $found.Contains($text)) { throw "메모장에 글이 없습니다." }
    if ($code -ne 0) { throw "작업이 끝났다고 나오지 않았습니다($code)." }
    Write-Host "통과: 메모장에 한글이 적혔고 작업이 끝났습니다."
}
finally { Stop-Process $brain -ErrorAction SilentlyContinue }
