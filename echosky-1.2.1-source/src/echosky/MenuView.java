package echosky;

import java.util.*;
import java.util.function.*;

/** The menu: a player that is always there on the left, settings on the right. */
public class MenuView {
    static final float W = 560, H = 330;
    private enum Tab { SKIES("Skies", "sky"), LYRICS("Lyrics", "lyrics"), HUD("HUD", "hud"), HELP("Help", "help");
        final String label, icon; Tab(String l, String i) { label = l; icon = i; } }
    private record Hit(String id, float x, float y, float w, float h, DoubleConsumer act, boolean drag) {
        boolean in(float mx, float my) { return mx >= x && mx < x + w && my >= y && my < y + h; } }

    private static final int TEXT = 0xFFF4F6FB, DIM = 0xFFA9B2C6, FAINT = 0xFF7F8AA2, TILE = 0x1FFFFFFF, LINE = 0x26FFFFFF;
    private static final float RX = 208, RW = 334, TOP = 60, VIEW = H - TOP - 14;
    private static Tab tab = Tab.SKIES;
    private static final float[] scroll = new float[4];
    private List<Hit> hits = List.of(), next;
    private Hit held;
    private Ui u; private float mx, my, contentH; private int accent; private boolean inView;

    static void open() { Ui.snap("menu", 0); for (Tab t : Tab.values()) Ui.snap("page" + t, t == tab ? 1 : 0); }
    static float scale(int w, int h) { return Math.max(.6f, Math.min(Math.min(w * .74f / W, h * .72f / H), 6)); }
    static void tab(int i) { tab = Tab.values()[i]; }

    static int accent() {
        int a = Skies.active() ? Skies.accent() : 0xFF7FB2FF;
        Skies.Palette p = Skies.album;
        if (Art.cover && p != null) a = p.rgb(3);
        float[] h = java.awt.Color.RGBtoHSB(a >> 16 & 255, a >> 8 & 255, a & 255, null);
        return java.awt.Color.HSBtoRGB(h[0], Math.min(h[1], .58f), Math.max(h[2], .96f)); // always readable on dark
    }

    /** px, py are the mouse in design units, sw and sh the screen size in design units. */
    void draw(Ui ui, float sw, float sh, float px, float py) {
        u = ui; next = new ArrayList<>(); accent = accent();
        float o = Ui.ease("menu", 1, 11);
        u.alpha = o;
        u.rect(0, 0, sw, sh, Ui.a(0x05070C, .28f), Ui.a(0x05070C, .45f));
        u.ox = (sw - W) / 2; u.oy = (sh - H) / 2 + (1 - o) * 14;
        mx = px - u.ox; my = py - u.oy;
        u.shadow(0, 8, W, H, 34, 0xB0000000);
        if (Art.backdrop) u.image("backdrop", 0, 0, W, H, 0, 0, Art.BW, Art.BH, 0xFFFFFFFF); else u.round(0, 0, W, H, 16, 0xFF141826);
        u.ring(0, 0, W, H, 16, .6f, 0x33FFFFFF);
        inView = true;
        player();
        tabs();
        page();
        hits = next;
        u.ox = u.oy = 0; u.alpha = 1;
    }

