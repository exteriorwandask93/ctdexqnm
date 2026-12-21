# Windows PowerShell 5.1 supplies the WinRT projection. Commands and metadata travel over stdin/stdout.
$ErrorActionPreference = 'Stop'
$utf8 = [Text.UTF8Encoding]::new($false)
$requests = [IO.StreamReader]::new([Console]::OpenStandardInput(), $utf8)
$responses = [IO.StreamWriter]::new([Console]::OpenStandardOutput(), $utf8)
$responses.AutoFlush = $true
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType=WindowsRuntime]
$mediaType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType=WindowsRuntime]
$asTask = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Length -eq 1 -and
    $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
} | Select-Object -First 1

function Await-Result($operation, [Type]$type) {
    $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
    if (-not $task.Wait(2500)) {
        $operation.Cancel()
        throw 'SMTC timeout'
    }
    return $task.Result
}

function Read-Cover($thumbnail) {
    $type = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType=WindowsRuntime]
    $stream = Await-Result ($thumbnail.OpenReadAsync()) $type
    try {
        if ($stream.Size -gt 0 -and $stream.Size -le 2097152) {
            $inputStream = [IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
            $reader = [IO.BinaryReader]::new($inputStream)
            try { return [Convert]::ToBase64String($reader.ReadBytes([int]$stream.Size)) }
            finally { $reader.Dispose() }
        }
    } finally { $stream.Dispose() }
}

$manager = Await-Result ($managerType::RequestAsync()) $managerType
$lastCover = $null
while ($null -ne ($request = $requests.ReadLine())) {
    try {
        $poll = $request -eq 'track' -or $request -eq 'cover'
        $parts = $request.Split(' ')
        if ($request -match '^SEEK ([0-9]+)$') {
            if (!$session) { throw 'No session' }
            try {
                $timeline = $session.GetTimelineProperties()
                $durationMs = [long]($timeline.EndTime - $timeline.StartTime).TotalMilliseconds
                if ($durationMs -gt 0) {
                    $positionMs = [Math]::Max(0L, [Math]::Min([long]$Matches[1], $durationMs))
                    $ticks = $positionMs * 10000L
                    $null = $session.TryChangePlaybackPositionAsync($ticks)
                }
            } catch {}
        } elseif ($parts.Length -eq 2) {
            # Operate on the session whose metadata was displayed, not a newly focused app.
            if (!$session) { throw 'No session' }
            switch ($parts[0]) {
                'previous' { $null = Await-Result ($session.TrySkipPreviousAsync()) ([bool]) }
                'toggle'   { $null = Await-Result ($session.TryTogglePlayPauseAsync()) ([bool]) }
                'next'     { $null = Await-Result ($session.TrySkipNextAsync()) ([bool]) }
            }
            $request = $parts[1]
        } else {
            $session = $manager.GetCurrentSession()
            if (!$session -or $session.GetPlaybackInfo().PlaybackStatus -ne 'Playing') {
                foreach ($candidate in $manager.GetSessions()) {
                    if ($candidate.GetPlaybackInfo().PlaybackStatus -eq 'Playing') {
                        $session = $candidate
                        break
                    }
                }
            }
        }
        $playback = $session.GetPlaybackInfo()
        if ([string]$playback.PlaybackStatus -notin 'Playing','Paused') { throw 'No track' }
        $media = Await-Result ($session.TryGetMediaPropertiesAsync()) $mediaType
        # Keep transport commands on the displayed session. On polls, prefer another player over TikTok.
        if ($poll -and ($session.SourceAppUserModelId -match 'TikTok' -or $media.Title -match 'TikTok')) {
            foreach ($other in $manager.GetSessions()) {
                try {
                    $info = $other.GetPlaybackInfo()
                    if ([string]$info.PlaybackStatus -notin 'Playing','Paused' -or $other.SourceAppUserModelId -match 'TikTok') { continue }
                    $item = Await-Result ($other.TryGetMediaPropertiesAsync()) $mediaType
                    if (!$item.Title -or $item.Title -match 'TikTok') { continue }
                    $session = $other
                    $playback = $info
                    $media = $item
                    if ($info.PlaybackStatus -eq 'Playing') { break }
                } catch {}
            }
        }
        if ([string]::IsNullOrWhiteSpace($media.Title)) { throw 'No title' }
        $playing = $playback.PlaybackStatus -eq 'Playing'
        $rate = if ($playback.PlaybackRate -gt 0) { $playback.PlaybackRate } else { 1.0 }
        $track = @{ title = $media.Title; artist = [string]$media.Artist; playing = $playing
                    position = 0; duration = 0; rate = $rate }
        try {
            $timeline = $session.GetTimelineProperties()
            $track.duration = [long]($timeline.EndTime - $timeline.StartTime).TotalMilliseconds
            $track.position = [long]($timeline.Position - $timeline.StartTime).TotalMilliseconds
            if ($playing -and $timeline.LastUpdatedTime.Year -gt 1970) {
                $elapsed = ([DateTimeOffset]::UtcNow - $timeline.LastUpdatedTime).TotalMilliseconds
                $track.position += [long]([Math]::Max(0.0, $elapsed) * $rate)
            }
        } catch {}
        $track.canSeek = $track.duration -gt 0
        try {
            $allowed = $playback.Controls.IsPlaybackPositionEnabled
            if ($null -ne $allowed) { $track.canSeek = $track.canSeek -and $allowed }
        } catch {}
        if ($request -eq 'cover' -and $media.Thumbnail) {
            $key = $session.SourceAppUserModelId + [char]0 + $media.Title + [char]0 + $media.Artist
            if ($key -cne $lastCover) {
                try { $track.cover = Read-Cover $media.Thumbnail } catch {}
                $lastCover = $key
            }
        } else { $lastCover = $null }
        $responses.WriteLine((ConvertTo-Json -InputObject $track -Compress))
    } catch {
        $lastCover = $null
        $session = $null
        $responses.WriteLine('null')
    }
}
