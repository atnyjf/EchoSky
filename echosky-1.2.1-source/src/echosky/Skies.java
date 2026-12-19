package echosky;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.*;
import java.awt.image.BufferedImage;
import java.util.*;
import org.joml.*;
import java.lang.Math;

/** Custom sky domes. Every sky is a palette, so any two can melt into each other. */
public class Skies {
    public enum Preset {
        VANILLA("Vanilla", "Normal Minecraft sky", null),
        ALBUM("Album Sky", "Takes its colors from the song's cover", new Palette(0x141432, 0x3b2a6b, 0xb65f8d, 0x7d5cff, 0xff7eb6, .55f, 0, .6f, 0)),
        SUNSET("Amber Sunset", "Warm orange haze", new Palette(0xb8663c, 0xd98a52, 0xf6b877, 0xffd29a, 0xe07a4a, .45f, 0, 0, 1)),
        GALAXY("Violet Galaxy", "Deep purple nebula and stars", new Palette(0x07051a, 0x1b0b3d, 0x3a1560, 0xb44bd6, 0x3d52e0, 1f, 0, 1.3f, 0)),
        AURORA("Aurora", "Green and teal curtains", new Palette(0x030a1c, 0x07203a, 0x0e3b4c, 0x2cf5a4, 0x3fb8ff, .12f, 1f, 1f, 0)),
        CANDY("Cotton Candy", "Pink and baby blue clouds", new Palette(0x7fb6f5, 0xb7b4f0, 0xffc3de, 0xff9dcb, 0xe8f3ff, .75f, 0, 0, 1)),
        OCEAN("Deep Ocean", "Cool blue glow", new Palette(0x04122e, 0x0a3566, 0x2a86b8, 0x3fe0e8, 0x2459d8, .5f, 0, .5f, 0)),
        CRIMSON("Crimson Night", "Dark red embers", new Palette(0x12040a, 0x3b0a16, 0x8c1f25, 0xff5a3c, 0xa0123c, .7f, 0, .8f, 0)),
        MINT("Mint Dawn", "Soft green morning", new Palette(0x4fa7a0, 0x8fd3b6, 0xf4efc2, 0xffffff, 0xb9f2d8, .4f, 0, 0, 1));
        public final String label, hint;
        public final Palette palette;
        Preset(String l, String h, Palette p) { label = l; hint = h; palette = p; }
    }

    /** v: zenith, middle, horizon, nebula A, nebula B (rgb each), then nebula, aurora, stars, sun amounts. */
    public static final class Palette {
        final float[] v = new float[19];
        Palette() {}
        Palette(int zen, int mid, int hor, int a, int b, float neb, float aur, float stars, float sun) {
            int[] c = {zen, mid, hor, a, b};
            for (int i = 0; i < 5; i++) { v[i * 3] = (c[i] >> 16 & 255) / 255f; v[i * 3 + 1] = (c[i] >> 8 & 255) / 255f; v[i * 3 + 2] = (c[i] & 255) / 255f; }
            v[15] = neb; v[16] = aur; v[17] = stars; v[18] = sun;
        }
        public int rgb(int i) { return 0xFF000000 | b(v[i * 3]) << 16 | b(v[i * 3 + 1]) << 8 | b(v[i * 3 + 2]); }
    }

    private static final int AZ = 128, EL = 56;
    private static final Palette now = new Palette();
    private static boolean started, broken;
    private static float time;
    private static long lastBuild;
    public static volatile Palette album;

    private static GpuBuffer buffer;
    private static int indexCount;

    public static boolean active() { return !broken && Config.get.sky.palette != null; }
    static Palette target() {
        Palette a = album;
        return Config.get.sky == Preset.ALBUM && a != null ? a : Config.get.sky.palette;
    }
    public static int accent() { return now.rgb(3); }
    public static Palette current() { return now; }
    static void fail(Throwable t) { broken = true; EchoSky.LOG.error("Custom sky turned off after an error", t); }