    private void player() {
        Media.Track t = Media.track;
        u.round(12, 12, 182, H - 24, 12, 0x4D080A12);
        float c = 158, x = 24, y = 24;
        float pop = Art.cover ? Math.min(1, (System.nanoTime() - Art.coverSince) / 4e8f) : 1, beat = Ui.ease("cover", Media.playing ? 1 : .94f, 9) * (.94f + .06f * pop);
        float cs = c * beat, cx = x + (c - cs) / 2, cy = y + (c - cs) / 2;
        u.shadow(cx + 4, cy + 8, cs - 8, cs - 8, 16, 0x99000000);
        if (Art.cover) u.image("cover", cx, cy, cs, cs, 0, 0, Art.COVER, Art.COVER, 0xFFFFFFFF);
        else { u.round(cx, cy, cs, cs, 12, 0xFF1C2233); u.glow(cx + 20, cy + 20, cs - 40, cs - 40, Ui.a(accent, .35f)); u.icon("note", cx + cs / 2, cy + cs / 2, 52, 0xE6FFFFFF); }
        String title = t == null ? "Nothing playing" : Lyrics.cleanTitle(t.title()), artist = t == null ? "Start a song in any app" : Lyrics.cleanArtist(t.artist());
        u.text(u.cut(title, 14, true, c), x, 197, 14, true, TEXT);
        u.text(u.cut(artist, 10.5f, false, c), x, 212, 10.5f, false, DIM);
        float p = HudView.progress(t);
        u.round(x, 225, c, 3, 1.5f, 0x33FFFFFF);
        if (p > 0) { u.round(x, 225, Math.max(3, c * p), 3, 1.5f, accent); u.round(x + c * p - 3.5f, 223, 7, 7, 3.5f, TEXT); }
        if (t != null) { u.text(HudView.time(Media.position()), x, 236, 7.5f, false, FAINT); if (t.durationMs() > 0) u.right(HudView.time(t.durationMs()), x + c, 236, 7.5f, false, FAINT); }
        transport("prev", x + 34, 255, 15, "prev");
        transport("toggle", x + c / 2, 255, 17, Media.playing ? "pause" : "play");
        transport("next", x + c - 34, 255, 15, "next");
        // The line being sung right now.
        String line = t == null ? "" : HudView.line();
        String note = !line.isEmpty() ? line : switch (Lyrics.state) {
            case SEARCHING -> "Finding lyrics..."; case FOUND -> "\u2022 \u2022 \u2022"; case NOT_FOUND -> "No synced lyrics for this one";
            case OFFLINE -> "Can't reach the lyrics service"; case NONE -> Media.status.equals("Nothing playing") ? "" : Media.status; };
        List<String> rows = wrap(note, 9.5f, c, 2);
        for (int i = 0; i < rows.size(); i++) u.center(rows.get(i), x + c / 2, 287 - (rows.size() - 1) * 6 + i * 12, 9.5f, !line.isEmpty(), line.isEmpty() ? FAINT : accent);
    }
    private void transport(String cmd, float cx, float cy, float r, String icon) {
        boolean main = cmd.equals("toggle");
        float h = hover("tr" + cmd, cx - r, cy - r, r * 2, r * 2);
        if (main) u.round(cx - r, cy - r, r * 2, r * 2, r, Ui.mix(accent, 0xFFFFFFFF, h * .35f));
        else if (h > 0) u.round(cx - r, cy - r, r * 2, r * 2, r, Ui.a(0xFFFFFF, .14f * h));
        u.icon(icon, cx, cy, main ? 17 : 16, main ? 0xFF10131C : Ui.mix(DIM, TEXT, h));
        hit("tr" + cmd, cx - r, cy - r, r * 2, r * 2, () -> EchoSky.control(cmd));
    }

    private void tabs() {
        Tab[] all = Tab.values();
        float w = RW / all.length, pos = Ui.ease("tab", tab.ordinal(), 15);
        u.round(RX, 16, RW, 30, 15, 0x4D080A12);
        u.round(RX + 3 + pos * (w - 1.5f), 19, w - 1.5f, 24, 12, accent);
        for (Tab t : all) {
            float x = RX + 3 + t.ordinal() * (w - 1.5f), on = Math.max(0, 1 - Math.abs(pos - t.ordinal())), tw = u.width(t.label, 10.5f, true) + 17;
            int col = Ui.mix(Ui.mix(DIM, TEXT, hover("tab" + t, x, 19, w, 24)), 0xFF10131C, on);
            float sx = x + (w - 1.5f - tw) / 2;
            u.icon(t.icon, sx + 6, 31, 12, col);
            u.text(t.label, sx + 17, 31, 10.5f, true, col);
            hit("tab" + t, x, 19, w, 24, () -> { if (tab != t) { tab = t; Ui.snap("page" + t, 0); } });
        }
    }

