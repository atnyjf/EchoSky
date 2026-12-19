package echosky;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.*;
import java.awt.*;
import java.awt.font.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.*;
import java.text.Bidi;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** Draws smooth text into a small fixed pool of textures. Four copies: shaded letters, soft glow, thin outline, thick outline. */
public class TextTex {
    static final int W = 1536, H = 384, ROW = 128, PARTS = 4, MIPS = 4;
    public record Row(float u0, float u1, float v0, float v1, float width, float[] cuts) {}
    /** mips holds the picture plus smaller copies, so far away words stay smooth instead of flickering. */
    record Image(List<Row> rows, ByteBuffer[] mips) { void close() { if (SPARE.size() < 3) SPARE.add(mips); } }
    private static final Queue<ByteBuffer[]> SPARE = new ConcurrentLinkedQueue<>();

    static class Slot {
        final Identifier id;
        GpuTexture tex;
        String key;
        volatile Image pending;
        volatile boolean failed;
        List<Row> rows;
        long used;
        Slot(int i) { id = Identifier.fromNamespaceAndPath("echosky", "text/" + i); }
        boolean ready() { return rows != null; }
    }
    private static final Slot[] SLOTS = new Slot[8];
    static { for (int i = 0; i < SLOTS.length; i++) SLOTS[i] = new Slot(i); }
    private static long clock;
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "EchoSky-Text"); t.setDaemon(true); return t; });

    /** Render thread only. Returns the slot for this text, starting to draw it if needed. */
    static Slot get(String text, Config.Face face) {
        String key = face + "|" + text;
        Slot oldest = SLOTS[0];
        for (Slot s : SLOTS) {
            if (key.equals(s.key)) { s.used = ++clock; return s; }
            if (s.used < oldest.used) oldest = s;
        }
        Slot s = oldest;
        s.key = key; s.used = ++clock; s.rows = null; s.failed = false;
        POOL.submit(() -> {
            try {
                Image im = draw(text, face);
                Minecraft.getInstance().execute(() -> {
                    if (!key.equals(s.key)) { im.close(); return; }
                    if (s.pending != null) s.pending.close();
                    s.pending = im;
                });
            } catch (Throwable t) { s.failed = true; EchoSky.LOG.warn("Could not draw text", t); }
        });
        return s;
    }

    /** Called once per client tick, when no render pass is open. */
    static void upload() {
        for (Slot s : SLOTS) {
            Image im = s.pending;
            if (im == null) continue;
            s.pending = null;
            try {
                if (s.tex == null) s.tex = Platform.texture(s.id, W, H * PARTS, MIPS);
                var enc = RenderSystem.getDevice().createCommandEncoder();
                for (int m = 0; m < MIPS; m++) enc.writeToTexture(s.tex, im.mips[m], m, 0, 0, 0, W >> m, H * PARTS >> m);
                s.rows = im.rows;
            } finally { im.close(); }
        }
    }

    private static final Map<Config.Face, Font> BUNDLED = new EnumMap<>(Config.Face.class);
    /** Our own fonts, so words look the same on every computer. */
    static synchronized Font font(Config.Face face, String text, float size) {
        Font f = BUNDLED.computeIfAbsent(face, k -> {
            String n = k.name().toLowerCase(Locale.ROOT) + ".ttf";
            try (var in = TextTex.class.getResourceAsStream("/echosky/fonts/" + n)) { return Font.createFont(Font.TRUETYPE_FONT, in); }
            catch (Exception e) { EchoSky.LOG.warn("Missing font {}", n); return new Font(Font.SANS_SERIF, Font.BOLD, 10); }
        });
        if (f.canDisplayUpTo(text) == -1) return f.deriveFont(size);
        return new Font(Font.SANS_SERIF, Font.BOLD, 10).deriveFont(size); // falls back per character for other scripts
    }

    static Image draw(String text, Config.Face face) {
        boolean title = text.startsWith("\u0001");
        List<String> rows; List<Font> fonts = new ArrayList<>();
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        FontRenderContext frc = g.getFontRenderContext();
        int max = W - 60;
        if (title) {
            String[] p = text.substring(1).split("\u0002", -1);
            rows = List.of("N O W   P L A Y I N G", p[0], p.length > 1 ? p[1] : "");
            fonts.add(fit(Config.Face.CLEAN, rows.get(0), 38, max, frc));
            fonts.add(fit(face, rows.get(1), 92, max, frc));
            fonts.add(fit(Config.Face.CLEAN, rows.get(2), 50, max, frc));
        } else {
            float size = 92;
            while (true) {
                rows = wrap(text, font(face, text, size), max, frc);
                if (rows.size() <= 3 || size < 30) break;
                size -= 8;
            }
            if (rows.size() > 3) rows = rows.subList(0, 3);
            for (String r : rows) fonts.add(fit(face, r, size, max, frc));
        }
        List<Row> out = new ArrayList<>();
        BufferedImage ring = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB), fat = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gr = ring.createGraphics(), gf = fat.createGraphics();
        for (Graphics2D z : new Graphics2D[]{g, gr, gf}) { Ui.hints(z); z.setColor(Color.WHITE); }
        for (int i = 0; i < rows.size(); i++) {
            String r = rows.get(i);
            if (r.isBlank()) continue;
            Font f = fonts.get(i);
            TextLayout tl = new TextLayout(r, f, frc);
            float w = tl.getAdvance(), x = (W - w) / 2f;
            float base = i * ROW + (ROW + tl.getAscent() - tl.getDescent()) / 2f;
            Shape shape = tl.getOutline(java.awt.geom.AffineTransform.getTranslateInstance(x, base));
            for (Graphics2D z : new Graphics2D[]{g, gr, gf}) z.setClip(0, i * ROW, W, ROW);
            g.fill(shape);
            gr.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); gr.draw(shape);
            gf.setStroke(new BasicStroke(15, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); gf.draw(shape); gf.fill(shape);
            float x0 = Math.max(0, x - 24), x1 = Math.min(W, x + w + 24);
            float[] cuts = title && i != 1 ? new float[0] : cuts(r, f, frc, x - x0, x1 - x0);
            float all = H * PARTS;
            out.add(new Row(x0 / W, x1 / W, i * ROW / all, (i + 1) * ROW / all, (x1 - x0) / ROW, cuts));
        }
        g.dispose(); gr.dispose(); gf.dispose();
        int[] a = alpha(im), b = a.clone(), soft = a.clone(), tmp = new int[a.length];
        // Blur each row band on its own so glows never leak into the neighbouring line.
        for (int band = 0; band < 3; band++) {
            for (int pass = 0; pass < 3; pass++) blur(b, tmp, band * ROW, 7);
            for (int pass = 0; pass < 2; pass++) blur(soft, tmp, band * ROW, 2);
        }
        int[] px = new int[W * H * PARTS];
        int[] r2 = alpha(ring), f2 = alpha(fat);
        for (int i = 0; i < a.length; i++) {
            int y = i / W, x = i - y * W, l = 255;
            if (a[i] > 0 && x > 2 && y > 2 && x < W - 3 && y < H - 3) { // light from the top left gives letters rounded edges
                float d = (soft[i - 3 * W - 2] - soft[i + 3 * W + 2]) / 255f;
                l = (int) (255 * Math.max(.6f, Math.min(1, .94f - d * .42f)));
            }
            px[i] = a[i] << 24 | l << 16 | l << 8 | l;
            px[a.length + i] = Math.min(255, b[i] * 8 / 5) << 24 | 0xFFFFFF;
            px[a.length * 2 + i] = r2[i] << 24 | 0xFFFFFF;
            px[a.length * 3 + i] = f2[i] << 24 | 0xFFFFFF;
        }
        ByteBuffer[] mips = SPARE.poll();
        if (mips == null) mips = new ByteBuffer[MIPS];
        int w = W, h = H * PARTS;
        for (int m = 0; m < MIPS; m++) {
            if (m > 0) { px = half(px, w, h); w /= 2; h /= 2; }
            if (mips[m] == null) mips[m] = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.LITTLE_ENDIAN);
            mips[m].clear();
            mips[m].asIntBuffer().put(0, px);
        }
        return new Image(List.copyOf(out), mips);
    }
    private static int[] alpha(BufferedImage im) {
        int[] p = ((DataBufferInt) im.getRaster().getDataBuffer()).getData(), a = new int[p.length];
        for (int i = 0; i < a.length; i++) a[i] = p[i] >>> 24;
        return a;
    }
    private static int[] half(int[] p, int w, int h) {
        int[] o = new int[w / 2 * (h / 2)];
        for (int y = 0; y < h / 2; y++) for (int x = 0; x < w / 2; x++) {
            int i = 2 * y * w + 2 * x, v = 0;
            for (int s = 0; s < 32; s += 8) v |= ((p[i] >>> s & 255) + (p[i + 1] >>> s & 255) + (p[i + w] >>> s & 255) + (p[i + w + 1] >>> s & 255) + 2 >> 2) << s;
            o[y * (w / 2) + x] = v;
        }
        return o;
    }
    /** Where one word ends and the next begins, 0..1 along the row. */
    private static float[] cuts(String r, Font f, FontRenderContext frc, float pad, float width) {
        if (Bidi.requiresBidi(r.toCharArray(), 0, r.length())) return new float[0];
        float[] c = new float[r.length()]; int n = 0;
        for (int i = r.indexOf(' '); i > 0 && i < r.length() - 1; i = r.indexOf(' ', i + 1)) {
            double a = f.getStringBounds(r.substring(0, i), frc).getWidth(), b = f.getStringBounds(r.substring(0, i + 1), frc).getWidth();
            c[n++] = (float) (pad + (a + b) / 2) / width;
        }
        return Arrays.copyOf(c, n);
    }

    private static Font fit(Config.Face face, String s, float size, int max, FontRenderContext frc) {
        Font f = font(face, s, size);
        double w = s.isEmpty() ? 0 : f.getStringBounds(s, frc).getWidth();
        return w > max ? f.deriveFont((float) (size * max / w)) : f;
    }
    private static List<String> wrap(String text, Font f, int max, FontRenderContext frc) {
        double total = f.getStringBounds(text, frc).getWidth();
        if (total <= max * .8) return List.of(text);
        int n = (int) Math.ceil(total / (max * .8));
        double target = total / n * 1.12;
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String w : text.split(" ")) {
            String next = cur.isEmpty() ? w : cur + " " + w;
            if (!cur.isEmpty() && f.getStringBounds(next, frc).getWidth() > target) { out.add(cur.toString()); cur = new StringBuilder(w); }
            else cur = new StringBuilder(next);
        }
        out.add(cur.toString());
        return out;
    }
    private static void blur(int[] a, int[] t, int y0, int r) {
        int n = 2 * r + 1;
        for (int y = y0; y < y0 + ROW; y++) {
            int s = 0, o = y * W;
            for (int x = -r; x <= r; x++) s += x >= 0 ? a[o + x] : 0;
            for (int x = 0; x < W; x++) {
                t[o + x] = s / n;
                if (x + r + 1 < W) s += a[o + x + r + 1];
                if (x - r >= 0) s -= a[o + x - r];
            }
        }
        for (int x = 0; x < W; x++) {
            int s = 0;
            for (int y = 0; y <= r; y++) s += t[(y0 + y) * W + x];
            for (int y = 0; y < ROW; y++) {
                a[(y0 + y) * W + x] = s / n;
                if (y + r + 1 < ROW) s += t[(y0 + y + r + 1) * W + x];
                if (y - r >= 0) s -= t[(y0 + y - r) * W + x];
            }
        }
    }
}
