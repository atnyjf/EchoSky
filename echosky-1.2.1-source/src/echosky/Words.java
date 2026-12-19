package echosky;

import java.util.List;

/** Builds the 3D shapes for one block of lyrics. Knows nothing about Minecraft, so it can be previewed offline. */
class Words {
    interface Out { void v(float x, float y, float z, float u, float v, int argb); }
    /** Two colours, top and bottom of the letters. Rainbow changes along the line. */
    record Paint(int top, int bottom, boolean rainbow, float shift) {
        int at(float x, boolean up) {
            if (!rainbow) return up ? top : bottom;
            float h = shift + x * .55f;
            return java.awt.Color.HSBtoRGB(h - (float) Math.floor(h), up ? .34f : .62f, 1) & 0xFFFFFF;
        }
    }
    private static final float GAP = .8f;
    static final int FILL = 0, GLOW = 1, RING = 2, FAT = 3;

    private final Out out; private final List<TextTex.Row> rows; private final Paint paint;
    private final float alpha, prog, age, dur; private final boolean wipe;
    private float total;

    private Words(Out out, List<TextTex.Row> rows, Paint paint, float alpha, float prog, float age, float dur, boolean wipe) {
        this.out = out; this.rows = rows; this.paint = paint; this.alpha = alpha; this.prog = prog; this.age = age; this.dur = dur; this.wipe = wipe;
        for (TextTex.Row r : rows) total += r.width();
    }
    /** prog is how much of the line has been sung, age and dur are seconds. */
    static void build(Out out, List<TextTex.Row> rows, Config.Effect fx, Paint paint, float alpha, float prog, float age, float dur, boolean wipe) {
        Words w = new Words(out, rows, paint, alpha, prog, age, dur, wipe);
        switch (fx) {
            case SOLID -> {
                w.flat(GLOW, .05f, -.09f, -.34f, 0x05060C, .5f);
                for (int l = 11; l >= 1; l--) w.side(l / 11f, l * .0035f, -l * .0055f, -l * .022f);
                w.face(FILL, 0, 1);
            }
            case NEON -> {
                w.flat(GLOW, 0, 0, -.12f, -1, .55f);
                w.flat(GLOW, 0, 0, -.06f, -1, .95f);
                w.face(RING, -.004f, 1);
                w.face(FILL, 0, 2);
            }
            case SOFT -> {
                w.flat(GLOW, .02f, -.05f, -.06f, 0x04050A, .75f);
                w.face(FILL, 0, 0);
            }
            case OUTLINE -> {
                w.flat(GLOW, .01f, -.03f, -.05f, 0x04050A, .6f);
                w.face(RING, -.003f, 3);
                w.face(FILL, 0, 4);
            }
            case STICKER -> {
                w.flat(GLOW, .05f, -.1f, -.09f, 0x04050A, .6f);
                w.sticker();
                w.face(FILL, 0, 0);
            }
        }
    }

    // ---- one word at a time ----
    private interface Word { void draw(TextTex.Row r, float left, float a, float b, float cy, float start, float end, int n); }
    private void words(Word w) {
        float y = rows.size() * GAP / 2, done = 0; int n = 0;
        for (TextTex.Row r : rows) {
            float cy = y - GAP / 2, left = -r.width() / 2, from = 0;
            float[] cuts = r.cuts();
            for (int i = 0; i <= cuts.length; i++) {
                float to = i < cuts.length ? cuts[i] : 1;
                w.draw(r, left, from, to, cy, (done + from * r.width()) / total, (done + to * r.width()) / total, n++);
                from = to;
            }
            done += r.width(); y -= GAP;
        }
    }
    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
    private static float smooth(float t) { t = clamp(t); return t * t * (3 - 2 * t); }
    /** Words hop in one after another. */
    private float enter(int n) { return clamp((age - n * .045f) / .34f); }
    private static float back(float t) { float k = t - 1; return 1 + 2.4f * k * k * k + 1.4f * k * k; }
    private float sung(float start, float end) { return wipe ? clamp((prog - start) / Math.max(.0001f, end - start)) : 1; }
    private float scale(float start, int n) {
        float s = back(enter(n));
        if (!wipe || prog >= 1 && dur <= 0) return s;
        float t = (prog - start) * dur; // seconds since this word began
        if (t < 0) return s * .965f;
        return s * (.965f + .035f * smooth(t / .12f) + .06f * smooth(t / .09f) * (float) Math.exp(-Math.max(0, t - .06f) * 6));
    }
    private float lift(float start, int n) {
        float y = -.22f * (1 - smooth(enter(n)));
        if (!wipe) return y;
        float t = (prog - start) * dur;
        return t < 0 ? y : y + .07f * smooth(t / .12f) * (float) Math.exp(-Math.max(0, t - .08f) * 4.5f);
    }