    private void page() {
        int i = tab.ordinal();
        float in = Ui.ease("page" + tab, 1, 12), a = u.alpha, sc = Ui.ease("scroll" + tab, scroll[i], 18);
        inView = my >= TOP - 4 && my < TOP + VIEW + 4;
        u.clip(RX - 4, TOP - 4, RW + 8, VIEW + 8);
        u.alpha = a * in; u.oy += (1 - in) * 8 - sc; my += sc;
        float t = TOP;
        t = switch (tab) { case SKIES -> skies(t); case LYRICS -> lyrics(t); case HUD -> hud(t); case HELP -> help(t); };
        u.oy -= (1 - in) * 8 - sc; my -= sc; u.alpha = a;
        u.unclip();
        contentH = t - TOP;
        float max = Math.max(0, contentH - VIEW);
        scroll[i] = Math.max(0, Math.min(max, scroll[i]));
        if (max > 1) { float bh = VIEW * VIEW / contentH; u.round(RX + RW + 6, TOP + (VIEW - bh) * Math.min(1, sc / max), 2.4f, bh, 1.2f, 0x40FFFFFF); }
        inView = true;
    }

    private float skies(float t) {
        Config c = Config.get;
        float w = (RW - 16) / 3, h = w * Art.TH / Art.TW;
        for (Skies.Preset s : Skies.Preset.values()) {
            int i = s.ordinal();
            float x = RX + i % 3 * (w + 8), y = t + i / 3 * (h + 8), hv = hover("sky" + s, x, y, w, h), on = Ui.ease("sel" + s, c.sky == s ? 1 : 0, 14);
            if (on > 0) u.shadow(x, y, w, h, 9, Ui.a(accent, .55f * on));
            if (Art.thumbs) u.image("skies", x, y, w, h, i % 3 * Art.TW, i / 3 * Art.TH, Art.TW, Art.TH, 0xFFFFFFFF); else u.round(x, y, w, h, 8, 0xFF222A3D);
            float r = 16 * w / Art.TW;
            if (hv > 0 && on < 1) u.ring(x, y, w, h, r, 1, Ui.a(0xFFFFFF, .55f * hv * (1 - on)));
            if (on > 0) { u.ring(x - 1.5f, y - 1.5f, w + 3, h + 3, r + 1.5f, 1.8f, Ui.a(accent, on)); u.round(x + w - 19, y + 5, 14, 14, 7, Ui.a(accent, on)); u.icon("check", x + w - 12, y + 12, 10, Ui.a(0x10131C, on)); }
            u.text(s.label, x + 7, y + h - 9.5f, 9, true, TEXT);
            hit("sky" + s, x, y, w, h, () -> c.sky = s);
        }
        t += 3 * (h + 8) + 4;
        t = slider(t, "Movement", c.skySpeed / 4, c.skySpeed < .01f ? "Still" : Math.round(c.skySpeed * 100) + "%", v -> c.skySpeed = (float) v * 4, 1 / 4f);
        t = slider(t, "Stars", c.starAmount / 2, Math.round(c.starAmount * 100) + "%", v -> c.starAmount = (float) v * 2, .5f);
        t = toggle(t, "Color the clouds", "Clouds pick up the sky's light", c.clouds, () -> c.clouds ^= true);
        return toggle(t, "Color the distance", "Far hills fade into the sky", c.fog, () -> c.fog ^= true);
    }

