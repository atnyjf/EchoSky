package echosky;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.*;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

/** Places lyric lines in the world and draws them as layered, lit-up 3D text. */
public class World3D {
    private static final int FULL_BRIGHT = 0xF000F0;
    private static class Item {
        final String text; final boolean title; final long start, end; final int n;
        Vec3 pos; float tilt, roll, yaw; long dying;
        final long born = System.nanoTime();
        Item(String t, boolean title, long s, long e, int n) { text = t; this.title = title; start = s; end = e; this.n = n; }
    }
    private static final List<Item> items = new ArrayList<>();
    private static Media.Track lastTrack;
    private static List<Lyrics.Line> lastLines = List.of();
    private static int lastIndex = -1, counter;
    private static Config.Layout lastLayout;
    private static float wallYaw; private static Vec3 wallPos;
    private static int dots = -1;
    private static boolean broken;
    /** True only while we hand see-through text to the game. */
    public static boolean submittingSeeThrough;

    static void clear() { items.clear(); lastIndex = -1; lastTrack = null; wallPos = null; }
    static void fail(Throwable t) { broken = true; EchoSky.LOG.error("3D lyrics turned off after an error", t); }

    static long lyricTime() { return Media.position() + Config.get.offsetMs; }

    static void tick(Minecraft mc) {
        Config c = Config.get;
        if (mc.player == null || mc.level == null) { clear(); return; }
        Media.Track t = Media.track;
        List<Lyrics.Line> lines = Lyrics.lines;
        long now = System.nanoTime();
        if (t == null) { // player closed: let the words fade and wait for the next song
            killAll(now); lastTrack = null; lastIndex = -1; dots = -1;
            items.removeIf(i -> now - i.dying > 700_000_000L);
            return;
        }
        if (!Objects.equals(key(t), key(lastTrack))) {
            killAll(now); lastIndex = -1; lastTrack = t;
            if (c.title) add(mc, new Item("\u0001" + Lyrics.cleanTitle(t.title()) + "\u0002" + Lyrics.cleanArtist(t.artist()), true, 0, 0, 0));
        }
        if (lines != lastLines || c.layout != lastLayout) { lastLines = lines; lastLayout = c.layout; lastIndex = -1; for (Item i : items) if (!i.title) kill(i, now); }
        for (Item i : items) if (i.title && now - i.born > 4_200_000_000L) kill(i, now);
        items.removeIf(i -> i.dying != 0 && now - i.dying > 700_000_000L);
        if (!c.lyrics) { for (Item i : items) if (!i.title) kill(i, now); lastIndex = -1; return; }
        if (lines.isEmpty()) return;
        int idx = Lyrics.indexAt(lines, lyricTime());
        if (idx != lastIndex) {
            lastIndex = idx;
            for (Item i : items) if (!i.title) kill(i, now);
            if (idx >= 0 && !lines.get(idx).text().isEmpty()) {
                for (Item i : items) kill(i, now);
                long s = lines.get(idx).ms(), e = idx + 1 < lines.size() ? lines.get(idx + 1).ms() : s + 5000;
                add(mc, new Item(lines.get(idx).text(), false, s, Math.min(e, s + 9000), ++counter));
            }
            dots = -1;
        }
        // Three dots count you in when a long instrumental part is about to end.
        if (c.countdown && Media.playing && idx + 1 < lines.size() && (idx < 0 || lines.get(idx).text().isEmpty()) && dots != idx + 1) {
            long next = lines.get(idx + 1).ms(), since = idx < 0 ? 0 : lines.get(idx).ms();
            if (next - since > 5000 && next - lyricTime() < 3200 && next > lyricTime()) {
                dots = idx + 1;
                for (Item i : items) kill(i, now);
                add(mc, new Item("\u25CF \u25CF \u25CF", false, next - 3200, next, ++counter));
            }
        }
        // Draw the next lines ahead of time so they appear exactly on the beat.
        for (int i = Math.max(0, idx + 1); i < Math.min(lines.size(), idx + 3); i++)
            if (!lines.get(i).text().isEmpty()) TextTex.get(lines.get(i).text(), c.face);
    }
    private static String key(Media.Track t) { return t == null ? null : t.title() + "|" + t.artist(); }
    private static void kill(Item i, long now) { if (i.dying == 0) i.dying = now; }
    private static void killAll(long now) { for (Item i : items) kill(i, now); }