    /** Coloured letters. style 0 plain, 1 bright, 2 white-hot, 3 ring, 4 only the sung part. */
    private void face(int part, float z, int style) {
        words((r, left, a, b, cy, st, en, n) -> {
            float p = sung(st, en), mid = a + (b - a) * p, s = scale(st, n), dy = lift(st, n), al = alpha * enter(n);
            if (p > 0) quad(r, part, left, a, mid, a, b, cy, s, dy, z, hot(a, true, style), hot(mid, true, style), hot(a, false, style), hot(mid, false, style), al);
            if (p < 1 && style != 4) quad(r, part, left, mid, b, a, b, cy, s, dy, z, dim(mid, true), dim(b, true), dim(mid, false), dim(b, false), al * (style == 2 ? .6f : .9f));
        });
    }
    private int hot(float x, boolean up, int style) {
        int c = paint.at(x, up);
        return style == 2 ? World3D.mix(c, 0xFFFFFF, .72f) : c;
    }
    private int dim(float x, boolean up) { return World3D.mix(paint.at(x, up), 0x3C4468, up ? .36f : .48f); }
    /** The thickness of solid letters. */
    private void side(float depth, float dx, float dy, float z) {
        words((r, left, a, b, cy, st, en, n) -> {
            float p = sung(st, en);
            int c = World3D.mix(World3D.mix(paint.at(a, false), 0x3C4468, .45f * (1 - smooth(p))), 0x0A0B14, .5f + .34f * depth), d = World3D.mix(c, 0, .28f);
            quad(r, FILL, left + dx, a, b, a, b, cy, scale(st, n), lift(st, n) + dy, z, c, c, d, d, alpha * enter(n));
        });
    }
    private void sticker() {
        words((r, left, a, b, cy, st, en, n) -> {
            int c = World3D.mix(0x10121F, paint.at(a, false), .1f);
            quad(r, FAT, left, a, b, a, b, cy, scale(st, n), lift(st, n), -.005f, c, c, c, c, alpha * enter(n));
        });
    }
    /** A whole-row layer that stays still, so soft glows never show a seam between words. rgb -1 uses the lyric colour. */
    private void flat(int part, float dx, float dy, float z, int rgb, float strength) {
        float in = clamp((age - .05f) / .45f);
        words((r, left, a, b, cy, st, en, n) -> {
            float k = rgb >= 0 ? 1 : .3f + .7f * sung(st, en);
            float k2 = rgb >= 0 ? 1 : k;
            int t0 = rgb >= 0 ? rgb : paint.at(a, false), t1 = rgb >= 0 ? rgb : paint.at(b, false);
            if (rgb >= 0) { quad(r, part, left + dx, a, b, a, b, cy, 1, dy, z, t0, t1, t0, t1, alpha * in * strength); return; }
            float p = sung(st, en), mid = a + (b - a) * p;
            if (p > 0) quad(r, part, left + dx, a, mid, a, b, cy, 1, dy, z, t0, t1, t0, t1, alpha * in * strength);
            if (p < 1) quad(r, part, left + dx, mid, b, a, b, cy, 1, dy, z, t0, t1, t0, t1, alpha * in * strength * .3f);
        });
    }

    /** Draws the slice from..to (0..1 along the row), scaled around the middle of its word wa..wb. */
    private void quad(TextTex.Row r, int part, float left, float from, float to, float wa, float wb, float cy, float s, float dy, float z,
                      int tl, int tr, int bl, int br, float al) {
        int A = (int) (clamp(al) * 255) << 24;
        if (A == 0 || to <= from) return;
        float c = left + (wa + wb) / 2 * r.width(), x0 = c + (left + from * r.width() - c) * s, x1 = c + (left + to * r.width() - c) * s;
        float y0 = cy + dy - .5f * s, y1 = cy + dy + .5f * s, du = r.u1() - r.u0(), u0 = r.u0() + du * from, u1 = r.u0() + du * to;
        float o = part / (float) TextTex.PARTS, v0 = r.v0() + o, v1 = r.v1() + o;
        out.v(x0, y0, z, u0, v1, A | bl & 0xFFFFFF);
        out.v(x1, y0, z, u1, v1, A | br & 0xFFFFFF);
        out.v(x1, y1, z, u1, v0, A | tr & 0xFFFFFF);
        out.v(x0, y1, z, u0, v0, A | tl & 0xFFFFFF);
    }
}