    private float lyrics(float t) {
        Config c = Config.get;
        preview(t); t += 88;
        t = toggle(t, "3D lyrics", "Show the words in your world", c.lyrics, () -> c.lyrics ^= true);
        t = label(t, "Where they appear");
        String[] icons = {"float", "front", "wall", "big"};
        t = chips(t, "lay", Config.Layout.values(), c.layout, v -> c.layout = v, v -> v.label, v -> icons[v.ordinal()], null, 40);
        t = label(t, "Effect");
        t = chips(t, "fx", Config.Effect.values(), c.effect, v -> c.effect = v, v -> v.label, null, null, 26);
        t = label(t, "Font");
        t = chips(t, "font", Config.Face.values(), c.face, v -> c.face = v, v -> v.label, null, v -> v, 30);
        t = label(t, "Color");
        t = swatches(t);
        t = slider(t, "Size", (c.size - .25f) / 1.75f, Math.round(c.size * 100) + "%", v -> c.size = (float) (.25 + v * 1.75), (.8f - .25f) / 1.75f);
        t = slider(t, "Distance", (c.distance - 3) / 13, Math.round(c.distance) + " blocks", v -> c.distance = (float) (3 + v * 13), 4 / 13f);
        t = slider(t, "Timing", (c.offsetMs + 2000) / 4000f, c.offsetMs == 0 ? "In sync" : Math.abs(c.offsetMs) + (c.offsetMs > 0 ? " ms early" : " ms late"), v -> c.offsetMs = (int) Math.round((v * 4000 - 2000) / 50) * 50, .5f);
        t = toggle(t, "Fill words as they're sung", "Karaoke style", c.wipe, () -> c.wipe ^= true);
        t = toggle(t, "Count me in", "Three dots before singing starts again", c.countdown, () -> c.countdown ^= true);
        t = toggle(t, "Song title intro", "Shows the title when a song starts", c.title, () -> c.title ^= true);
        return toggle(t, "See through blocks", "Words are never hidden by terrain", c.throughWalls, () -> c.throughWalls ^= true);
    }
    private void preview(float t) {
        Config c = Config.get;
        int i = c.sky.ordinal();
        float h = 78;
        if (Art.thumbs) u.image("strips", RX, t, RW, h, 0, i * Art.SH, Art.SW, Art.SH, 0xFFFFFFFF); else u.round(RX, t, RW, h, 10, 0xFF222A3D);
        String line = HudView.line();
        if (line.isEmpty() || line.length() > 34) line = "Your lyrics look like this";
        Words.Paint pt = World3D.paint(c.tint, 1);
        float cx = RX + RW / 2, cy = t + h / 2, size = 22;
        int top = 0xFF000000 | pt.at(.5f, true), low = 0xFF000000 | pt.at(.5f, false);
        switch (c.effect) {
            case SOLID -> { u.lyric(line, c.face, cx + 1.5f, cy + 3, size, 1, 0x80000000); for (int l = 7; l >= 1; l--) u.lyric(line, c.face, cx + l * .22f, cy + l * .42f, size, 0, 0xFF000000 | World3D.mix(low, 0x0A0B14, .5f + l * .05f)); shade(line, c.face, cx, cy, size, 0, top, low); }
            case NEON -> { u.lyric(line, c.face, cx, cy, size, 1, low); u.lyric(line, c.face, cx, cy, size, 1, low); u.lyric(line, c.face, cx, cy, size, 2, low); u.lyric(line, c.face, cx, cy, size, 0, 0xFF000000 | World3D.mix(top, 0xFFFFFF, .72f)); }
            case SOFT -> { u.lyric(line, c.face, cx + .6f, cy + 1.6f, size, 1, 0xB0000000); shade(line, c.face, cx, cy, size, 0, top, low); }
            case OUTLINE -> { u.lyric(line, c.face, cx, cy + 1, size, 1, 0x90000000); shade(line, c.face, cx, cy, size, 2, top, low); }
            case STICKER -> { u.lyric(line, c.face, cx + 1, cy + 2.4f, size, 1, 0xA0000000); u.lyric(line, c.face, cx, cy, size, 3, 0xFF10121F); shade(line, c.face, cx, cy, size, 0, top, low); }
        }
    }
    /** Top-to-bottom colour, drawn as thin strips. */
    private void shade(String line, Config.Face f, float cx, float cy, float size, int part, int top, int low) {
        int n = 8; float h = size * 1.1f, y = cy - h / 2;
        for (int i = 0; i < n; i++) {
            float a = i == 0 ? y - 20 : y + h * i / n, b = i == n - 1 ? y + h + 20 : y + h * (i + 1) / n;
            u.clip(RX, a, RW, b - a); u.lyric(line, f, cx, cy, size, part, 0xFF000000 | World3D.mix(top, low, (i + .5f) / n)); u.unclip();
        }
    }
    private float swatches(float t) {
        Config c = Config.get;
        Config.Tint[] all = Config.Tint.values();
        float gap = 6, w = (RW - gap * 3) / 4, first = t;
        for (Config.Tint v : all) {
            t = first + v.ordinal() / 4 * 32;
            float x = RX + v.ordinal() % 4 * (w + gap), hv = hover("tint" + v, x, t, w, 26), on = Ui.ease("tint" + v + "on", c.tint == v ? 1 : 0, 14);
            chip(x, t, w, 26, hv, on);
            float tw = u.width(v.label, 9, true) + 15, sx = x + (w - tw) / 2;
            if (v == Config.Tint.RAINBOW) for (int i = 0; i < 5; i++) u.round(sx + i * 1.4f, t + 8.5f, 4, 9, 2, 0xFF000000 | java.awt.Color.HSBtoRGB(i / 5f, .6f, 1));
            else u.round(sx, t + 8.5f, 9, 9, 4.5f, 0xFF000000 | World3D.color(v, 1));
            u.text(v.label, sx + 15, t + 13, 9, true, Ui.mix(DIM, TEXT, Math.max(hv, on)));
            hit("tint" + v, x, t, w, 26, () -> c.tint = v);
        }
        return t + 36;
    }