    static void tick() {
        Palette t = target();
        if (t == null) return;
        for (int i = 0; i < now.v.length; i++) now.v[i] = started ? now.v[i] + (t.v[i] - now.v[i]) * .07f : t.v[i];
        started = true;
        time += .05f * Config.get.skySpeed;
    }

    /** Runs before the sky pass opens, which is when buffers may be written. */
    public static void prepare() {
        if (!active() || !started) return;
        long n = System.nanoTime();
        if (buffer != null && n - lastBuild < 90_000_000L) return;
        lastBuild = n;
        int quads = AZ * EL;
        int[] col = colors();
        try (ByteBufferBuilder bb = ByteBufferBuilder.exactlySized(DefaultVertexFormat.POSITION_COLOR.getVertexSize() * quads * 4)) {
            BufferBuilder b = new BufferBuilder(bb, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int e = 0; e < EL; e++) for (int a = 0; a < AZ; a++) {
                vert(b, col, a, e); vert(b, col, a + 1, e); vert(b, col, a + 1, e + 1); vert(b, col, a, e + 1);
            }
            try (MeshData mesh = b.buildOrThrow()) {
                indexCount = mesh.drawState().indexCount();
                if (buffer == null) buffer = RenderSystem.getDevice().createBuffer(() -> "EchoSky dome", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, mesh.vertexBuffer());
                else RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), mesh.vertexBuffer());
            }
        }
    }

    public static boolean drawDome(RenderPass pass, RenderSystem.AutoStorageIndexBuffer quads) {
        if (buffer == null) return false;
        GpuBuffer idx = quads.getBuffer(indexCount);
        var transform = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(RenderSystem.getModelViewStack()), new Vector4f(1, 1, 1, 1));
        Platform.domePipeline(pass);
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DynamicTransforms", transform);
        pass.setVertexBuffer(0, buffer.slice());
        pass.setIndexBuffer(idx, quads.type());
        pass.drawIndexed(indexCount, 1, 0, 0, 0);
        return true;
    }
    public static float stars() { return Math.min(1, now.v[17] * Config.get.starAmount); }
    public static float sun() { return now.v[18]; }
    public static float time() { return time; }

    private static double elev(int e) {
        double t = e / (double) EL * 2 - 1; // more rings near the horizon, where gradients are steep
        return Math.signum(t) * Math.pow(Math.abs(t), 1.35) * Math.PI / 2;
    }
    private static void vert(BufferBuilder b, int[] col, int a, int e) {
        double el = elev(e), az = (a % AZ) * Math.PI * 2 / AZ, c = Math.cos(el) * 100;
        b.addVertex((float) (Math.cos(az) * c), (float) (Math.sin(el) * 100), (float) (Math.sin(az) * c)).setColor(col[e * AZ + a % AZ]);
    }

    private static int[] colors() {
        int[] out = new int[AZ * (EL + 1)];
        for (int e = 0; e <= EL; e++) {
            double el = elev(e);
            float y = (float) Math.sin(el), r = (float) Math.cos(el);
            for (int a = 0; a < AZ; a++) {
                double az = a * Math.PI * 2 / AZ;
                out[e * AZ + a] = shade(now.v, time, (float) Math.cos(az) * r, y, (float) Math.sin(az) * r);
            }
        }
        return out;
    }
    /** Sky color in one direction (a unit vector). */
    static int shade(float[] v, float time, float x, float y, float zz) {
        float up = Math.max(0, y), m = smooth(0, .34f, up), z = smooth(.25f, .95f, up), d = time * .012f;
        float warp = fbm(x * 1.6f + 7 + d, y * 1.6f, zz * 1.6f - d);
        float n1 = fbm(x * 2.2f + warp * 1.5f, y * 2.6f + d, zz * 2.2f + 3);
        float n2 = fbm(x * 2.6f - 11, y * 2.4f - d, zz * 2.6f + warp * 1.7f);
        float above = smooth(-.12f, .2f, y);
        float na = smooth(.47f, .8f, n1) * v[15] * above, nb = smooth(.48f, .8f, n2) * v[15] * .85f * above;
        float au = 0;
        if (v[16] > .01f) {
            float r = (float) Math.sqrt(x * x + zz * zz) + 1e-5f, cx = x / r, cz = zz / r;
            float wave = fbm(cx * 2.2f + 5, time * .02f, cz * 2.2f), low = .06f + wave * .34f;
            float ribbon = smooth(.3f, .72f, fbm(cx * 3.2f, time * .035f, cz * 3.2f)) * (.6f + .4f * noise(cx * 16, time * .12f, cz * 16));
            au = ribbon * smooth(low - .1f, low + .05f, y) * (1 - smooth(low + .04f, low + .55f, y)) * v[16] * 1.5f;
        }
        int rgb = 0xFF;
        for (int c = 0; c < 3; c++) {
            float base = v[6 + c] + (v[3 + c] - v[6 + c]) * m;
            base += (v[c] - base) * z;
            base *= y < 0 ? 1 + y * .35f : 1;
            base += (v[9 + c] - base) * Math.min(1, na * .8f);
            base += (v[12 + c] - base) * Math.min(1, nb * .65f);
            float curtain = v[9 + c] + (v[12 + c] - v[9 + c]) * smooth(.15f, .6f, y);
            base += curtain * au * .8f;
            rgb = rgb << 8 | b(base);
        }
        return rgb;
    }
    private static final Palette PLAIN = new Palette(0x5f93f0, 0x86b3ff, 0xc4dcff, 0xffffff, 0xeaf3ff, .55f, 0, 0, 1);
    /** A small picture of a sky with a blocky skyline, for the menu. */
    static BufferedImage thumb(Palette p, int w, int h, int seed, float turn) {
        float[] v = (p == null ? PLAIN : p).v;
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        java.util.Random rnd = new java.util.Random(seed);
        int hor = (int) (h * .86f);
        double k = 1.15 / w * 2;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double dx = (x - w / 2.0) * k, dy = (hor - y) * k * .95 + .01, n = 1 / Math.sqrt(dx * dx + dy * dy + 1);
            double c = Math.cos(turn), q = Math.sin(turn);
            im.setRGB(x, y, shade(v, seed * 9.7f, (float) ((dx * c - q) * n), (float) (dy * n), (float) ((dx * q + c) * n)));
        }
        for (int i = 0; i < v[17] * w * h / 520; i++) {
            int x = rnd.nextInt(w), y = rnd.nextInt((int) (h * .7f)), a = 70 + rnd.nextInt(170);
            im.setRGB(x, y, 0xFF000000 | World3D.mix(im.getRGB(x, y) & 0xFFFFFF, 0xFFFFFF, a / 255f));
        }
        for (int layer = 0; layer < 2; layer++) {
            int far = World3D.mix(((Palette) (p == null ? PLAIN : p)).rgb(2) & 0xFFFFFF, 0x0A0E14, layer == 0 ? .62f : .86f);
            int cell = Math.max(3, w / 34), top = h - (int) (h * (layer == 0 ? .2f : .1f));
            for (int x = 0; x < w; x += cell) {
                top += (rnd.nextInt(3) - 1) * cell / 2;
                top = Math.max(h - (int) (h * (layer == 0 ? .28f : .16f)), Math.min(h - (int) (h * (layer == 0 ? .13f : .05f)), top));
                for (int i = x; i < Math.min(w, x + cell); i++) for (int j = top; j < h; j++) im.setRGB(i, j, 0xFF000000 | far);
            }
        }
        return im;
    }
    /** Clouds take on a bright version of the sky's own light. */
    public static int cloud(int argb) {
        if (!active() || !Config.get.clouds) return argb;
        int rgb = argb & 0xFFFFFF, lum = Math.max(rgb >> 16 & 255, Math.max(rgb >> 8 & 255, rgb & 255));
        int tint = World3D.mix(now.rgb(2) & 0xFFFFFF, now.rgb(4) & 0xFFFFFF, .35f);
        tint = World3D.mix(tint, 0xFFFFFF, .12f + .25f * lum / 255f);
        return argb & 0xFF000000 | World3D.mix(rgb, tint, .72f);
    }
    private static int b(float f) { return (int) (Math.max(0, Math.min(1, f)) * 255 + .5f); }
    private static float smooth(float a, float b, float x) { float t = Math.max(0, Math.min(1, (x - a) / (b - a))); return t * t * (3 - 2 * t); }
    private static float hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 2147483647 * 31 + z * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }
    private static float noise(float x, float y, float z) {
        int X = (int) Math.floor(x), Y = (int) Math.floor(y), Z = (int) Math.floor(z);
        float u = x - X, v = y - Y, w = z - Z;
        u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v); w = w * w * (3 - 2 * w);
        float a = mix(mix(hash(X, Y, Z), hash(X + 1, Y, Z), u), mix(hash(X, Y + 1, Z), hash(X + 1, Y + 1, Z), u), v);
        float b = mix(mix(hash(X, Y, Z + 1), hash(X + 1, Y, Z + 1), u), mix(hash(X, Y + 1, Z + 1), hash(X + 1, Y + 1, Z + 1), u), v);
        return mix(a, b, w);
    }
    private static float mix(float a, float b, float t) { return a + (b - a) * t; }
    private static float fbm(float x, float y, float z) {
        return noise(x, y, z) * .53f + noise(x * 2.1f, y * 2.1f, z * 2.1f) * .27f + noise(x * 4.3f, y * 4.3f, z * 4.3f) * .2f;
    }

    /** Builds a sky from the most common vivid colors on a cover. */
    static Palette fromArt(BufferedImage im) {
        float[][] bins = new float[24][4];
        float lum = 0; int n = 0;
        int sx = Math.max(1, im.getWidth() / 64), sy = Math.max(1, im.getHeight() / 64);
        float[] hsb = new float[3];
        for (int y = 0; y < im.getHeight(); y += sy) for (int x = 0; x < im.getWidth(); x += sx) {
            int p = im.getRGB(x, y), r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
            java.awt.Color.RGBtoHSB(r, g, b, hsb);
            lum += hsb[2]; n++;
            float w = hsb[1] * hsb[2] + .004f;
            float[] k = bins[(int) (hsb[0] * 23.99f)];
            k[0] += r * w; k[1] += g * w; k[2] += b * w; k[3] += w;
        }
        lum /= Math.max(1, n);
        Integer[] order = new Integer[24];
        for (int i = 0; i < 24; i++) order[i] = i;
        Arrays.sort(order, (p, q) -> Float.compare(bins[q][3], bins[p][3]));
        int first = order[0], second = first;
        for (int i : order) {
            int d = Math.abs(i - first); d = Math.min(d, 24 - d);
            if (d >= 3 && bins[i][3] > bins[first][3] * .08f) { second = i; break; }
        }
        float[] A = hsb(bins[first]), B = hsb(bins[second]);
        boolean gray = bins[first][3] / Math.max(1, n) < .02f;
        float sat = gray ? .12f : 1;
        boolean bright = lum > .62f;
        return new Palette(
                hue(A, .75f * sat, bright ? .62f : .13f), hue(A, .65f * sat, bright ? .8f : .32f), hue(B, .55f * sat, bright ? .97f : .68f),
                hue(B, .65f * sat, .98f), hue(A, .7f * sat, .9f), .75f, 0, bright ? 0 : 1, bright ? 1 : 0);
    }
    private static float[] hsb(float[] k) { float w = Math.max(.0001f, k[3]); return java.awt.Color.RGBtoHSB((int) (k[0] / w), (int) (k[1] / w), (int) (k[2] / w), null); }
    private static int hue(float[] c, float s, float v) { return java.awt.Color.HSBtoRGB(c[0], Math.min(1, s * (.55f + c[1] * .6f)), v); }
}
