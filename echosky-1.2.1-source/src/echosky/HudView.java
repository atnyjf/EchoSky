package echosky;

import java.util.List;

/** The on-screen widget. Knows nothing about Minecraft, so it can also be previewed in the menu. */
public class HudView {
    private static String toast; private static long toastAt;
    static void toast(String s) { toast = s; toastAt = System.nanoTime(); }

    static String line() {
        List<Lyrics.Line> l = Lyrics.lines;
        int i = Lyrics.indexAt(l, World3D.lyricTime());
        return i < 0 ? "" : l.get(i).text();
    }
    static String time(long ms) { long s = Math.max(0, ms / 1000); return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60; }
    static float progress(Media.Track t) { return t == null || t.durationMs() <= 0 ? 0 : Math.max(0, Math.min(1, Media.position() / (float) t.durationMs())); }

    /** Draws inside a screen of W x H design units. */
    static void draw(Ui u, float W, float H, int fps, int ping, int accent) {
        Config c = Config.get;
        if (c.hud == Config.Hud.OFF) return;
        Media.Track t = Media.track;
        long now = System.nanoTime();
        boolean toasting = c.toasts && toast != null && now - toastAt < 1_900_000_000L;
        float tk = Ui.ease("hud.toast", toasting ? 1 : 0, 16);
        String title = t == null ? "EchoSky" : Lyrics.cleanTitle(t.title()), artist = t == null ? "Press K to open" : Lyrics.cleanArtist(t.artist());
        if (c.hud == Config.Hud.CARD) card(u, W, H, t, title, artist, accent, tk);
        else {
            boolean bar = c.hud == Config.Hud.LYRIC;
            String line = bar ? line() : "";
            boolean words = !line.isEmpty();
            String main = u.cut(words ? line : title, 9.5f, true, bar ? 300 : 150), sub = words ? "" : u.cut(artist, 8.5f, false, 90);
            float content = u.width(main, 9.5f, true) + (sub.isEmpty() ? 0 : 6 + u.width(sub, 8.5f, false));
            if (toasting) content = u.width(toast, 9.5f, true);
            float w = Ui.ease("hud.w", content + 38, 13), h = 22;
            float fw = c.pillFps ? u.width("000 fps", 8.5f, false) + 14 : 0, pw = c.pillPing ? u.width("000 ms", 8.5f, false) + 24 : 0;
            float x = switch (c.side) { case LEFT -> 8 + (fw > 0 ? fw + 4 : 0); case CENTER -> (W - w) / 2; case RIGHT -> W - 8 - w - (pw > 0 ? pw + 4 : 0); };
            float y = c.bottom ? H - 74 : 7;
            u.shadow(x, y + 2, w, h, 9, 0x66000000);
            u.round(x, y, w, h, 11, 0xE6101420);
            u.ring(x, y, w, h, 11, .5f, 0x26FFFFFF);
            dot(u, x + 4.5f, y + 4.5f, 13, accent);
            u.arc(x + 11, y + 11, 9.2f, 1.2f, progress(t), accent);
            u.clip(x + 20, y, w - 24, h);
            float a = u.alpha;
            u.alpha = a * (1 - tk);
            u.text(main, x + 25, y + 11 - tk * 14, 9.5f, true, 0xFFF4F6FB);
            if (!sub.isEmpty()) u.text(sub, x + 31 + u.width(main, 9.5f, true), y + 11 - tk * 14, 8.5f, false, 0xFFA9B2C6);
            u.alpha = a * tk;
            if (toast != null) u.text(toast, x + 25, y + 25 - tk * 14, 9.5f, true, accent);
            u.alpha = a;
            u.unclip();
            chips(u, x - fw - 4, x + w + 4, y, h, fw, pw, fps, ping);
        }
    }
    private static void chips(Ui u, float lx, float rx, float y, float h, float fw, float pw, int fps, int ping) {
        if (fw > 0) { u.round(lx, y + 2, fw, h - 4, 9, 0xB3101420); u.center(fps + " fps", lx + fw / 2, y + h / 2, 8.5f, false, 0xFFE3E8F2); }
        if (pw > 0) {
            u.round(rx, y + 2, pw, h - 4, 9, 0xB3101420);
            int on = ping < 80 ? 4 : ping < 150 ? 3 : ping < 300 ? 2 : 1, col = on > 2 ? 0xFF4BE39B : on == 2 ? 0xFFFFC857 : 0xFFFF6B6B;
            for (int i = 0; i < 4; i++) u.round(rx + 7 + i * 2.8f, y + h / 2 + 3 - i * 1.6f, 1.8f, 1.4f + i * 1.6f, .7f, i < on ? col : 0x40FFFFFF);
            u.text(ping + " ms", rx + 20, y + h / 2, 8.5f, false, 0xFFE3E8F2);
        }
    }
    private static void card(Ui u, float W, float H, Media.Track t, String title, String artist, int accent, float tk) {
        Config c = Config.get;
        float w = 186, h = 52, y = c.bottom ? H - h - 46 : 9;
        float x = switch (c.side) { case LEFT -> 9; case CENTER -> (W - w) / 2; case RIGHT -> W - w - 9; };
        u.shadow(x, y + 3, w, h, 14, 0x80000000);
        u.round(x, y, w, h, 12, 0xEB101420);
        u.ring(x, y, w, h, 12, .5f, 0x26FFFFFF);
        cover(u, x + 7, y + 7, 38, accent);
        float tx = x + 53, tw = w - 63;
        String sub = toast != null && tk > .5f ? toast : artist;
        u.text(u.cut(title, 10.5f, true, tw), tx, y + 14, 10.5f, true, 0xFFF4F6FB);
        u.text(u.cut(sub, 8.5f, false, tw), tx, y + 26, 8.5f, false, tk > .5f ? accent : 0xFFA9B2C6);
        u.round(tx, y + 36, tw, 2.4f, 1.2f, 0x2EFFFFFF);
        float p = progress(t);
        if (p > 0) u.round(tx, y + 36, Math.max(2.4f, tw * p), 2.4f, 1.2f, accent);
        if (t != null) { u.text(time(Media.position()), tx, y + 44.5f, 6.5f, false, 0xFF8B95AB); if (t.durationMs() > 0) u.right(time(t.durationMs()), tx + tw, y + 44.5f, 6.5f, false, 0xFF8B95AB); }
        float fw = c.pillFps ? u.width("000 fps", 8.5f, false) + 14 : 0, pw = c.pillPing ? u.width("000 ms", 8.5f, false) + 24 : 0;
        float cy = c.bottom ? y - 24 : y + h + 3, start = c.side == Config.Side.RIGHT ? x + w - fw - pw - 4 : c.side == Config.Side.LEFT ? x : x + (w - fw - pw - 4) / 2;
        int fps = FPS, ping = PING;
        chips(u, start, start + fw + (fw > 0 ? 4 : 0), cy, 22, fw, pw, fps, ping);
    }
    static int FPS, PING;
    static void dot(Ui u, float x, float y, float size, int accent) {
        if (Art.cover) u.image("dot", x, y, size, size, 0, 0, 96, 96, 0xFFFFFFFF);
        else { u.round(x, y, size, size, size / 2, Ui.mix(accent, 0xFF101420, .55f)); u.icon("note", x + size / 2, y + size / 2, size * .66f, 0xFFFFFFFF); }
    }
    static void cover(Ui u, float x, float y, float size, int accent) {
        if (Art.cover) u.image("cover", x, y, size, size, 0, 0, Art.COVER, Art.COVER, 0xFFFFFFFF);
        else { u.round(x, y, size, size, size * .24f, Ui.mix(accent, 0xFF101420, .55f)); u.icon("note", x + size / 2, y + size / 2, size * .62f, 0xFFFFFFFF); }
    }
}
