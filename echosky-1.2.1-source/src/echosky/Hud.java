package echosky;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;

public class Hud {
    private static boolean broken;
    static void fail(Throwable t) { broken = true; EchoSky.LOG.error("HUD turned off after an error", t); }
    public static void draw(GuiGraphicsExtractor gg) {
        Minecraft mc = Minecraft.getInstance();
        if (broken || Config.get.hud == Config.Hud.OFF || mc.player == null || mc.gui.hud.isHidden() || mc.gui.hud.getDebugOverlay().showDebugScreen() || (mc.gui.screen() != null && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen))) return; // never cover other menus
        McGfx g = new McGfx(gg);
        try {
            Ui.frame();
            float s = Math.max(1, Math.min(g.h / 480f, g.w / 640f)) * Config.get.hudScale;
            PlayerInfo pi = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
            HudView.FPS = mc.getFps(); HudView.PING = pi == null ? 0 : pi.getLatency();
            HudView.draw(new Ui(g, s), g.w / s, g.h / s, HudView.FPS, HudView.PING, MenuView.accent());
        } finally { g.end(); }
    }
}
