package echosky;

import java.awt.image.BufferedImage;

/** The few things the interface needs from a renderer, in real screen pixels. */
public interface Gfx {
    void rect(int x, int y, int w, int h, int top, int bottom);
    /** Draws part of a named texture. The source rectangle is in texture pixels. */
    void image(String tex, int x, int y, int w, int h, float su, float sv, float sw, float sh, int color);
    void clip(int x, int y, int w, int h);
    void unclip();
    void upload(String tex, int texW, int texH, BufferedImage img, int x, int y);
}