    private float hud(float t) {
        Config c = Config.get;
        t = label(t - 2, "Style");
        Config.Hud[] all = Config.Hud.values();
        float w = (RW - 8) / 2, h = 58;
        for (Config.Hud v : all) {
            int i = v.ordinal();
            float x = RX + i % 2 * (w + 8), y = t + i / 2 * (h + 8), hv = hover("hud" + v, x, y, w, h), on = Ui.ease("hud" + v + "on", c.hud == v ? 1 : 0, 14);
            chip(x, y, w, h, hv, on);
            float m = x + w / 2, k = y + 23;
            switch (v) { // tiny drawings of each widget
                case PILL -> { u.round(m - 44, k - 7, 88, 14, 7, 0xE6101420); HudView.dot(u, m - 41.5f, k - 5, 10, accent); u.round(m - 27, k - 1.7f, 36, 3.4f, 1.7f, TEXT); u.round(m + 13, k - 1.7f, 22, 3.4f, 1.7f, 0x66FFFFFF); }
                case CARD -> { u.round(m - 44, k - 14, 88, 28, 6, 0xE6101420); HudView.cover(u, m - 40, k - 10, 20, accent); u.round(m - 14, k - 8, 40, 3.4f, 1.7f, TEXT); u.round(m - 14, k - 1.5f, 28, 2.8f, 1.4f, 0x66FFFFFF); u.round(m - 14, k + 6, 50, 1.8f, .9f, 0x33FFFFFF); u.round(m - 14, k + 6, 24, 1.8f, .9f, accent); }
                case LYRIC -> { u.round(m - 62, k - 7, 124, 14, 7, 0xE6101420); HudView.dot(u, m - 59.5f, k - 5, 10, accent); u.round(m - 45, k - 1.7f, 98, 3.4f, 1.7f, 0x55FFFFFF); u.round(m - 45, k - 1.7f, 54, 3.4f, 1.7f, accent); }
                case OFF -> u.center("Nothing on screen", m, k, 8.5f, false, FAINT);
            }
            u.center(v.label, m, y + h - 10, 9, true, Ui.mix(DIM, TEXT, Math.max(hv, on)));
            hit("hud" + v, x, y, w, h, () -> c.hud = v);
        }
        t += 2 * (h + 8) + 4;
        t = label(t, "Position");
        u.round(RX, t, RW, 66, 10, TILE);
        float sx = RX + RW / 2 - 70, sy = t + 8;
        u.round(sx, sy, 140, 50, 6, 0x66080A12); u.ring(sx, sy, 140, 50, 6, .6f, LINE);
        for (int r = 0; r < 2; r++) for (Config.Side s : Config.Side.values()) {
            boolean bottom = r == 1, on = c.side == s && c.bottom == bottom;
            float x = sx + 8 + s.ordinal() * 43, y = sy + 8 + r * 24, e = Ui.ease("pos" + s + r, on ? 1 : 0, 14), hv = hover("pos" + s + r, x, y, 38, 10);
            u.round(x, y, 38, 10, 5, Ui.mix(Ui.mix(0x33FFFFFF, 0x77FFFFFF, hv), accent, e));
            hit("pos" + s + r, x - 2, y - 5, 42, 20, () -> { c.side = s; c.bottom = bottom; });
        }
        t += 74;
        t = slider(t, "Size", (c.hudScale - .6f) / 1.2f, Math.round(c.hudScale * 100) + "%", v -> c.hudScale = (float) (.6 + Math.round(v * 24) / 20.0), .4f / 1.2f);
        t = toggle(t, "Frame rate", null, c.pillFps, () -> c.pillFps ^= true);
        t = toggle(t, "Ping", null, c.pillPing, () -> c.pillPing ^= true);
        return toggle(t, "Pop-ups", "Small message when you skip or pause", c.toasts, () -> c.toasts ^= true);
    }

