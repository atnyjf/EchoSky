package echosky;

import net.minecraft.client.gui.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;

public class MenuScreen extends Screen {
    private final MenuView view = new MenuView();
    private float k = 1; // GUI units to design units
    public MenuScreen() { super(Component.literal("EchoSky")); MenuView.open(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float t) {}
    @Override public void removed() { Config.save(); super.removed(); }
    @Override public void extractRenderState(GuiGraphicsExtractor gg, int mx, int my, float t) {
        McGfx g = new McGfx(gg);
        try {
            Ui.frame();
            float s = MenuView.scale(g.w, g.h);
            k = g.scale / s;
            view.origin(g.w / s, g.h / s);
            view.draw(new Ui(g, s), g.w / s, g.h / s, mx * k, my * k);
        } finally { g.end(); }
    }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) { return e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && view.press((float) e.x() * k, (float) e.y() * k) || super.mouseClicked(e, dbl); }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { return view.drag((float) e.x() * k) || super.mouseDragged(e, dx, dy); }
    @Override public boolean mouseReleased(MouseButtonEvent e) { view.release(); return super.mouseReleased(e); }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) { view.wheel(dy); return true; }
    @Override public boolean keyPressed(KeyEvent e) {
        if (EchoSky.menu != null && EchoSky.menu.matches(e)) { onClose(); return true; }
        return super.keyPressed(e);
    }
}
