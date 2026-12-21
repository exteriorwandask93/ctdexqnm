# One Edge app, its own profile, and a line protocol owned by the Minecraft process.
$ErrorActionPreference = 'Stop'
$utf8 = [Text.UTF8Encoding]::new($false)
$requests = [IO.StreamReader]::new([Console]::OpenStandardInput(), $utf8)
$responses = [IO.StreamWriter]::new([Console]::OpenStandardOutput(), $utf8)
$responses.AutoFlush = $true
$profileDir = $env:FC_TIKTOK_PROFILE
$game = [IntPtr]([long]$env:FC_GAME_WINDOW)
$proxyArg = $env:FC_TIKTOK_PROXY_ARG
if (!$proxyArg) { $proxyArg = '--no-proxy-server' }
if ($proxyArg -cne '--no-proxy-server') {
    if ($proxyArg -cnotmatch '\A--proxy-server=(?:(?:socks[45]|https?)://)?(?:[a-z0-9][a-z0-9.-]*|\[[a-f0-9:.]+\]):([1-9][0-9]{0,4})\z' -or
        [int]$Matches[1] -gt 65535) { exit 1 }
}
if (!$profileDir -or [IO.Path]::GetFileName($profileDir) -ne 'tiktok-profile' -or !$game.ToInt64()) { exit 1 }

$edge = $null
foreach ($root in @(${env:ProgramFiles(x86)}, $env:ProgramFiles, $env:LOCALAPPDATA)) {
    if (!$root) { continue }
    $file = Join-Path $root 'Microsoft\Edge\Application\msedge.exe'
    if ([IO.File]::Exists($file)) { $edge = $file; break }
}
if (!$edge) {
    $responses.WriteLine('NO_EDGE')
    $responses.WriteLine('STOPPED')
    exit
}

Add-Type -TypeDefinition @'
using System;
using System.Text;
using System.Runtime.InteropServices;

public static class AppWindow {
    delegate bool Visitor(IntPtr h, IntPtr arg);
    [DllImport("user32.dll")] static extern bool EnumWindows(Visitor visit, IntPtr arg);
    [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr h, out int pid);
    [DllImport("user32.dll", CharSet=CharSet.Unicode)] static extern int GetClassName(IntPtr h, StringBuilder text, int length);
    [DllImport("user32.dll")] static extern IntPtr GetWindow(IntPtr h, int cmd);
    [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] static extern bool SetForegroundWindow(IntPtr h);
    [DllImport("user32.dll")] static extern bool IsIconic(IntPtr h);
    [DllImport("user32.dll")] static extern bool ShowWindow(IntPtr h, int state);
    [DllImport("user32.dll")] static extern bool PostMessage(IntPtr h, int msg, IntPtr wp, IntPtr lp);
    [DllImport("user32.dll")] static extern int GetWindowLongW(IntPtr h, int index);
    [DllImport("user32.dll")] static extern int SetWindowLongW(IntPtr h, int index, int value);
    [DllImport("user32.dll")] static extern bool SetWindowPos(IntPtr h, IntPtr after, int x, int y, int w, int height, uint flags);
    [DllImport("user32.dll")] static extern bool SetLayeredWindowAttributes(IntPtr h, uint key, byte alpha, uint flags);
    [DllImport("user32.dll")] static extern IntPtr SetThreadDpiAwarenessContext(IntPtr context);
    [DllImport("dwmapi.dll")] static extern int DwmSetWindowAttribute(IntPtr h, int key, ref int value, int size);
    const int WS_CAPTION=0xC00000, WS_THICKFRAME=0x40000, WS_SYSMENU=0x80000;
    const int WS_EX_TOPMOST=8, WS_EX_TRANSPARENT=32, WS_EX_TOOLWINDOW=128;
    const int WS_EX_APPWINDOW=0x40000, WS_EX_LAYERED=0x80000, WS_EX_NOACTIVATE=0x08000000;

    public static bool Owns(IntPtr h, int pid) {
        int actual;
        return h != IntPtr.Zero && GetWindowThreadProcessId(h, out actual) != 0 && actual == pid;
    }

    public static IntPtr Find(int pid) {
        IntPtr found = IntPtr.Zero;
        EnumWindows(delegate(IntPtr h, IntPtr arg) {
            if (!Owns(h, pid) || GetWindow(h, 4) != IntPtr.Zero) return true;
            var name = new StringBuilder(128);
            GetClassName(h, name, name.Capacity);
            if (name.ToString() != "Chrome_WidgetWin_1") return true;
            found = h;
            return false;
        }, IntPtr.Zero);
        return found;
    }