    private float help(float t) {
        t = label(t - 2, "Keys");
        String[][] keys = {{"K", "Open this menu"}, {"[", "Previous song"}, {"]", "Next song"}, {"\\", "Play or pause"}};
        for (String[] k : keys) {
            u.round(RX, t, RW, 26, 8, TILE);
            u.round(RX + 8, t + 5, 18, 17, 5, 0x66080A12); u.round(RX + 8, t + 4, 18, 16, 5, 0xFF39435C);
            u.center(k[0], RX + 17, t + 12, 9.5f, true, TEXT);
            u.text(k[1], RX + 36, t + 13, 10, false, TEXT);
            t += 31;
        }
        u.text("You can change these in Options > Controls.", RX + 2, t + 6, 9, false, FAINT);
        t = label(t + 18, "How it works");
        for (String s : new String[]{"EchoSky reads the current song from Windows' media controls, so Spotify, browsers and most players work.",
                "Song and artist names are sent to lrclib.net to find synced lyrics. Nothing else leaves your PC.",
                "Words too early or late? Nudge Timing on the Lyrics tab."}) {
            List<String> rows = wrap(s, 9.5f, RW - 24, 4);
            float h = rows.size() * 13 + 13;
            u.round(RX, t, RW, h, 8, TILE);
            for (int i = 0; i < rows.size(); i++) u.text(rows.get(i), RX + 12, t + 13 + i * 13, 9.5f, false, DIM);
            t += h + 6;
        }
        u.center("EchoSky " + EchoSky.VERSION, RX + RW / 2, t + 8, 8.5f, false, FAINT);
        return t + 18;
    }

