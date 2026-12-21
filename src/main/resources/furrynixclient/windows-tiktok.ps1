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

    [DllImport("user32.dll")] static extern bool IsZoomed(IntPtr h);
    [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr h);
    [DllImport("user32.dll")] static extern bool GetWindowRect(IntPtr h, out Rect rect);
    [DllImport("user32.dll")] static extern uint GetDpiForWindow(IntPtr h);
    [DllImport("user32.dll")] static extern int SetWindowRgn(IntPtr h, IntPtr region, bool redraw);
    [DllImport("gdi32.dll")] static extern IntPtr CreateRoundRectRgn(int x, int y, int r, int b, int dx, int dy);
    [DllImport("gdi32.dll")] static extern bool DeleteObject(IntPtr region);
    [DllImport("user32.dll")] static extern short GetAsyncKeyState(int key);
    const int WS_MINIMIZEBOX=0x20000, WS_MAXIMIZEBOX=0x10000, WS_POPUP=unchecked((int)0x80000000);
    struct Rect { public int left, top, right, bottom; }
    static int lastW, lastH, lastCrop, lastAlpha=-1;
    static Rect placed;

    public static int Crop(uint dpi) {
        return (int)Math.Round(36 * (dpi == 0 ? 96 : dpi) / 96.0, MidpointRounding.AwayFromZero);
    }

    public static bool Active(IntPtr h, IntPtr game) {
        IntPtr front = GetForegroundWindow();
        return !IsIconic(game) && (front == game || front == h);
    }

    public static bool Down(int key) {
        return key > 0 && key < 256 && GetAsyncKeyState(key) < 0;
    }

    public static void Passive(IntPtr h, IntPtr game, bool hide) {
        int ex = GetWindowLongW(h, -20);
        SetWindowLongW(h, -20, ex | WS_EX_TRANSPARENT | WS_EX_LAYERED | WS_EX_NOACTIVATE);
        if (GetForegroundWindow() == h && !IsIconic(game)) SetForegroundWindow(game);
        if (hide || GetForegroundWindow() == h) ShowWindow(h, 0);
    }

    public static void Place(IntPtr h, IntPtr game, int x, int y, int w, int height, byte alpha, bool interact) {
        if (!Active(h, game)) { Passive(h, game, true); return; }
        bool restore = IsIconic(h) || IsZoomed(h);
        if (restore) ShowWindow(h, 9);
        w = Math.Max(180, w);
        height = Math.Max(260, height);
        uint dpi = 96;
        try { dpi = GetDpiForWindow(h); } catch (EntryPointNotFoundException) {}
        if (dpi == 0) dpi = 96;
        int crop = Crop(dpi);
        int before = GetWindowLongW(h, -16);
        int style = (before | WS_POPUP) & ~(WS_CAPTION | WS_THICKFRAME | WS_SYSMENU | WS_MINIMIZEBOX | WS_MAXIMIZEBOX);
        if (style != before) SetWindowLongW(h, -16, style);
        int old = GetWindowLongW(h, -20);
        int ex = (old | WS_EX_TOOLWINDOW | WS_EX_LAYERED | WS_EX_TOPMOST) & ~WS_EX_APPWINDOW;
        int pass = WS_EX_TRANSPARENT | WS_EX_NOACTIVATE;
        ex = interact ? ex & ~pass : ex | pass;
        if (old != ex) SetWindowLongW(h, -20, ex);
        if (lastAlpha != alpha || old != ex) {
            if (!SetLayeredWindowAttributes(h, 0, alpha, 2)) throw new InvalidOperationException();
            lastAlpha = alpha;
        }
        Rect r;
        bool resized = w != lastW || height != lastH || crop != lastCrop;
        // Edge may enforce its own larger raw minimum. Clip it, rather than resizing it every poll.
        bool moved = !GetWindowRect(h, out r) || r.left != x || r.top != y - crop ||
            r.right != placed.right || r.bottom != placed.bottom ||
            r.right - r.left < 180 || r.bottom - r.top < 260 + crop;
        if (restore || moved || resized || style != before || !IsWindowVisible(h)) {
            if (!SetWindowPos(h, new IntPtr(-1), x, y - crop, w, height + crop, 0x70)) throw new InvalidOperationException();
            GetWindowRect(h, out placed);
        }
        if (resized || restore || style != before) {
            int diameter = 2 * (int)Math.Round(12 * dpi / 96.0);
            IntPtr region = CreateRoundRectRgn(0, crop, w, height + crop, diameter, diameter);
            if (region == IntPtr.Zero) throw new InvalidOperationException();
            // Windows takes ownership of the region only on success.
            if (SetWindowRgn(h, region, true) == 0) {
                DeleteObject(region);
                throw new InvalidOperationException();
            }
            lastW = w; lastH = height; lastCrop = crop;
        }
    }

    public static void Init(IntPtr h) {
        try { SetThreadDpiAwarenessContext(new IntPtr(-4)); } catch (EntryPointNotFoundException) {}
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
    if ($env:FC_TIKTOK_BOUNDS -notmatch '^(-?\d+) (-?\d+) (\d+) (\d+)$') { throw 'Missing bounds' }
    $x = [int]$Matches[1]; $y = [int]$Matches[2]
    $w = [Math]::Max(180, [int]$Matches[3]); $height = [Math]::Max(260, [int]$Matches[4])
    $start.Arguments = '--app=https://www.tiktok.com --user-data-dir="' + $profileDir + '" --no-first-run --no-default-browser-check --disable-background-mode ' + $proxyArg
    $start.Arguments += " --window-position=$x,$y --window-size=$w,$height"
    $start.Arguments += ' --disable-extensions --disable-sync --disable-background-networking --disable-default-apps --disable-component-update --disable-features=msEdgeSidebarV2,EdgeCollections,msImplicitSignIn'
    $browser = [Diagnostics.Process]::Start($start)
    $line = $requests.ReadLineAsync()
    $deadline = [DateTime]::UtcNow.AddSeconds(20)
    $command = 'HIDE'
    $interactive = $visible = $hadFocus = $false
    $syncAt = [DateTime]::MinValue
    while (!$browser.HasExited) {
        $wait = if ($interactive) { 35 } elseif (!$window.ToInt64()) { 100 } else { 500 }
        if ($line.Wait($wait)) {
            $command = $line.Result
            if (!$command -or $command -eq 'STOP') { break }
            $line = $requests.ReadLineAsync()
        }
        if ($window -eq [IntPtr]::Zero) {
            if ([DateTime]::UtcNow -gt $deadline) { throw 'App window timeout' }
            $window = [AppWindow]::Find($browser.Id)
            if ($window -eq [IntPtr]::Zero) { continue }
            [AppWindow]::Init($window)
            [AppWindow]::Passive($window, $game, $true)
            $responses.WriteLine('READY ' + $window.ToInt64())
        }
        if (![AppWindow]::Owns($window, $browser.Id)) { break }
        if ($command -eq 'HIDE') {
            [AppWindow]::Passive($window, $game, $true)
            $interactive = $visible = $hadFocus = $false
            $responses.WriteLine('PASSIVE')
        } elseif ($command -match '^SHOW (-?\d+) (-?\d+) (\d+) (\d+) (\d+) ([01]) (\d{1,3}) ([01])$') {
            $x = [int]$Matches[1]; $y = [int]$Matches[2]
            $w = [int]$Matches[3]; $height = [int]$Matches[4]; $alpha = [byte]$Matches[5]
            $key = [int]$Matches[7]; $chat = $Matches[8] -eq '1'
            $visible = $true
            if (!$interactive -and $Matches[6] -eq '1') {
                $armed = ![AppWindow]::Down($key)
                $hadFocus = $false
            }
            $interactive = $Matches[6] -eq '1'
        }
        if ($visible) {
            $active = [AppWindow]::Active($window, $game)
            $front = [AppWindow]::GetForegroundWindow()
            if ($interactive) {
                $exitNow = !$active -or ($hadFocus -and $front -eq $game)
                if ($front -eq $window) {
                    $hadFocus = $true
                    $down = [AppWindow]::Down($key)
                    $exitNow = $exitNow -or [AppWindow]::Down(27) -or ($armed -and $down)
                    if (!$down) { $armed = $true }
                }
                if ($exitNow) {
                    $interactive = $false
                    $visible = $active -and !$chat
                    [AppWindow]::Passive($window, $game, !$visible)
                    $responses.WriteLine('EXIT_INTERACT')
                }
            } elseif (!$active) {
                [AppWindow]::Passive($window, $game, $true)
                $visible = $false
            }
            if ($visible -and ($command -or [DateTime]::UtcNow -ge $syncAt)) {
                $syncAt = [DateTime]::UtcNow.AddMilliseconds(400)
                [AppWindow]::Place($window, $game, $x, $y, $w, $height, $alpha, $interactive)
                if ($command) {
                    if ($interactive) { $responses.WriteLine('INTERACTIVE') } else { $responses.WriteLine('PASSIVE') }
                }
            }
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
