# CoolMenu media bridge. Reports what Windows says is playing (one line per second on stdout) and
# executes the commands it reads on stdin: toggle | next | prev | focus | seek <seconds> | vol <0..1> | video on|off
# It exits as soon as stdin closes, so it never outlives the game.
$ErrorActionPreference = 'SilentlyContinue'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false

Add-Type -TypeDefinition @'
using System;
using System.Diagnostics;
using System.Runtime.InteropServices;

namespace CoolMenu {
    [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")] class MMDeviceEnumerator { }

    [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IMMDeviceEnumerator {
        [PreserveSig] int EnumAudioEndpoints(int flow, int mask, out IntPtr devices);
        [PreserveSig] int GetDefaultAudioEndpoint(int flow, int role, out IMMDevice device);
    }

    [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IMMDevice {
        [PreserveSig] int Activate(ref Guid iid, int context, IntPtr parameters,
            [MarshalAs(UnmanagedType.IUnknown)] out object result);
    }

    [ComImport, Guid("77AA99A0-1BD6-484F-8BC7-2C654C9A9B6F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IAudioSessionManager2 {
        [PreserveSig] int GetAudioSessionControl(IntPtr guid, int flags, out IntPtr control);
        [PreserveSig] int GetSimpleAudioVolume(IntPtr guid, int flags, out IntPtr volume);
        [PreserveSig] int GetSessionEnumerator(out IAudioSessionEnumerator sessions);
    }

    [ComImport, Guid("E2F5BB11-0570-40CA-ACDD-3AA01277DEE8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IAudioSessionEnumerator {
        [PreserveSig] int GetCount(out int count);
        [PreserveSig] int GetSession(int index, out IAudioSessionControl2 session);
    }

    [ComImport, Guid("BFB7FF88-7239-4FC9-8FA2-07C950BE9C6D"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IAudioSessionControl2 {
        [PreserveSig] int GetState(out int state);
        [PreserveSig] int GetDisplayName(out IntPtr name);
        [PreserveSig] int SetDisplayName(IntPtr name, IntPtr context);
        [PreserveSig] int GetIconPath(out IntPtr path);
        [PreserveSig] int SetIconPath(IntPtr path, IntPtr context);
        [PreserveSig] int GetGroupingParam(out Guid grouping);
        [PreserveSig] int SetGroupingParam(IntPtr grouping, IntPtr context);
        [PreserveSig] int RegisterAudioSessionNotification(IntPtr events);
        [PreserveSig] int UnregisterAudioSessionNotification(IntPtr events);
        [PreserveSig] int GetSessionIdentifier(out IntPtr id);
        [PreserveSig] int GetSessionInstanceIdentifier(out IntPtr id);
        [PreserveSig] int GetProcessId(out uint pid);
    }

    [ComImport, Guid("87CE5498-68D6-44E5-9215-6DA47EF883D8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface ISimpleAudioVolume {
        [PreserveSig] int SetMasterVolume(float level, IntPtr context);
        [PreserveSig] int GetMasterVolume(out float level);
    }

    [ComImport, Guid("5CDF2C82-841E-4546-9722-0CF74078229A"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IAudioEndpointVolume {
        [PreserveSig] int RegisterControlChangeNotify(IntPtr notify);
        [PreserveSig] int UnregisterControlChangeNotify(IntPtr notify);
        [PreserveSig] int GetChannelCount(out int count);
        [PreserveSig] int SetMasterVolumeLevel(float db, IntPtr context);
        [PreserveSig] int SetMasterVolumeLevelScalar(float level, IntPtr context);
        [PreserveSig] int GetMasterVolumeLevel(out float db);
        [PreserveSig] int GetMasterVolumeLevelScalar(out float level);
    }

    public static class Audio {
        static IMMDevice Device() {
            IMMDevice device;
            ((IMMDeviceEnumerator) new MMDeviceEnumerator()).GetDefaultAudioEndpoint(0, 1, out device);
            return device;
        }

        // Volume of the app in the Windows mixer; falls back to the system volume when it cannot be matched.
        // level < 0 only reads.
        public static float Volume(string app, float level) {
            IMMDevice device = Device();
            if (device == null) return -1f;
            string wanted = (app ?? "").ToLowerInvariant();
            // Firefox reports an id of only hex digits
            if (System.Text.RegularExpressions.Regex.IsMatch(wanted, "^[0-9a-f]{8,}$")) wanted = "firefox";
            Guid iid = typeof(IAudioSessionManager2).GUID;
            object o;
            float result = -1f;
            if (device.Activate(ref iid, 23, IntPtr.Zero, out o) == 0) {
                IAudioSessionEnumerator sessions;
                ((IAudioSessionManager2) o).GetSessionEnumerator(out sessions);
                int count;
                sessions.GetCount(out count);
                for (int i = 0; i < count; i++) {
                    IAudioSessionControl2 session;
                    sessions.GetSession(i, out session);
                    uint pid;
                    session.GetProcessId(out pid);
                    if (pid == 0) continue;
                    string name;
                    try { name = Process.GetProcessById((int) pid).ProcessName.ToLowerInvariant(); }
                    catch { continue; }
                    if (name.Length < 3 || !wanted.Contains(name)) continue;
                    ISimpleAudioVolume volume = (ISimpleAudioVolume) session;
                    if (level >= 0f) volume.SetMasterVolume(level, IntPtr.Zero);
                    volume.GetMasterVolume(out result);
                }
            }
            if (result >= 0f) return result;
            Guid endpoint = typeof(IAudioEndpointVolume).GUID;
            if (device.Activate(ref endpoint, 23, IntPtr.Zero, out o) != 0) return -1f;
            IAudioEndpointVolume master = (IAudioEndpointVolume) o;
            if (level >= 0f) master.SetMasterVolumeLevelScalar(level, IntPtr.Zero);
            master.GetMasterVolumeLevelScalar(out result);
            return result;
        }
    }
}
'@

Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and
    $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($operation, $type) {
    $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
    if ($task.Wait(2000)) { $task.Result }
}

$managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$propertiesType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType = WindowsRuntime]
$manager = Await ($managerType::RequestAsync()) $managerType
if ($null -eq $manager) { exit 1 }

$culture = [System.Globalization.CultureInfo]::InvariantCulture
function Clean($text) { ([string]$text) -replace '[\t\r\n]', ' ' }

$null = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
$script:artKey = ''
$script:art = ''
$script:artNumber = 0
function Cover($media) {
    $key = "$($media.Title)|$($media.Artist)|$($media.AlbumTitle)"
    if ($key -ne $script:artKey) { $script:artKey = $key; $script:art = ''; $script:tries = 0 }
    if ($script:art -ne '' -or $script:tries -ge 5 -or $null -eq $media.Thumbnail) { return $script:art }
    $script:tries++
    $stream = Await ($media.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
    if ($null -eq $stream) { return '' }
    $script:artNumber = ($script:artNumber + 1) % 4
    $path = Join-Path $PSScriptRoot "cover-$($script:artNumber).img"
    # PowerShell cannot convert the WinRT object by itself; calling through reflection works
    $inputType = [Windows.Storage.Streams.IInputStream, Windows.Storage.Streams, ContentType = WindowsRuntime]
    $asStream = [System.IO.WindowsRuntimeStreamExtensions].GetMethod('AsStreamForRead', [type[]]@($inputType))
    $source = $asStream.Invoke($null, @($stream))
    $file = [System.IO.File]::Create($path)
    $source.CopyTo($file)
    $file.Close()
    $source.Close()
    $script:art = $path
    return $path
}

function Report {
    $session = $manager.GetCurrentSession()
    if ($null -eq $session) { [Console]::Out.WriteLine('N'); return }
    $status = [string]$session.GetPlaybackInfo().PlaybackStatus
    if ($status -ne 'Playing' -and $status -ne 'Paused') { [Console]::Out.WriteLine('N'); return }
    $media = Await ($session.TryGetMediaPropertiesAsync()) $propertiesType
    $time = $session.GetTimelineProperties()
    $length = $time.EndTime.TotalSeconds
    $position = $time.Position.TotalSeconds
    if ($status -eq 'Playing' -and $length -gt 0) {
        $position += ([DateTimeOffset]::Now - $time.LastUpdatedTime).TotalSeconds
        $position = [Math]::Min($position, $length)
    }
    $app = [string]$session.SourceAppUserModelId
    $volume = [CoolMenu.Audio]::Volume($app, -1)
    $short = ($app -split '[!\\]')[-1] -replace '\.exe$', ''
    if ($short -match '^[0-9A-Fa-f]{8,}$') { $short = 'Firefox' }
    if ($short -eq 'App' -or $short -eq '') { $short = ($app -split '[_!]')[0] -replace '^.*\.', '' }
    $fields = @('M', $status, $position.ToString($culture), $length.ToString($culture), $volume.ToString($culture),
        (Clean $short), (Clean $media.Title), (Clean $media.Artist), (Cover $media))
    [Console]::Out.WriteLine($fields -join "`t")
}

Add-Type -AssemblyName UIAutomationClient, UIAutomationTypes
Add-Type -Namespace CoolMenu -Name Win -MemberDefinition @'
[DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr window);
[DllImport("user32.dll")] public static extern bool ShowWindowAsync(IntPtr window, int command);
[DllImport("user32.dll")] public static extern bool IsIconic(IntPtr window);
[DllImport("user32.dll")] public static extern void keybd_event(byte key, byte scan, uint flags, UIntPtr extra);
'@

function Show-Window($handle) {
    if ([CoolMenu.Win]::IsIconic($handle)) { $null = [CoolMenu.Win]::ShowWindowAsync($handle, 9) }
    # Windows only lets a background process switch windows right after a key press
    [CoolMenu.Win]::keybd_event(0x12, 0, 0, [UIntPtr]::Zero)
    [CoolMenu.Win]::keybd_event(0x12, 0, 2, [UIntPtr]::Zero)
    $null = [CoolMenu.Win]::SetForegroundWindow($handle)
}

# Selects the browser tab whose name holds the media title; otherwise just shows the program.
function Focus-Media($session) {
    $media = Await ($session.TryGetMediaPropertiesAsync()) $propertiesType
    $title = [string]$media.Title
    $app = ([string]$session.SourceAppUserModelId).ToLowerInvariant()
    if ($app -match '^[0-9a-f]{8,}$') { $app = 'firefox' }
    $processes = @(Get-Process | Where-Object { $_.ProcessName.Length -ge 3 -and $app.Contains($_.ProcessName.ToLowerInvariant()) })
    if ($processes.Count -eq 0) { return }
    $ids = $processes | ForEach-Object { $_.Id }
    $isTab = New-Object System.Windows.Automation.PropertyCondition(
        [System.Windows.Automation.AutomationElement]::ControlTypeProperty, [System.Windows.Automation.ControlType]::TabItem)
    foreach ($attempt in 1, 2) {
        $windows = [System.Windows.Automation.AutomationElement]::RootElement.FindAll(
            [System.Windows.Automation.TreeScope]::Children, [System.Windows.Automation.Condition]::TrueCondition)
        foreach ($window in $windows) {
            if ($ids -notcontains $window.Current.ProcessId) { continue }
            foreach ($tab in $window.FindAll([System.Windows.Automation.TreeScope]::Descendants, $isTab)) {
                if ($title -ne '' -and $tab.Current.Name.IndexOf($title, [StringComparison]::OrdinalIgnoreCase) -ge 0) {
                    Show-Window ([IntPtr]$window.Current.NativeWindowHandle)
                    $pattern = $null
                    if ($tab.TryGetCurrentPattern([System.Windows.Automation.SelectionItemPattern]::Pattern, [ref]$pattern)) {
                        $pattern.Select()
                    } elseif ($tab.TryGetCurrentPattern([System.Windows.Automation.InvokePattern]::Pattern, [ref]$pattern)) {
                        $pattern.Invoke()
                    }
                    return
                }
            }
        }
        # browsers only build their accessibility tree after the first request
        Start-Sleep -Milliseconds 400
    }
    $main = $processes | Where-Object { $_.MainWindowHandle -ne [IntPtr]::Zero } | Select-Object -First 1
    if ($null -ne $main) { Show-Window $main.MainWindowHandle }
}

# Live picture for the full screen player: the window of the playing program, also when it is behind the game.
Add-Type -AssemblyName System.Drawing
Add-Type -Namespace CoolMenu -Name Shot -MemberDefinition @'
[StructLayout(LayoutKind.Sequential)] public struct RECT { public int Left, Top, Right, Bottom; }
[DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr window, out RECT rect);
[DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr window, IntPtr dc, uint flags);
[DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
'@
$null = [CoolMenu.Shot]::SetProcessDPIAware()
$script:video = $false
$script:window = [IntPtr]::Zero
$script:windowAt = [DateTime]::MinValue
$script:frameNumber = 0

function Find-Window {
    $session = $manager.GetCurrentSession()
    if ($null -eq $session) { return [IntPtr]::Zero }
    $media = Await ($session.TryGetMediaPropertiesAsync()) $propertiesType
    $title = [string]$media.Title
    $app = ([string]$session.SourceAppUserModelId).ToLowerInvariant()
    if ($app -match '^[0-9a-f]{8,}$') { $app = 'firefox' }
    $found = @(Get-Process | Where-Object { $_.MainWindowHandle -ne [IntPtr]::Zero -and
        $_.ProcessName.Length -ge 3 -and $app.Contains($_.ProcessName.ToLowerInvariant()) })
    $best = $found | Where-Object { $title -ne '' -and
        $_.MainWindowTitle.IndexOf($title, [StringComparison]::OrdinalIgnoreCase) -ge 0 } | Select-Object -First 1
    if ($null -eq $best) { $best = $found | Select-Object -First 1 }
    if ($null -eq $best) { return [IntPtr]::Zero }
    return $best.MainWindowHandle
}

function Frame {
    if ([DateTime]::UtcNow -ge $script:windowAt) {
        $script:window = Find-Window
        $script:windowAt = [DateTime]::UtcNow.AddSeconds(3)
    }
    $handle = $script:window
    if ($handle -eq [IntPtr]::Zero -or [CoolMenu.Win]::IsIconic($handle)) { [Console]::Out.WriteLine("V`t"); return }
    $rect = New-Object CoolMenu.Shot+RECT
    $null = [CoolMenu.Shot]::GetWindowRect($handle, [ref]$rect)
    $w = $rect.Right - $rect.Left
    $h = $rect.Bottom - $rect.Top
    if ($w -lt 50 -or $h -lt 50) { return }
    $full = New-Object System.Drawing.Bitmap $w, $h
    $g = [System.Drawing.Graphics]::FromImage($full)
    $dc = $g.GetHdc()
    # 2 = PW_RENDERFULLCONTENT, needed for browsers that draw on the graphics card
    $ok = [CoolMenu.Shot]::PrintWindow($handle, $dc, 2)
    $g.ReleaseHdc($dc)
    $g.Dispose()
    if ($ok) {
        $scale = [Math]::Min(1.0, 1280.0 / $w)
        $small = New-Object System.Drawing.Bitmap $full, ([int]($w * $scale)), ([int]($h * $scale))
        $script:frameNumber = ($script:frameNumber + 1) % 4
        $path = Join-Path $PSScriptRoot "frame-$($script:frameNumber).jpg"
        try {
            $small.Save($path, [System.Drawing.Imaging.ImageFormat]::Jpeg)
            [Console]::Out.WriteLine("V`t$path")
        } catch { }
        $small.Dispose()
    }
    $full.Dispose()
}

function Run($line) {
    $parts = $line.Trim() -split ' '
    if ($parts[0] -eq 'video') { $script:video = $parts[1] -eq 'on'; $script:windowAt = [DateTime]::MinValue; return }
    $session = $manager.GetCurrentSession()
    if ($null -eq $session) { return }
    switch ($parts[0]) {
        'focus'  { Focus-Media $session }
        'toggle' { $null = $session.TryTogglePlayPauseAsync() }
        'next'   { $null = $session.TrySkipNextAsync() }
        'prev'   { $null = $session.TrySkipPreviousAsync() }
        'seek'   { $null = $session.TryChangePlaybackPositionAsync([long]([double]::Parse($parts[1], $culture) * 10000000)) }
        'vol'    { $null = [CoolMenu.Audio]::Volume([string]$session.SourceAppUserModelId, [float]::Parse($parts[1], $culture)) }
    }
}

$stdin = New-Object System.IO.StreamReader ([Console]::OpenStandardInput())
$read = $stdin.ReadLineAsync()
$next = [DateTime]::UtcNow
while ($true) {
    $wait = 100
    if ($script:video) { $wait = 60 }
    if ($read.Wait($wait)) {
        if ($null -eq $read.Result) { break }
        Run $read.Result
        $read = $stdin.ReadLineAsync()
        $next = [DateTime]::UtcNow.AddMilliseconds(300)
    }
    if ($script:video) {
        Frame
        [Console]::Out.Flush()
    }
    if ([DateTime]::UtcNow -ge $next) {
        Report
        [Console]::Out.Flush()
        $next = [DateTime]::UtcNow.AddSeconds(1)
    }
}