    // ---- pieces ----
    private float label(float t, String s) { u.text(s, RX + 2, t + 7, 10, true, TEXT); return t + 18; }
    private void chip(float x, float y, float w, float h, float hv, float on) {
        u.round(x, y, w, h, 8, Ui.mix(Ui.a(0xFFFFFF, .12f + .07f * hv), Ui.a(accent, .30f), on));
        if (on > 0) u.ring(x, y, w, h, 8, 1.2f, Ui.a(accent, on));
    }
    private <T extends Enum<T>> float chips(float t, String id, T[] all, T now, Consumer<T> set, Function<T, String> label, Function<T, String> icon, Function<T, Config.Face> face, float h) {
        int per = all.length > 5 ? 4 : all.length;
        float gap = 6, w = (RW - gap * (per - 1)) / per, first = t;
        for (T v : all) {
            t = first + v.ordinal() / per * (h + 6);
            float x = RX + v.ordinal() % per * (w + gap), hv = hover(id + v, x, t, w, h), on = Ui.ease(id + v + "on", v == now ? 1 : 0, 14);
            chip(x, t, w, h, hv, on);
            int col = Ui.mix(DIM, TEXT, Math.max(hv, on));
            if (icon != null) { u.icon(icon.apply(v), x + w / 2, t + 14, 17, Ui.mix(col, accent, on)); u.center(label.apply(v), x + w / 2, t + h - 10, 9, true, col); }
            else if (face != null) u.lyric(label.apply(v), face.apply(v), x + w / 2, t + h / 2, 11, 0, col);
            else u.center(label.apply(v), x + w / 2, t + h / 2, 9.5f, true, col);
            hit(id + v, x, t, w, h, () -> set.accept(v));
        }
        return t + h + 10;
    }
    private float toggle(float t, String name, String hint, boolean on, Runnable r) {
        float h = hint == null ? 28 : 36, hv = hover("tg" + name, RX, t, RW, h), e = Ui.ease("tg" + name + "on", on ? 1 : 0, 16);
        u.round(RX, t, RW, h, 9, Ui.a(0xFFFFFF, .12f + .05f * hv));
        if (hint == null) u.text(name, RX + 12, t + h / 2, 10, true, TEXT);
        else { u.text(name, RX + 12, t + 13, 10, true, TEXT); u.text(hint, RX + 12, t + 25, 8.5f, false, DIM); }
        float x = RX + RW - 42, y = t + h / 2 - 8;
        u.round(x, y, 30, 16, 8, Ui.mix(0x40FFFFFF, accent, e));
        u.round(x + 2.5f + 14 * e, y + 2.5f, 11, 11, 5.5f, Ui.mix(TEXT, 0xFF10131C, e * .9f));
        hit("tg" + name, RX, t, RW, h, r);
        return t + h + 6;
    }
    private float slider(float t, String name, float v, String value, DoubleConsumer set, float def) {
        float h = 28, hv = hover("sl" + name, RX, t, RW, h), x = RX + 88, w = 158;
        boolean mine = held != null && held.id.equals("sl" + name);
        v = Math.max(0, Math.min(1, v));
        float p = mine ? v : Ui.ease("sl" + name + "v", v, 20), k = Ui.ease("sl" + name + "k", mine ? 1.25f : 1, 18) * (4.5f + hv);
        if (mine) Ui.snap("sl" + name + "v", v);
        u.round(RX, t, RW, h, 9, Ui.a(0xFFFFFF, .12f + .05f * hv));
        u.text(name, RX + 12, t + h / 2, 10, true, TEXT);
        u.round(x, t + h / 2 - 2, w, 4, 2, 0x38FFFFFF);
        u.round(x, t + h / 2 - 2, Math.max(4, w * p), 4, 2, accent);
        u.round(x + w * p - k, t + h / 2 - k, k * 2, k * 2, k, 0xFFFFFFFF);
        boolean moved = Math.abs(v - def) > .012f;
        u.right(value, RX + RW - (moved ? 26 : 12), t + h / 2, 9, false, DIM);
        next.add(new Hit("sl" + name, x - 8, t, w + 16, h, d -> set.accept(Math.max(0, Math.min(1, (d - x) / w))), true));
        if (moved) { float rh = hover("rs" + name, RX + RW - 22, t + 4, 18, 20); u.icon("reset", RX + RW - 13, t + h / 2, 11, Ui.mix(FAINT, TEXT, rh)); hit("rs" + name, RX + RW - 22, t + 4, 18, 20, () -> set.accept(def)); }
        return t + h + 6;
    }
    private List<String> wrap(String s, float size, float max, int lines) {
        List<String> out = new ArrayList<>(); String cur = "";
        for (String w : s.split(" ")) {
            String n = cur.isEmpty() ? w : cur + " " + w;
            if (!cur.isEmpty() && u.width(n, size, false) > max) { out.add(cur); cur = w; } else cur = n;
        }
        if (!cur.isEmpty()) out.add(cur);
        if (out.size() > lines) { String rest = String.join(" ", out.subList(lines - 1, out.size())); out = new ArrayList<>(out.subList(0, lines - 1)); out.add(rest); }
        out.replaceAll(l -> u.cut(l, size, true, max));
        return out;
    }
    private float hover(String id, float x, float y, float w, float h) {
        boolean in = held == null && inView && mx >= x && mx < x + w && my >= y && my < y + h;
        return Ui.ease("h" + id, in ? 1 : 0, 16);
    }
    /** Hits are stored in window space, so they stay correct while a page is scrolled. */
    private void hit(String id, float x, float y, float w, float h, Runnable r) { next.add(new Hit(id, x, y, w, h, d -> r.run(), false)); }

    // ---- input, mouse in design units ----
    private float lastOx, lastOy;
    void origin(float sw, float sh) { lastOx = (sw - W) / 2; lastOy = (sh - H) / 2; }
    private static boolean fixed(Hit h) { return h.id.startsWith("tr") || h.id.startsWith("tab"); }
    boolean press(float px, float py) {
        float x = px - lastOx, y = py - lastOy;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            boolean page = !fixed(h);
            if (page && (y < TOP - 4 || y > TOP + VIEW + 4)) continue;
            if (!h.in(x, page ? y + scroll[tab.ordinal()] : y)) continue;
            if (h.drag) held = h;
            h.act.accept(x);
            return true;
        }
        return x >= 0 && y >= 0 && x < W && y < H;
    }
    boolean drag(float px) { if (held == null) return false; held.act.accept(px - lastOx); return true; }
    void release() { held = null; }
    void wheel(double d) { scroll[tab.ordinal()] = Math.max(0, Math.min(Math.max(0, contentH - VIEW), scroll[tab.ordinal()] - (float) d * 34)); }
}