    public static void Hide(IntPtr h, IntPtr game) {
        bool returnFocus = GetForegroundWindow() == h && !IsIconic(game);
        ShowWindow(h, 0);
        if (returnFocus) SetForegroundWindow(game);
    }

    public static void Place(IntPtr h, IntPtr game, int x, int y, int w, int height, byte alpha, bool interact) {
        try { SetThreadDpiAwarenessContext(new IntPtr(-4)); } catch (EntryPointNotFoundException) {}
        IntPtr front = GetForegroundWindow();
        if (IsIconic(game) || (front != game && front != h)) { Hide(h, game); return; }
        if (!interact && front == h) Hide(h, game);
        int style = GetWindowLongW(h, -16) & ~(WS_CAPTION | WS_THICKFRAME | WS_SYSMENU);
        SetWindowLongW(h, -16, style);
        int ex = (GetWindowLongW(h, -20) | WS_EX_TOOLWINDOW | WS_EX_LAYERED | WS_EX_TOPMOST) & ~WS_EX_APPWINDOW;
        int pass = WS_EX_TRANSPARENT | WS_EX_NOACTIVATE;
        SetWindowLongW(h, -20, interact ? ex & ~pass : ex | pass);
        if (!SetLayeredWindowAttributes(h, 0, alpha, 2)) throw new InvalidOperationException();
        // HWND_TOPMOST, SWP_NOACTIVATE | SWP_FRAMECHANGED | SWP_SHOWWINDOW
        if (!SetWindowPos(h, new IntPtr(-1), x, y, w, height, 0x70)) throw new InvalidOperationException();
        int rounded = 2;
        try { DwmSetWindowAttribute(h, 33, ref rounded, 4); } catch (EntryPointNotFoundException) {}
    }

    public static void Close(IntPtr h) {
        PostMessage(h, 0x10, IntPtr.Zero, IntPtr.Zero);
    }
}
'@

$browser = $null
$window = [IntPtr]::Zero
try {
    $start = [Diagnostics.ProcessStartInfo]::new()
    $start.FileName = $edge
    $start.UseShellExecute = $false
    $start.Arguments = '--app=https://www.tiktok.com --user-data-dir="' + $profileDir + '" --no-first-run --no-default-browser-check --disable-background-mode ' + $proxyArg
    $browser = [Diagnostics.Process]::Start($start)
    $line = $requests.ReadLineAsync()
    $deadline = [DateTime]::UtcNow.AddSeconds(20)
    $command = 'HIDE'
    while (!$browser.HasExited) {
        if ($line.Wait(50)) {
            $command = $line.Result
            if (!$command -or $command -eq 'STOP') { break }
            $line = $requests.ReadLineAsync()
        }
        if ($window -eq [IntPtr]::Zero) {
            if ([DateTime]::UtcNow -gt $deadline) { throw 'App window timeout' }
            # Never search by page title or by browser name: only this launched PID is eligible.
            $window = [AppWindow]::Find($browser.Id)
            if ($window -eq [IntPtr]::Zero) { continue }
            [AppWindow]::Hide($window, $game)
            $responses.WriteLine('READY ' + $window.ToInt64())
        }
        if (![AppWindow]::Owns($window, $browser.Id)) { break }
        if ($command -eq 'HIDE') {
            [AppWindow]::Hide($window, $game)
            $responses.WriteLine('PASSIVE')
        } elseif ($command -match '^SHOW (-?\d+) (-?\d+) (\d+) (\d+) (\d+) ([01])$') {
            $interact = $Matches[6] -eq '1'
            [AppWindow]::Place($window, $game, [int]$Matches[1], [int]$Matches[2], [int]$Matches[3], [int]$Matches[4], [byte]$Matches[5], $interact)
            if ($interact) { $responses.WriteLine('INTERACTIVE') } else { $responses.WriteLine('PASSIVE') }
        }
        $command = $null
    }
} finally {
    if ($browser -and !$browser.HasExited) {
        if ([AppWindow]::Owns($window, $browser.Id)) { [AppWindow]::Close($window) }
        if (!$browser.WaitForExit(2200)) {
            $browser.Kill()
            $null = $browser.WaitForExit(1000)
        }
    }
    if (!$browser -or $browser.HasExited) { $responses.WriteLine('STOPPED') }
}
