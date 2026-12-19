package echosky;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.concurrent.*;
import javax.imageio.ImageIO;

/** Prepares pictures off the main thread: the cover, the blurred menu backdrop and the sky previews. */
public class Art {
    static final int COVER = 384, BW = 840, BH = 495, TW = 208, TH = 124, SW = 668, SH = 156;
    private record Ready(String tex, int w, int h, BufferedImage img, int x, int y, Runnable after) {}
    private static final ConcurrentLinkedQueue<Ready> READY = new ConcurrentLinkedQueue<>();
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "EchoSky-Art"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
    static volatile boolean cover, backdrop, thumbs;
    static volatile long coverSince;
    private static int seen = -1;
    private static boolean started;
    private static Skies.Preset backdropFor;

    static void tick() {
        if (!started) { started = true; POOL.submit(Art::allThumbs); }
        int v = Media.artVersion;
        boolean changed = v != seen;
        if (changed) {
            seen = v;
            byte[] data = Media.art;
            if (data == null) { cover = false; if (Media.track == null) Skies.album = null; }
            else POOL.submit(() -> load(data, v));
        }
        if (Media.art == null && (changed || backdropFor != Config.get.sky)) {
            Skies.Preset p = backdropFor = Config.get.sky;
            POOL.submit(() -> {
                BufferedImage b = backdrop(Skies.thumb(p.palette, 168, 99, 3, 0));
                READY.add(new Ready("backdrop", BW, BH, b, 0, 0, () -> backdrop = true));
            });
        }
    }
    /** Uploads finished pictures. Safe to call whenever no render pass is open. */
    static void flush(Gfx g) {
        for (Ready r; (r = READY.poll()) != null; ) { g.upload(r.tex, r.w, r.h, r.img, r.x, r.y); r.after.run(); }
    }
    private static void allThumbs() {
        for (Skies.Preset p : Skies.Preset.values()) thumb(p, p.palette);
        READY.add(new Ready("skies", TW * 3, TH * 3, new BufferedImage(1, 1, 2), 0, 0, () -> thumbs = true));
    }
    private static void thumb(Skies.Preset p, Skies.Palette pal) {
        BufferedImage t = Skies.thumb(pal, TW, TH, 3 + p.ordinal(), p == Skies.Preset.AURORA ? 1.1f : .4f);
        Graphics2D q = t.createGraphics();
        q.setPaint(new GradientPaint(0, TH * .45f, new Color(8, 10, 16, 0), 0, TH, new Color(8, 10, 16, 215)));
        q.fillRect(0, 0, TW, TH);
        q.dispose();
        READY.add(new Ready("skies", TW * 3, TH * 3, roundOff(t, 16), p.ordinal() % 3 * TW, p.ordinal() / 3 * TH, () -> {}));
        BufferedImage wide = scale(Skies.thumb(pal, SW / 2, SH / 2, 3 + p.ordinal(), p == Skies.Preset.AURORA ? 1.1f : .4f), 0, 0, SW / 2, SH / 2, SW, SH);
        READY.add(new Ready("strips", SW, SH * 9, roundOff(wide, 20), 0, p.ordinal() * SH, () -> {}));
    }
    static void load(byte[] data, int v) {
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(data));
            if (src == null || Media.artVersion != v) return;
            Skies.Palette pal = Skies.fromArt(src);
            int m = Math.min(src.getWidth(), src.getHeight()), ox = (src.getWidth() - m) / 2, oy = (src.getHeight() - m) / 2;
            BufferedImage sq = scale(src, ox, oy, m, m, COVER, COVER);
            BufferedImage back = backdrop(scale(src, ox, oy, m, m * BH / BW, 168, 99));
            READY.add(new Ready("dot", 96, 96, roundOff(scale(sq, 0, 0, COVER, COVER, 96, 96), 48), 0, 0, () -> {}));
            READY.add(new Ready("cover", COVER, COVER, roundOff(sq, COVER / 13f), 0, 0, () -> { if (Media.artVersion == v) { cover = true; coverSince = System.nanoTime(); Skies.album = pal; } }));
            READY.add(new Ready("backdrop", BW, BH, back, 0, 0, () -> backdrop = true));
            thumb(Skies.Preset.ALBUM, pal);
        } catch (Throwable e) { EchoSky.LOG.warn("Could not read cover art", e); }
    }
    static BufferedImage scale(BufferedImage s, int x, int y, int w, int h, int W, int H) {
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D q = im.createGraphics();
        q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        q.drawImage(s, 0, 0, W, H, x, y, x + w, y + h, null);
        q.dispose();
        return im;
    }
    /** Heavy blur and dark wash, with the panel's round corners baked in. */
    private static BufferedImage backdrop(BufferedImage small) {
        for (int i = 0; i < 3; i++) small = Ui.blur(small, 9);
        BufferedImage im = scale(small, 10, 10, 148, 79, BW, BH);
        Graphics2D q = im.createGraphics();
        q.setColor(new Color(10, 12, 20, 138)); q.fillRect(0, 0, BW, BH);
        q.setPaint(new GradientPaint(0, 0, new Color(8, 9, 16, 0), 0, BH, new Color(8, 9, 16, 130))); q.fillRect(0, 0, BW, BH);
        q.dispose();
        for (int y = 0; y < BH; y++) for (int x = 0; x < BW; x++) im.setRGB(x, y, im.getRGB(x, y) | 0xFF000000);
        return roundOff(im, 16 * BW / 560f);
    }
    private static BufferedImage roundOff(BufferedImage s, float r) {
        int w = s.getWidth(), h = s.getHeight();
        BufferedImage mask = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D q = mask.createGraphics(); Ui.hints(q); q.setColor(Color.WHITE);
        q.fill(new RoundRectangle2D.Float(0, 0, w, h, r * 2, r * 2)); q.dispose();
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) o.setRGB(x, y, mask.getRGB(x, y) & 0xFF000000 | s.getRGB(x, y) & 0xFFFFFF);
        return o;
    }
}