    private static Vec3 dir(float yaw) { double r = Math.toRadians(yaw); return new Vec3(-Math.sin(r), 0, Math.cos(r)); }

    private static void add(Minecraft mc, Item i) {
        TextTex.get(i.text, Config.get.face);
        float yaw = mc.player.getYRot();
        Vec3 eye = mc.player.getEyePosition();
        float d = Config.get.distance;
        if (i.title) i.pos = eye.add(dir(yaw).scale(d)).add(0, .5, 0);
        else {
            int side = i.n % 2 == 0 ? 1 : -1;
            double r = Math.abs(Math.sin(i.n * 12.9898) * 43758.5453 % 1), q = Math.abs(Math.sin(i.n * 78.233) * 12543.123 % 1);
            i.pos = eye.add(dir(yaw + side * (float) (5 + r * 13)).scale(d)).add(0, .35 + q * 1.5, 0);
            i.tilt = side * (float) (10 + q * 16);
            i.roll = side * (float) (r * 9 - 2);
        }
        i.yaw = yaw;
        while (items.size() >= 6) items.remove(0); // safety net: never more than a few lines at once
        items.add(i);
    }

    public static void submit(SubmitNodeCollector out, CameraRenderState cam) {
        if (broken || items.isEmpty()) return;
        Config c = Config.get;
        for (Item i : List.copyOf(items)) {
            TextTex.Slot slot = TextTex.get(i.text, c.face);
            if (!slot.ready()) continue;
            float age = (System.nanoTime() - i.born) / 1e9f, dead = i.dying == 0 ? 0 : (System.nanoTime() - i.dying) / 1e9f;
            float fade = Math.max(0, 1 - dead / .6f), alpha = fade * fade;
            if (alpha < .03f) continue;
            float size = .74f * c.size * (c.distance / 7f);
            float yaw, tilt = i.tilt, roll = i.roll;
            Vec3 pos;
            Config.Layout layout = i.title ? Config.Layout.FLOAT : c.layout;
            Vec3 fwd = dir(cam.yRot);
            switch (layout) {
                case FRONT -> {
                    double p = Math.toRadians(cam.xRot);
                    Vec3 look = new Vec3(fwd.x * Math.cos(p), -Math.sin(p), fwd.z * Math.cos(p));
                    pos = cam.pos.add(look.scale(c.distance)).add(0, c.distance * .17, 0);
                    tilt = 0; roll = 0;
                }
                case WALL -> {
                    if (wallPos == null || wallPos.distanceTo(cam.pos) > 10 || Math.abs(wrap(cam.yRot - wallYaw)) > 65) { wallPos = cam.pos; wallYaw = cam.yRot; }
                    pos = wallPos.add(dir(wallYaw).scale(c.distance + 1)).add(0, 1.1, 0);
                    tilt = 0; roll = 0;
                }
                case SKY -> {
                    pos = cam.pos.add(dir(i.yaw + (i.n % 3 - 1) * 7).scale(46)).add(0, 21, 0);
                    size = 6.5f * c.size; tilt *= .4f; roll *= .6f;
                }
                default -> {
                    double dist = i.pos.distanceTo(cam.pos);
                    // If you sprint or fly away, the line comes along instead of being left behind.
                    if (dist > c.distance * 2.2) i.pos = cam.pos.add(i.pos.subtract(cam.pos).scale(c.distance * 2.2 / dist));
                    if (dist < 1.5) alpha *= (float) Math.max(0, (dist - .4) / 1.1);
                    pos = i.pos;
                }
            }
            Vec3 rel = pos.subtract(cam.pos);
            yaw = (float) Math.toDegrees(Math.atan2(-rel.x, rel.z)) + tilt;
            float bob = (float) Math.sin(age * 1.6 + i.n) * .05f * size;
            float flat = (float) Math.sqrt(rel.x * rel.x + rel.z * rel.z);
            float pitch = (float) Math.toDegrees(Math.atan2(rel.y, flat)) * .7f;
            float prog = i.title || !c.wipe ? 1 : (float) Math.max(0, Math.min(1, (lyricTime() - i.start) / Math.max(400.0, (i.end - i.start) * .85)));
            PoseStack ps = new PoseStack();
            ps.translate(rel.x, rel.y + bob + dead * .6f * size, rel.z);
            ps.rotateDegrees(Axis.YP, 180 - yaw);
            ps.rotateDegrees(Axis.XP, pitch);
            ps.rotateDegrees(Axis.ZP, roll);
            float s = size * (1 - dead * .12f);
            ps.scale(s, s, s);
            draw(out, ps, slot, alpha, prog, age, i.title ? 0 : (i.end - i.start) * .00085f, c.wipe && !i.title, paint(c.tint, i.n), c.effect);
            if (layout == Config.Layout.WALL && i.dying == 0) neighbours(out, ps, alpha);
        }
    }

