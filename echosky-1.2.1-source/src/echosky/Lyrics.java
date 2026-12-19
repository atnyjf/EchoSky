package echosky;

import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/** Looks up time-synced lyrics on lrclib.net while a song plays. Nothing is bundled or saved. */
public class Lyrics {
    public record Line(long ms, String text) {}
    public enum State { NONE, SEARCHING, FOUND, NOT_FOUND, OFFLINE }

    public static volatile List<Line> lines = List.of();
    static void clear() { wanted = null; lines = List.of(); state = State.NONE; }
    public static volatile State state = State.NONE;
    private static volatile Media.Track wanted;
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "EchoSky-Lyrics"); t.setDaemon(true); return t; });
    private static final Map<String, List<Line>> CACHE = new LinkedHashMap<>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, List<Line>> e) { return size() > 40; } };

    static void request(Media.Track t) {
        wanted = t;
        lines = List.of();
        state = State.SEARCHING;
        POOL.submit(() -> {
            if (wanted != t) return;
            List<Line> found = List.of();
            State st;
            String key = t.title() + "|" + t.artist();
            try {
                List<Line> c = CACHE.get(key);
                found = c != null ? c : search(t);
                CACHE.put(key, found);
                st = found.isEmpty() ? State.NOT_FOUND : State.FOUND;
            } catch (Exception e) {
                st = State.OFFLINE;
                EchoSky.LOG.warn("Lyrics lookup failed: {}", e.toString());
            }
            if (wanted == t) { lines = found; state = st; EchoSky.LOG.info("Lyrics: {} ({} lines)", st, found.size()); }
        });
    }

    private static List<Line> search(Media.Track t) throws IOException {
        String title = cleanTitle(t.title()), artist = cleanArtist(t.artist());
        List<Line> l = pick("track_name=" + enc(title) + "&artist_name=" + enc(artist), t.durationMs());
        // Browser videos are often called "Artist - Song".
        int dash = title.indexOf(" - ");
        if (l.isEmpty() && dash > 0)
            l = pick("track_name=" + enc(title.substring(dash + 3)) + "&artist_name=" + enc(title.substring(0, dash)), t.durationMs());
        if (l.isEmpty()) l = pick("q=" + enc(title + " " + artist), t.durationMs());
        return l;
    }

    private static List<Line> pick(String query, long dur) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create("https://lrclib.net/api/search?" + query).toURL().openConnection();
        c.setRequestProperty("User-Agent", "EchoSky/1.0 (Minecraft mod)");
        c.setConnectTimeout(8000);
        c.setReadTimeout(15000);
        if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
        JsonArray arr;
        try (Reader r = new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8)) { arr = JsonParser.parseReader(r).getAsJsonArray(); }
        String best = null;
        double bestDiff = Double.MAX_VALUE;
        for (JsonElement e : arr) {
            JsonObject o = e.getAsJsonObject();
            if (!o.has("syncedLyrics") || o.get("syncedLyrics").isJsonNull()) continue;
            double d = o.has("duration") && !o.get("duration").isJsonNull() ? o.get("duration").getAsDouble() : 0;
            double diff = dur > 0 ? Math.abs(d - dur / 1000.0) : 0;
            if (diff < bestDiff) { bestDiff = diff; best = o.get("syncedLyrics").getAsString(); }
        }
        // A very different length means a different version, and its timing would be wrong.
        return best == null || bestDiff > 25 ? List.of() : parse(best);
    }

    private static final Pattern STAMP = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");

    static List<Line> parse(String lrc) {
        List<Line> out = new ArrayList<>();
        for (String raw : lrc.split("\\R")) {
            Matcher m = STAMP.matcher(raw);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (m.find() && raw.substring(end, m.start()).isBlank()) {
                String f = m.group(3) == null ? "0" : m.group(3);
                long frac = Long.parseLong(f) * (f.length() == 1 ? 100 : f.length() == 2 ? 10 : 1);
                times.add(Long.parseLong(m.group(1)) * 60000 + Long.parseLong(m.group(2)) * 1000 + frac);
                end = m.end();
            }
            if (times.isEmpty()) continue;
            String text = raw.substring(end).replaceAll("<\\d+:\\d+[.:]\\d+>", "").replaceAll("\\s+", " ").trim();
            for (long t : times) out.add(new Line(t, text));
        }
        out.sort(Comparator.comparingLong(Line::ms));
        return List.copyOf(out);
    }

    static int indexAt(List<Line> l, long ms) {
        int lo = 0, hi = l.size() - 1, r = -1;
        while (lo <= hi) { int m = (lo + hi) >>> 1; if (l.get(m).ms() <= ms) { r = m; lo = m + 1; } else hi = m - 1; }
        return r;
    }
    static String cleanTitle(String s) {
        String c = s.replaceAll("(?i)\\s*[(\\[][^)\\]]*(official|lyric|video|audio|visuali[sz]er|remaster|\\bhd\\b|\\b4k\\b|feat\\.?|\\bft\\.?)[^)\\]]*[)\\]]", "")
                .replaceAll("(?i)\\s+-\\s+(\\d{4}\\s+)?remaster(ed)?.*$", "").trim();
        return c.isEmpty() ? s : c;
    }
    static String cleanArtist(String s) { return s.replaceAll("(?i)\\s*-\\s*topic$|vevo$", "").trim(); }
    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
