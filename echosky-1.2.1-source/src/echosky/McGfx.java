package echosky;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.image.*;
import java.nio.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.minecraft.resources.Identifier;

/** Draws the interface through Minecraft at real pixel size, whatever the GUI scale is. */
public class McGfx implements Gfx {
    private record Tex(Identifier id, GpuTexture res, int w, int h) {}
    private static final Map<String, Tex> TEX = new HashMap<>();
    private final GuiGraphicsExtractor g;
    final int scale, w, h;

    McGfx(GuiGraphicsExtractor g) {
        this.g = g;
        var win = Minecraft.getInstance().getWindow();
        scale = Math.max(1, win.getGuiScale());
        w = win.getWidth(); h = win.getHeight();
        if (g != null) { g.pose().pushMatrix(); g.pose().scale(1f / scale, 1f / scale); }
    }
    void end() { g.pose().popMatrix(); }
    @Override public void rect(int x, int y, int w, int h, int a, int b) {
        if (w <= 0 || h <= 0) return;
        if (a == b) g.fill(x, y, x + w, y + h, a); else g.fillGradient(x, y, x + w, y + h, a, b);
    }
    @Override public void image(String tex, int x, int y, int w, int h, float su, float sv, float sw, float sh, int color) {
        Tex t = TEX.get(tex);
        if (t == null || w <= 0 || h <= 0 || color >>> 24 == 0) return;
        // Texture coordinates take fractions, so describe the source in 16ths of a pixel.
        Platform.blit(g, t.id, x, y, su * 16, sv * 16, w, h, Math.round(sw * 16), Math.round(sh * 16), t.w * 16, t.h * 16, color);
    }
    @Override public void clip(int x, int y, int w, int h) { g.enableScissor(x, y, x + w, y + h); }
    @Override public void unclip() { g.disableScissor(); }
    @Override public void upload(String tex, int tw, int th, BufferedImage im, int x, int y) {
        var enc = RenderSystem.getDevice().createCommandEncoder();
        Tex t = TEX.get(tex);
        if (t == null) {
            Identifier id = Identifier.fromNamespaceAndPath("echosky", "ui/" + tex);
            TEX.put(tex, t = new Tex(id, Platform.texture(id, tw, th), tw, th));
            try (NativeImage clear = new NativeImage(tw, th, true)) { enc.writeToTexture(t.res, clear.getPixelBytes(), 0, 0, 0, 0, tw, th); }
        }
        int w = im.getWidth(), h = im.getHeight();
        int[] px = im.getRGB(0, 0, w, h, null, 0, w);
        try (NativeImage n = new NativeImage(w, h, false)) {
            IntBuffer b = n.getPixelBytes().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            for (int i = 0; i < px.length; i++) { int p = px[i]; b.put(i, p & 0xFF00FF00 | (p & 255) << 16 | p >> 16 & 255); }
            enc.writeToTexture(t.res, n.getPixelBytes(), 0, 0, x, y, w, h);
        }
    }
}