    private static void neighbours(SubmitNodeCollector out, PoseStack ps, float alpha) {
        for (int d = -1; d <= 1; d += 2) {
            int j = lastIndex + d;
            if (j < 0 || j >= lastLines.size() || lastLines.get(j).text().isEmpty()) continue;
            TextTex.Slot s = TextTex.get(lastLines.get(j).text(), Config.get.face);
            if (!s.ready()) continue;
            ps.pushPose();
            ps.translate(0f, -d * 1.75f, -.15f);
            ps.scale(.58f, .58f, .58f);
            draw(out, ps, s, alpha * .5f, 1, 9, 0, false, two(0xFFFFFF, 0xD5DCEF), Config.Effect.SOFT);
            ps.popPose();
        }
    }

    static int color(Config c, int n) { return color(c.tint, n); }
    static int color(Config.Tint tint, int n) { Words.Paint p = paint(tint, n); return mix(p.at(.5f, true), p.at(.5f, false), .5f); }
    static Words.Paint paint(Config.Tint tint, int n) {
        return switch (tint) {
            case WHITE -> two(0xFFFFFF, 0xC6D4F5);
            case SKY -> { int c = Skies.active() ? bright(Skies.accent()) : 0xFFD9A0; yield two(mix(c, 0xFFFFFF, .72f), mix(c, 0xFFFFFF, .18f)); }
            case ALBUM -> { Skies.Palette p = Skies.album; int c = p == null ? 0xC6D4F5 : bright(p.rgb(3)); yield two(mix(c, 0xFFFFFF, .7f), mix(c, 0xFFFFFF, .12f)); }
            case RAINBOW -> new Words.Paint(0, 0, true, (System.nanoTime() / 1_000_000 % 9000) / 9000f + n * .13f);
            case GOLD -> two(0xFFF6CF, 0xF2A51E);
            case SUNSET -> two(0xFFD28A, 0xFF5470);
            case CANDY -> two(0xFFC2EE, 0x9379FF);
            case ICE -> two(0xF0FDFF, 0x4FC3FF);
        };
    }
    private static Words.Paint two(int a, int b) { return new Words.Paint(a, b, false, 0); }
    /** Keeps the hue but makes sure dark covers still give readable words. */
    private static int bright(int c) {
        float[] h = java.awt.Color.RGBtoHSB(c >> 16 & 255, c >> 8 & 255, c & 255, null);
        return java.awt.Color.HSBtoRGB(h[0], Math.min(h[1], .75f), Math.max(h[2], .95f)) & 0xFFFFFF;
    }
    static int mix(int a, int b, float t) {
        int r = 0;
        for (int s = 16; s >= 0; s -= 8) r |= (int) ((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
        return r;
    }

    private static void draw(SubmitNodeCollector out, PoseStack ps, TextTex.Slot slot, float alpha, float prog, float age, float dur, boolean wipe, Words.Paint paint, Config.Effect fx) {
        boolean through = Config.get.throughWalls;
        RenderType type = through ? RenderTypes.textSeeThrough(slot.id) : RenderTypes.text(slot.id);
        List<TextTex.Row> rows = slot.rows;
        submittingSeeThrough = through;
        try {
            out.submitCustomGeometry(ps, type, (pose, vc) -> Words.build(
                    (x, y, z, u, v, c) -> vc.addVertex(pose, x, y, z).setUv(u, v).setLight(FULL_BRIGHT).setColor(c),
                    rows, fx, paint, alpha, prog, age, dur, wipe));
        } finally { submittingSeeThrough = false; }
    }
    private static float wrap(float a) { a %= 360; return a > 180 ? a - 360 : a < -180 ? a + 360 : a; }
}
