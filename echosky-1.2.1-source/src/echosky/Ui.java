package echosky;

import java.awt.*;
import java.awt.font.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.io.InputStream;
import java.util.*;
import java.util.function.Consumer;

/** Smooth text, round shapes and icons, all drawn at exact pixel size into one shared texture. */
public class Ui {
    static final int SIZE = 2048;
    private record Sprite(int x, int y, int w, int h, float ox, float oy) {}
    private static final Map<String, Sprite> SPRITES = new HashMap<>();
    private static final Map<String, Float> WIDTHS = new HashMap<>();
    private static int penX, penY, rowH;
    private static boolean full;
    private static Font regular, bold;
    private static final BufferedImage SCRATCH = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);

    public final Gfx g; public final float s; public float alpha = 1, ox, oy;
    public Ui(Gfx g, float scale) { this.g = g; s = scale; }

    static synchronized void loadFonts() {
        if (bold != null) return;
        regular = load("ui-regular.ttf"); bold = load("ui-bold.ttf");
    }
    private static Font load(String n) {
        try (InputStream in = Ui.class.getResourceAsStream("/echosky/fonts/" + n)) { return Font.createFont(Font.TRUETYPE_FONT, in); }
        catch (Exception e) { EchoSky.LOG.warn("Missing font {}", n); return new Font(Font.SANS_SERIF, n.contains("bold") ? Font.BOLD : Font.PLAIN, 10); }
    }
    /** Call once at the start of each frame. */
    static void frame() {
        loadFonts();
        if (full) { SPRITES.clear(); penX = penY = rowH = 0; full = false; }
        if (WIDTHS.size() > 4000) WIDTHS.clear();
    }

    private static Font font(String text, boolean b, int px) {
        Font f = (b ? bold : regular).deriveFont((float) px);
        return f.canDisplayUpTo(text) < 0 ? f : new Font(Font.SANS_SERIF, b ? Font.BOLD : Font.PLAIN, 10).deriveFont((float) px);
    }

    private Sprite sprite(String key, int w, int h, float sox, float soy, Consumer<Graphics2D> paint) {
        Sprite c = SPRITES.get(key);
        if (c != null) return c;
        if (w <= 0 || h <= 0 || w > SIZE - 2 || h > SIZE - 2) return null;
        if (penX + w + 2 > SIZE) { penX = 0; penY += rowH; rowH = 0; }
        if (penY + h + 2 > SIZE) { full = true; return null; }
        BufferedImage im = new BufferedImage(w + 2, h + 2, BufferedImage.TYPE_INT_ARGB); // 1px clear border stops bleeding
        Graphics2D q = im.createGraphics();
        hints(q);
        q.translate(1, 1);
        q.setColor(Color.WHITE);
        paint.accept(q);
        q.dispose();
        whiten(im);
        g.upload("atlas", SIZE, SIZE, im, penX, penY);
        c = new Sprite(penX + 1, penY + 1, w, h, sox, soy);
        penX += w + 2; rowH = Math.max(rowH, h + 2);
        SPRITES.put(key, c);
        return c;
    }
    static void hints(Graphics2D q) {
        q.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        q.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        q.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        q.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }
    private static void whiten(BufferedImage im) { // clear pixels must be white too, or edges turn dark
        int[] p = ((DataBufferInt) im.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < p.length; i++) p[i] |= 0xFFFFFF;
    }
    private void draw(Sprite p, int x, int y, int color) { if (p != null) g.image("atlas", x, y, p.w, p.h, p.x, p.y, p.w, p.h, fade(color)); }

    int px(float v) { return Math.round(v * s); }
    int X(float v) { return Math.round((v + ox) * s); }
    int Y(float v) { return Math.round((v + oy) * s); }
    int fade(int c) { return Math.round((c >>> 24) * Math.max(0, Math.min(1, alpha))) << 24 | c & 0xFFFFFF; }

    // ---- shapes ----
    public void rect(float x, float y, float w, float h, int c) { rect(x, y, w, h, c, c); }
    public void rect(float x, float y, float w, float h, int top, int bottom) {
        int X = X(x), Y = Y(y);
        g.rect(X, Y, Math.max(1, X(x + w) - X), Math.max(1, Y(y + h) - Y), fade(top), fade(bottom));
    }
    public void round(float x, float y, float w, float h, float r, int color) {
        int X = X(x), Y = Y(y), W = Math.max(1, X(x + w) - X), H = Math.max(1, Y(y + h) - Y), R = Math.min(px(r), Math.min(W, H) / 2), c = fade(color);
        if (c >>> 24 == 0) return;
        Sprite d = R < 1 ? null : sprite("disc" + R, R * 2, R * 2, 0, 0, q -> q.fill(new Ellipse2D.Float(0, 0, R * 2, R * 2)));
        if (d == null) { g.rect(X, Y, W, H, c, c); return; }
        g.image("atlas", X, Y, R, R, d.x, d.y, R, R, c);
        g.image("atlas", X + W - R, Y, R, R, d.x + R, d.y, R, R, c);
        g.image("atlas", X, Y + H - R, R, R, d.x, d.y + R, R, R, c);
        g.image("atlas", X + W - R, Y + H - R, R, R, d.x + R, d.y + R, R, R, c);
        if (W > 2 * R) g.rect(X + R, Y, W - 2 * R, H, c, c);
        if (H > 2 * R) { g.rect(X, Y + R, R, H - 2 * R, c, c); g.rect(X + W - R, Y + R, R, H - 2 * R, c, c); }
    }
    public void ring(float x, float y, float w, float h, float r, float t, int color) {
        int X = X(x), Y = Y(y), W = X(x + w) - X, H = Y(y + h) - Y, R = Math.min(px(r), Math.min(W, H) / 2), T = Math.max(1, px(t)), c = fade(color);
        Sprite d = R < 1 ? null : sprite("ring" + R + "/" + T, R * 2, R * 2, 0, 0, q -> {
            Area a = new Area(new Ellipse2D.Float(0, 0, R * 2, R * 2));
            if (R > T) a.subtract(new Area(new Ellipse2D.Float(T, T, (R - T) * 2, (R - T) * 2)));
            q.fill(a); });
        if (d == null) return;
        g.image("atlas", X, Y, R, R, d.x, d.y, R, R, c);
        g.image("atlas", X + W - R, Y, R, R, d.x + R, d.y, R, R, c);
        g.image("atlas", X, Y + H - R, R, R, d.x, d.y + R, R, R, c);
        g.image("atlas", X + W - R, Y + H - R, R, R, d.x + R, d.y + R, R, R, c);
        if (W > 2 * R) { g.rect(X + R, Y, W - 2 * R, T, c, c); g.rect(X + R, Y + H - T, W - 2 * R, T, c, c); }
        if (H > 2 * R) { g.rect(X, Y + R, T, H - 2 * R, c, c); g.rect(X + W - T, Y + R, T, H - 2 * R, c, c); }
    }
    /** Soft blurred blob, used for shadows and light. */
    public void glow(float x, float y, float w, float h, int color) {
        Sprite d = sprite("glow", 96, 96, 0, 0, q -> {
            for (int i = 0; i < 96; i++) for (int j = 0; j < 96; j++) {
                double r = Math.min(1, Math.hypot(i - 47.5, j - 47.5) / 48), a = (1 - r) * (1 - r) * (1 + 2 * r);
                q.setColor(new Color(255, 255, 255, (int) (a * 255)));
                q.fillRect(i, j, 1, 1);
            } });
        if (d != null) g.image("atlas", X(x), Y(y), px(w), px(h), d.x + .5f, d.y + .5f, 95, 95, fade(color));
    }
    /** Even shadow around a panel: the blob's corners, stretched along the edges. */
    public void shadow(float x, float y, float w, float h, float b, int color) {
        glow(0, 0, 0, 0, 0);
        Sprite d = SPRITES.get("glow");
        if (d == null) return;
        int c = fade(color), B = px(b * 2), X0 = X(x - b), Y0 = Y(y - b), X1 = X(x + w + b) - B, Y1 = Y(y + h + b) - B;
        float[] su = {d.x + .5f, d.x + 47.5f, d.x + 48}, sw = {47, 1, 47};
        int[] xs = {X0, X0 + B, X1}, ws = {B, X1 - X0 - B, B}, ys = {Y0, Y0 + B, Y1}, hs = {B, Y1 - Y0 - B, B};
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++)
            if (ws[i] > 0 && hs[j] > 0) g.image("atlas", xs[i], ys[j], ws[i], hs[j], su[i], su[j] - d.x + d.y, sw[i], sw[j], c);
    }
    public void image(String tex, float x, float y, float w, float h, float su, float sv, float sw, float sh, int color) {
        int X = X(x), Y = Y(y);
        g.image(tex, X, Y, X(x + w) - X, Y(y + h) - Y, su, sv, sw, sh, fade(color));
    }
    /** Circle that fills clockwise, for example song progress. */
    public void arc(float cx, float cy, float r, float t, float amount, int color) {
        int R = px(r), T = Math.max(1, px(t)), step = Math.round(Math.max(0, Math.min(1, amount)) * 60);
        if (step == 0) return;
        Sprite d = sprite("arc" + R + "/" + T + "/" + step, R * 2, R * 2, 0, 0, q -> {
            q.setStroke(new BasicStroke(T, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            q.draw(new Arc2D.Float(T / 2f, T / 2f, R * 2 - T, R * 2 - T, 90, -360f * step / 60, Arc2D.OPEN)); });
        draw(d, X(cx) - R, Y(cy) - R, color);
    }
    public void clip(float x, float y, float w, float h) { g.clip(X(x), Y(y), px(w), px(h)); }
    public void unclip() { g.unclip(); }

    // ---- text ----
    public float width(String t, float size, boolean b) {
        int p = Math.max(6, px(size));
        return WIDTHS.computeIfAbsent(p + (b ? "b" : "r") + t, k -> (float) font(t, b, p).getStringBounds(t, FRC).getWidth()) / s;
    }
    public String cut(String t, float size, boolean b, float max) {
        if (width(t, size, b) <= max) return t;
        int n = t.length();
        while (n > 1 && width(t.substring(0, n).stripTrailing() + "\u2026", size, b) > max) n--;
        return t.substring(0, n).stripTrailing() + "\u2026";
    }
    /** cy is the visual middle of the capital letters. */
    public void text(String t, float x, float cy, float size, boolean b, int color) {
        if (t.isEmpty() || fade(color) >>> 24 < 4) return;
        int p = Math.max(6, px(size));
        float base = (cy + oy) * s + p * .355f;
        boolean changing = t.chars().anyMatch(Character::isDigit) && t.length() < 14;
        if (!changing) { piece(t, (x + ox) * s, base, p, b, color); return; }
        float pen = (x + ox) * s; // numbers change constantly, so reuse single characters
        for (int i = 0; i < t.length(); i++) {
            String c = t.substring(i, i + 1);
            if (!c.isBlank()) piece(c, pen, base, p, b, color);
            pen += width(c, size, b) * s;
        }
    }
    private void piece(String t, float x, float base, int p, boolean b, int color) {
        String key = "t" + p + (b ? "b" : "r") + t;
        Sprite c = SPRITES.get(key);
        if (c == null) {
            Font f = font(t, b, p);
            Rectangle2D r = new TextLayout(t, f, FRC).getBounds();
            
            int L = (int) Math.floor(r.getX()) - 1, T = (int) Math.floor(r.getY()) - 1, W = (int) Math.ceil(r.getMaxX()) + 1 - L, H = (int) Math.ceil(r.getMaxY()) + 1 - T;
            c = sprite(key, W, H, L, T, q -> new TextLayout(t, f, FRC).draw(q, -L, -T));
        }
        if (c != null) draw(c, Math.round(x + c.ox), Math.round(base + c.oy), color);
    }
    public void center(String t, float cx, float cy, float size, boolean b, int color) { text(t, cx - width(t, size, b) / 2, cy, size, b, color); }
    public void right(String t, float x, float cy, float size, boolean b, int color) { text(t, x - width(t, size, b), cy, size, b, color); }

    /** Sample in one of the lyric fonts; part 0 is crisp, 1 is glow, 2 thin outline, 3 thick outline. */
    public void lyric(String t, Config.Face face, float cx, float cy, float size, int part, int color) {
        int p = px(size), m = part == 1 ? p / 3 : part == 3 ? 2 + p / 10 : 3;
        String key = "l" + part + face + p + t;
        Sprite c = SPRITES.get(key);
        if (c == null) {
            Font f = TextTex.font(face, t, p);
            Rectangle2D r = new TextLayout(t, f, FRC).getBounds();
            int W = (int) Math.ceil(r.getWidth()) + m * 2, H = (int) Math.ceil(r.getHeight()) + m * 2;
            c = sprite(key, W, H, 0, 0, q -> {
                if (part == 0) { new TextLayout(t, f, FRC).draw(q, (float) (m - r.getX()), (float) (m - r.getY())); return; }
                if (part > 1) {
                    Shape o = new TextLayout(t, f, FRC).getOutline(AffineTransform.getTranslateInstance(m - r.getX(), m - r.getY()));
                    q.setStroke(new BasicStroke(part == 2 ? Math.max(1.2f, p / 18f) : p / 6f, 1, 1)); q.draw(o); if (part == 3) q.fill(o);
                    return;
                }
                BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
                Graphics2D z = im.createGraphics(); hints(z); z.setColor(Color.WHITE);
                new TextLayout(t, f, FRC).draw(z, (float) (m - r.getX()), (float) (m - r.getY())); z.dispose();
                whiten(im);
                for (int i = 0; i < 2; i++) im = blur(im, Math.max(1, p / 9));
                q.drawImage(im, 0, 0, null);
            });
        }
        if (c != null) draw(c, Math.round((cx + ox) * s - c.w / 2f), Math.round((cy + oy) * s - c.h / 2f), color);
    }
    static BufferedImage blur(BufferedImage im, int r) {
        int n = 2 * r + 1; float[] k = new float[n]; Arrays.fill(k, 1f / n);
        BufferedImage a = new ConvolveOp(new Kernel(n, 1, k), ConvolveOp.EDGE_NO_OP, null).filter(im, null);
        return new ConvolveOp(new Kernel(1, n, k), ConvolveOp.EDGE_NO_OP, null).filter(a, null);
    }

    // ---- icons, designed on a 24 unit grid ----
    public void icon(String name, float cx, float cy, float size, int color) {
        int p = px(size);
        Sprite c = sprite("i" + name + p, p, p, 0, 0, q -> { q.scale(p / 24.0, p / 24.0); paint(name, q); });
        if (c != null) draw(c, Math.round((cx + ox) * s - p / 2f), Math.round((cy + oy) * s - p / 2f), color);
    }
    private static void paint(String n, Graphics2D q) {
        q.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D p = new Path2D.Float();
        switch (n) {
            case "play" -> { p.moveTo(8, 5); p.lineTo(19, 12); p.lineTo(8, 19); p.closePath(); q.fill(p); q.draw(p); }
            case "pause" -> { q.fill(new RoundRectangle2D.Float(6, 4, 4.5f, 16, 2.5f, 2.5f)); q.fill(new RoundRectangle2D.Float(13.5f, 4, 4.5f, 16, 2.5f, 2.5f)); }
            case "next", "prev" -> {
                if (n.equals("prev")) { q.translate(24, 0); q.scale(-1, 1); }
                p.moveTo(6, 6); p.lineTo(15, 12); p.lineTo(6, 18); p.closePath(); q.fill(p); q.draw(p);
                q.fill(new RoundRectangle2D.Float(17, 5, 2.6f, 14, 2, 2)); }
            case "sky" -> {
                Area a = new Area(new Ellipse2D.Float(3, 4, 16, 16)); a.subtract(new Area(new Ellipse2D.Float(9, 1, 15, 15))); q.fill(a);
                q.fill(new Ellipse2D.Float(16, 5, 2.4f, 2.4f)); q.fill(new Ellipse2D.Float(19.4f, 9.5f, 1.8f, 1.8f)); }
            case "lyrics" -> { line(q, 4, 6, 20, 6); line(q, 4, 12, 15, 12); line(q, 4, 18, 18, 18); }
            case "hud" -> { q.draw(new RoundRectangle2D.Float(3, 4, 18, 16, 5, 5)); q.fill(new RoundRectangle2D.Float(7, 7.5f, 10, 3.5f, 3.5f, 3.5f)); }
            case "help" -> { q.draw(new Ellipse2D.Float(3, 3, 18, 18)); q.draw(new Arc2D.Float(9, 6.8f, 6, 5.8f, 190, -240, Arc2D.OPEN)); line(q, 12, 12.6f, 12, 14); q.fill(new Ellipse2D.Float(10.8f, 16, 2.4f, 2.4f)); }
            case "check" -> { p.moveTo(5.5, 12.5); p.lineTo(10, 17); p.lineTo(18.5, 7.5); q.setStroke(new BasicStroke(3, 1, 1)); q.draw(p); }
            case "note" -> { q.fill(new Ellipse2D.Float(4, 14.5f, 6.4f, 5.2f)); q.fill(new Ellipse2D.Float(14, 12.5f, 6.4f, 5.2f)); line(q, 9.4f, 17, 9.4f, 6.5f); line(q, 19.4f, 15, 19.4f, 4.5f); q.setStroke(new BasicStroke(3.4f, 1, 1)); line(q, 9.4f, 6.7f, 19.4f, 4.7f); }
            case "reset" -> { q.draw(new Arc2D.Float(4.5f, 4.5f, 15, 15, 60, 290, Arc2D.OPEN)); p.moveTo(12.5, 2.4); p.lineTo(16.6, 5.6); p.lineTo(12.6, 8.8); q.draw(p); }
            case "float" -> { q.rotate(-.16, 12, 12); line(q, 4, 9, 17, 9); line(q, 7, 14.5f, 20, 14.5f); }
            case "front" -> { q.draw(new Ellipse2D.Float(7.5f, 7.5f, 9, 9)); line(q, 12, 2.5f, 12, 5); line(q, 12, 19, 12, 21.5f); line(q, 2.5f, 12, 5, 12); line(q, 19, 12, 21.5f, 12); }
            case "wall" -> { q.setStroke(new BasicStroke(1.6f, 1, 1)); line(q, 7, 6, 17, 6); line(q, 7, 18, 17, 18); q.setStroke(new BasicStroke(3.2f, 1, 1)); line(q, 4, 12, 20, 12); }
            case "big" -> { q.setStroke(new BasicStroke(3.4f, 1, 1)); line(q, 4, 8, 20, 8); q.setStroke(new BasicStroke(1.6f, 1, 1)); p.moveTo(3, 20); p.lineTo(9, 14.5); p.lineTo(13, 18); p.lineTo(16, 15.5); p.lineTo(21, 20); q.draw(p); }
        }
    }
    private static void line(Graphics2D q, float a, float b, float c, float d) { q.draw(new Line2D.Float(a, b, c, d)); }

    // ---- motion ----
    private static final Map<String, float[]> MOTION = new HashMap<>();
    /** Moves smoothly towards target; the same key keeps its value between frames. */
    static float ease(String key, float target, float speed) {
        long now = System.nanoTime();
        float[] v = MOTION.computeIfAbsent(key, k -> new float[]{target, 0, now / 1_000_000 % 16_000_000});
        float t = now / 1_000_000 % 16_000_000, dt = Math.max(0, Math.min(.1f, (t - v[2]) / 1000f));
        v[2] = t;
        v[0] += (target - v[0]) * (1 - (float) Math.exp(-dt * speed));
        if (Math.abs(target - v[0]) < .0015f) v[0] = target;
        return v[0];
    }
    static void snap(String key, float value) { MOTION.remove(key); ease(key, value, 1); }
    static int mix(int a, int b, float t) {
        int r = 0;
        for (int i = 24; i >= 0; i -= 8) r |= (Math.round((a >>> i & 255) + ((b >>> i & 255) - (a >>> i & 255)) * t) & 255) << i;
        return r;
    }
    static int a(int rgb, float alpha) { return Math.round(alpha * 255) << 24 | rgb & 0xFFFFFF; }
}
