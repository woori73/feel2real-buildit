# 만든 프로그램을 실제로 켜서 메모장에 한글이 써지는지 본다. 결과(화면 사진·기록)는 -Out에 남긴다.
param([Parameter(Mandatory)][string]$Exe, [Parameter(Mandatory)][string]$Out)
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
New-Item -ItemType Directory -Force $Out | Out-Null
Add-Type -AssemblyName System.Windows.Forms, System.Drawing, UIAutomationClient, UIAutomationTypes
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
    [DllImport("user32.dll")] static extern bool SetCursorPos(int x, int y);
    [DllImport("user32.dll")] static extern void mouse_event(int flags, int x, int y, int data, IntPtr extra);
    // 사람 손처럼 누르고, 끌 곳이 다르면 조금씩 옮긴 뒤 놓는다.
    public static void Mouse(int x, int y, int toX, int toY) {
        SetCursorPos(x, y); System.Threading.Thread.Sleep(200);
        mouse_event(2, 0, 0, 0, IntPtr.Zero); System.Threading.Thread.Sleep(100);
        for (int i = 1; i <= 20 && (x != toX || y != toY); i++) {
            SetCursorPos(x + (toX - x) * i / 20, y + (toY - y) * i / 20); System.Threading.Thread.Sleep(20);
        }
        mouse_event(4, 0, 0, 0, IntPtr.Zero); System.Threading.Thread.Sleep(500);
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

# 3. 사람처럼: 로그인 단추 → 브라우저 → 막대 끌기 → 막대 눌러 시키기 → 예전 메모를 두고 새로 쓰기 → 「끄기」. 첫 실사용(2026-12-24)에서 막힌 길 그대로 확인한다.
function Find-Button($process, $name) {
    $ui = [Windows.Automation.AutomationElement]
    $and = New-Object Windows.Automation.AndCondition(
        (New-Object Windows.Automation.PropertyCondition($ui::ProcessIdProperty, $process.Id)),
        (New-Object Windows.Automation.PropertyCondition($ui::NameProperty, $name)),
        (New-Object Windows.Automation.PropertyCondition($ui::ControlTypeProperty, [Windows.Automation.ControlType]::Button)))
    for ($i = 0; $i -lt 20; $i++) {
        foreach ($window in $ui::RootElement.FindAll("Children", (New-Object Windows.Automation.PropertyCondition($ui::ProcessIdProperty, $process.Id)))) {
            $button = $window.FindFirst("Descendants", $and)
            if ($button -and -not $button.Current.IsOffscreen) { return $button }
        }
        Start-Sleep 1
    }
    Save-Screen "$Out/no-button.png"
    Show-State $process
    throw "「$name」 단추를 찾지 못했습니다."
}
function Get-CodiWindows($process) {
    $ui = [Windows.Automation.AutomationElement]
    $ui::RootElement.FindAll("Children", (New-Object Windows.Automation.PropertyCondition($ui::ProcessIdProperty, $process.Id)))
}
function Show-State($process) {
    $process.Refresh()
    Write-Host "코디 꺼짐: $($process.HasExited)"
    if ($process.HasExited) { Write-Host "끝난 값: $($process.ExitCode)"; return }
    foreach ($window in Get-CodiWindows $process) {
        Write-Host "창 「$($window.Current.Name)」 $($window.Current.BoundingRectangle)"
        foreach ($part in $window.FindAll("Descendants", [Windows.Automation.Condition]::TrueCondition)) {
            Write-Host "  $($part.Current.ControlType.ProgrammaticName) 「$($part.Current.Name)」 $($part.Current.BoundingRectangle) 가려짐=$($part.Current.IsOffscreen)"
        }
    }
}
function Press($button) { $button.GetCurrentPattern([Windows.Automation.InvokePattern]::Pattern).Invoke() }

Get-Process notepad -ErrorAction SilentlyContinue | Stop-Process -Force
Remove-Item Env:BENSON_API_KEY, Env:BENSON_PROVIDER
$port = 18766
$env:CODI_TEST_SERVER = "http://127.0.0.1:$port"
$brain = Start-Process python -ArgumentList @("$PSScriptRoot/fake_brain.py", $port, "`"$text`"") -PassThru -NoNewWindow -RedirectStandardOutput "$Out/person-brain.log" -RedirectStandardError "$Out/person-brain-error.log"
$codi = $null
try {
    Start-Sleep 2
    $codi = Start-Process $Exe -PassThru
    $null = $codi.Handle
    Press (Find-Button $codi "F2R로 로그인")
    for ($i = 0; $i -lt 60 -and -not ((Get-Content "$Out/person-brain.log" -Raw -Encoding utf8) -match "열쇠를 줌"); $i++) { Start-Sleep 1 }
    Start-Sleep 3
    Save-Screen "$Out/signed-in.png"
    # 로그인하면 글 쓰는 칸이 바로 열린다(화면 사진에는 찍히지 않는다). 닫으면 막대로 돌아온다.
    # 브라우저가 키보드를 쥐고 있으므로 사람처럼 칸을 먼저 누른다.
    $edit = New-Object Windows.Automation.PropertyCondition([Windows.Automation.AutomationElement]::ControlTypeProperty, [Windows.Automation.ControlType]::Edit)
    foreach ($window in Get-CodiWindows $codi) {
        $box = $window.FindFirst("Descendants", $edit)
        if ($box -and -not $box.Current.IsOffscreen) {
            $at = $box.Current.BoundingRectangle
            $bx = [int]($at.X + $at.Width / 2); $by = [int]($at.Y + $at.Height / 2)
            [CodiCheck]::Mouse($bx, $by, $bx, $by)
            [Windows.Forms.SendKeys]::SendWait("{ESC}")
        }
    }
    $before = (Find-Button $codi "끄기").Current.BoundingRectangle
    $x = [int]$before.X - 200; $y = [int]($before.Y + $before.Height / 2)
    # 떼는 순간에 따라 끌기가 누르기로 바뀌어 글 쓰는 칸이 열리던 일이 있어(2026-12-24) 여러 번 오간다. 칸이 열리면 「끄기」가 없다.
    $wrong = 0
    for ($n = 1; $n -le 9; $n++) {
        $down = $n % 2
        $fromX = $x - 100 * (1 - $down); $fromY = $y + 250 * (1 - $down); $toX = $x - 100 * $down; $toY = $y + 250 * $down
        $under = [Windows.Automation.AutomationElement]::FromPoint((New-Object Windows.Point($fromX, $fromY)))
        [CodiCheck]::Mouse($fromX, $fromY, $toX, $toY)
        $waited = 0
        do {
            $after = (Find-Button $codi "끄기").Current.BoundingRectangle
            $right = [Math]::Abs($after.X - $before.X + 100 * $down) -le 8 -and [Math]::Abs($after.Y - $before.Y - 250 * $down) -le 8
            if (-not $right) { Start-Sleep 1; $waited++ }
        } while (-not $right -and $waited -lt 5)
        Write-Host "끌기 ${n}: 누른 곳에 있던 것 = $((Get-Process -Id $under.Current.ProcessId).ProcessName) 「$($under.Current.Name)」, 막대 $after, 기다림 ${waited}초, 맞음=$right"
        if (-not $right) { $wrong++; Save-Screen "$Out/drag-$n.png" }
    }
    if ($wrong) { throw "막대가 끈 자리로 가지 않은 것이 9번 중 ${wrong}번입니다." }
    Save-Screen "$Out/moved.png"
    Write-Host "통과: 막대를 끌어 옮겼습니다."

    # 원장 PC처럼 예전 메모가 열려 있다.
    $memo = "$Out/memo.txt"
    Set-Content $memo "예전 메모" -Encoding utf8
    $null = Start-Process notepad $memo
    Start-Sleep 3
    [CodiCheck]::Mouse($x - 100, $y + 250, $x - 100, $y + 250)
    Start-Sleep 1
    Save-Screen "$Out/typing.png"
    [Windows.Forms.SendKeys]::SendWait("메모장에 인사말을 적어 줘{ENTER}")
    Start-Sleep 2
    Save-Screen "$Out/working.png"
    for ($i = 0; $i -lt 60 -and -not ([CodiCheck]::NotepadText().Contains($text)); $i++) { Start-Sleep 1 }
    Start-Sleep 4
    Save-Screen "$Out/after-work.png"
    if (-not [CodiCheck]::NotepadText().Contains($text)) { Show-State $codi; throw "로그인한 뒤 시킨 일이 되지 않았습니다." }
    if ([CodiCheck]::NotepadText().Contains("예전 메모") -or (Get-Content $memo -Raw -Encoding utf8).Trim() -ne "예전 메모") { throw "예전 메모에 덧붙여 썼습니다." }
    Write-Host "통과: 로그인하고 시킨 일이 됐고, 예전 메모는 그대로입니다."
    # 휴대폰 코디와 함께 쓰는 기억을 읽고, 끝난 문답을 남기고, 답은 닫을 때까지 남고, 「지난 답」으로 다시 본다.
    $log = [string](Get-Content "$Out/person-brain.log" -Raw -Encoding utf8)
    if ($log -notmatch "함께 쓰는 기억 있음") { throw "함께 쓰는 기억을 읽지 않았습니다." }
    if ($log -notmatch "기억에 남김: 메모장에 인사말을 적어 줘 → 메모장에 적었어요") { throw "끝난 문답을 남기지 않았습니다." }
    Start-Sleep 20
    Save-Screen "$Out/answer-stays.png"
    Press (Find-Button $codi "지난 답")
    Start-Sleep 3
    Save-Screen "$Out/past-answers.png"
    if ([string](Get-Content "$Out/person-brain.log" -Raw -Encoding utf8) -notmatch "지난 답을 줌") { throw "「지난 답」이 열리지 않았습니다." }
    Write-Host "통과: 기억을 함께 쓰고 지난 답을 다시 봅니다."

    # 구독 중인 클로드 자리에서 시키면: 한 번 묻고 → 앱을 왼쪽 반에 열고 → 글을 쓰고 → 그 창 사진을 돌려준다.
    Get-Process notepad -ErrorAction SilentlyContinue | Stop-Process -Force
    $ask = {
        param($port, $steps)
        $body = [Text.Encoding]::UTF8.GetBytes((ConvertTo-Json @{ steps = $steps } -Depth 5))
        Invoke-RestMethod "http://127.0.0.1:$port/check/share" -Method Post -ContentType "application/json" -Headers @{ Origin = "http://127.0.0.1:$port" } -Body $body -TimeoutSec 100
    }
    $job = Start-Job $ask -ArgumentList $port, @(@{ op = "open_app"; target = "메모장" }, @{ op = "type_text"; text = "클로드가 적었어요" })
    $allow = Find-Button $codi "허용"
    Save-Screen "$Out/share-question.png"
    Start-Sleep 2
    Press $allow
    Start-Sleep 3
    Save-Screen "$Out/share-working.png"
    $seen = Receive-Job $job -Wait -AutoRemoveJob
    Save-Screen "$Out/share-split.png"
    Write-Host "함께 보기: $($seen.report | ConvertTo-Json -Depth 5)"
    if ($seen.report.status -ne "DONE" -or -not $seen.picture) { Show-State $codi; throw "시킨 일이 되지 않았거나 사진이 없습니다." }
    [IO.File]::WriteAllBytes("$Out/share-seen.jpg", [Convert]::FromBase64String($seen.picture))
    if (-not [CodiCheck]::NotepadText().Contains("클로드가 적었어요")) { throw "메모장에 글이 없습니다." }
    $pad = [Windows.Automation.AutomationElement]::FromHandle((Get-Process notepad | Select-Object -First 1).MainWindowHandle).Current.BoundingRectangle
    $half = [Windows.Forms.Screen]::PrimaryScreen.WorkingArea.Width / 2
    if ([Math]::Abs($pad.X) -gt 20 -or [Math]::Abs($pad.Width - $half) -gt 40) { throw "일하는 창이 왼쪽 반이 아닙니다: $pad" }
    # 앱이 화면을 다 덮어도 다음 사진 전에 왼쪽 반으로 돌아온다.
    [Windows.Automation.AutomationElement]::FromHandle((Get-Process notepad | Select-Object -First 1).MainWindowHandle).GetCurrentPattern([Windows.Automation.WindowPattern]::Pattern).SetWindowVisualState("Maximized")
    Start-Sleep 1
    $null = & $ask $port @(@{ op = "wait_ms"; ms = 100 })
    $pad = [Windows.Automation.AutomationElement]::FromHandle((Get-Process notepad | Select-Object -First 1).MainWindowHandle).Current.BoundingRectangle
    Save-Screen "$Out/share-again.png"
    if ([Math]::Abs($pad.Width - $half) -gt 40) { throw "커진 창이 왼쪽 반으로 돌아오지 않았습니다: $pad" }
    # 두 번째부터는 묻지 않고, 방금 사진의 자리를 누른다.
    $again = & $ask $port @(@{ op = "click"; x = 200; y = 200 }, @{ op = "key"; key = "enter" }, @{ op = "type_text"; text = "둘째 줄" })
    Write-Host "두 번째: $($again.report | ConvertTo-Json -Depth 5)"
    if ($again.report.status -ne "DONE" -or -not [CodiCheck]::NotepadText().Contains("둘째 줄")) { throw "두 번째 일이 되지 않았습니다." }
    Start-Sleep 9
    $end = Find-Button $codi "공유 끝"
    if ($end.Current.BoundingRectangle.Left -lt $half) { throw "막대가 일하는 창을 가립니다: $($end.Current.BoundingRectangle)" }
    Press $end
    Start-Sleep 1
    Save-Screen "$Out/share-ended.png"
    Write-Host "통과: 구독 클로드 자리에서 앱을 열고 글을 썼습니다."
    Press (Find-Button $codi "끄기")
    if (-not $codi.WaitForExit(15000)) { throw "「끄기」를 눌러도 꺼지지 않습니다." }
    Write-Host "통과: 「끄기」로 꺼졌습니다."
}
finally {
    Get-Content "$Out/person-brain.log" -Encoding utf8
    Stop-Process $brain -ErrorAction SilentlyContinue
    if ($codi -and -not $codi.HasExited) { Stop-Process $codi }
}
