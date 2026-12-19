package echosky;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Reads the current song from Windows' own media controls through a small PowerShell helper. */
public class Media {
    public record Track(String title, String artist, String album, long durationMs) {}

    public static volatile Track track;
    public static volatile boolean playing;
    public static volatile byte[] art;
    public static volatile int artVersion;
    public static volatile String status = "Starting";
    private static volatile long basePos, baseNano;
    private static volatile Writer commands;

    // Only single quotes inside, so it survives Windows argument quoting.
    private static final String SCRIPT = """
        $ErrorActionPreference='Stop';
        [Console]::OutputEncoding=New-Object System.Text.UTF8Encoding $false;
        Add-Type -AssemblyName System.Runtime.WindowsRuntime;
        $null=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime];
        $null=[Windows.Storage.Streams.IRandomAccessStreamWithContentType,Windows.Storage.Streams,ContentType=WindowsRuntime];
        $asTask=([System.WindowsRuntimeSystemExtensions].GetMethods()|Where-Object{$_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'})[0];
        $asStream=([System.IO.WindowsRuntimeStreamExtensions].GetMethods()|Where-Object{$_.Name -eq 'AsStreamForRead' -and $_.GetParameters().Count -eq 1})[0];
        function Await($op,$type){$t=$asTask.MakeGenericMethod($type).Invoke($null,@($op));if(-not $t.Wait(3000)){throw 'timeout'};$t.Result};
        $mgr=Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]);
        $in=New-Object System.IO.StreamReader([Console]::OpenStandardInput());
        $read=$in.ReadLineAsync();
        $last='';$artTries=0;
        while($true){
          try{
            if($read.IsCompleted){
              $cmd=$read.Result;
              if($null -eq $cmd -or $cmd -eq 'quit'){break};
              $read=$in.ReadLineAsync();
              $cs=$mgr.GetCurrentSession();
              if($null -ne $cs){
                if($cmd -eq 'toggle'){$null=$cs.TryTogglePlayPauseAsync()}
                elseif($cmd -eq 'next'){$null=$cs.TrySkipNextAsync()}
                elseif($cmd -eq 'prev'){$null=$cs.TrySkipPreviousAsync()}
              }
            };
            $s=$mgr.GetCurrentSession();
            if($null -eq $s){[Console]::Out.WriteLine('{}');$last=''}
            else{
              $p=Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]);
              $tl=$s.GetTimelineProperties();
              $on=($s.GetPlaybackInfo().PlaybackStatus.ToString() -eq 'Playing');
              $pos=$tl.Position.TotalMilliseconds;
              if($on -and $tl.LastUpdatedTime.Year -gt 2000){$pos+=([DateTimeOffset]::UtcNow-$tl.LastUpdatedTime).TotalMilliseconds};
              $key=$p.Title+'|'+$p.Artist;
              if($key -ne $last){$last=$key;$artTries=6};
              $o=@{title=$p.Title;artist=$p.Artist;album=$p.AlbumTitle;dur=[long]($tl.EndTime-$tl.StartTime).TotalMilliseconds;pos=[long]$pos;playing=$on};
              [Console]::Out.WriteLine((ConvertTo-Json $o -Compress));
              if($artTries -gt 0){
                $artTries--;
                if($null -ne $p.Thumbnail -and $artTries -lt 5){
                  try{
                    $ras=Await ($p.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType]);
                    $st=$asStream.Invoke($null,@($ras));
                    $ms=New-Object System.IO.MemoryStream;
                    $st.CopyTo($ms);$st.Dispose();
                    if($ms.Length -gt 0 -and $ms.Length -lt 8000000){
                      [Console]::Out.WriteLine((ConvertTo-Json @{art=[Convert]::ToBase64String($ms.ToArray())} -Compress));
                      $artTries=0
                    }
                  }catch{[Console]::Error.WriteLine('art: '+$_.Exception.Message)}
                }
              }
            }
          }catch{[Console]::Error.WriteLine($_.Exception.Message)};
          Start-Sleep -Milliseconds 350
        }
        """;

    static void start() {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            status = "Music detection needs Windows";
            return;
        }
        Thread t = new Thread(Media::run, "EchoSky-Media");
        t.setDaemon(true);
        t.start();
    }

    private static void run() {
        for (int attempt = 0; attempt < 5; attempt++) {
            try {
                Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-NoLogo", "-NonInteractive", "-Command",
                        SCRIPT.replace("\r", "").replace('\n', ' ')).start();
                Runtime.getRuntime().addShutdownHook(new Thread(p::destroy));
                commands = new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8);
                Thread err = new Thread(() -> {
                    try (var r = new BufferedReader(new InputStreamReader(p.getErrorStream()))) {
                        String l; int n = 0;
                        while ((l = r.readLine()) != null) if (n++ < 30) EchoSky.LOG.warn("media helper: {}", l);
                    } catch (IOException ignored) {}
                }, "EchoSky-Media-Err");
                err.setDaemon(true);
                err.start();
                try (var r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String l;
                    while ((l = r.readLine()) != null) {
                        try { handle(l); } catch (RuntimeException e) { EchoSky.LOG.debug("Bad media line", e); }
                    }
                }
                EchoSky.LOG.warn("Media helper stopped, code {}", p.waitFor());
            } catch (Exception e) {
                EchoSky.LOG.warn("Media helper failed", e);
            }
            status = "Reconnecting to Windows media";
            commands = null; playing = false;
            try { Thread.sleep(4000); } catch (InterruptedException e) { return; }
        }
        status = "Music detection unavailable";
    }

    private static void handle(String line) {
        JsonObject o = JsonParser.parseString(line).getAsJsonObject();
        if (o.has("art")) {
            art = Base64.getDecoder().decode(o.get("art").getAsString());
            artVersion++;
            return;
        }
        String title = str(o, "title");
        if (title.isBlank()) {
            if (track != null) { track = null; art = null; artVersion++; Lyrics.clear(); }
            playing = false;
            status = "Nothing playing";
            return;
        }
        status = "Connected";
        boolean on = o.get("playing").getAsBoolean();
        long pos = Math.max(0, o.get("pos").getAsLong());
        long dur = o.get("dur").getAsLong();
        Track old = track;
        boolean changed = old == null || !old.title().equals(title) || !old.artist().equals(str(o, "artist"));
        // Small differences are just measuring noise; ignoring them keeps lyrics from jittering.
        if (changed || on != playing || Math.abs(pos - position()) > 180) { basePos = pos; baseNano = System.nanoTime(); }
        playing = on;
        if (changed) {
            art = null; artVersion++;
            Track t = new Track(title, str(o, "artist"), str(o, "album"), dur);
            track = t;
            Lyrics.request(t);
            EchoSky.LOG.info("Now playing: {} - {}", t.artist(), t.title());
        } else if (old.durationMs() != dur) track = new Track(old.title(), old.artist(), old.album(), dur);
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString().trim() : "";
    }
    public static long position() {
        return playing ? basePos + (System.nanoTime() - baseNano) / 1_000_000 : basePos;
    }
    public static void send(String cmd) {
        Writer w = commands;
        if (w == null) return;
        Thread t = new Thread(() -> { try { synchronized (w) { w.write(cmd + "\n"); w.flush(); } } catch (IOException ignored) {} });
        t.setDaemon(true);
        t.start();
    }
}
