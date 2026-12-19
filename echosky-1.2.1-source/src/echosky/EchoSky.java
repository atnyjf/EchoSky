package echosky;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.*;
import org.slf4j.*;

public class EchoSky implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("EchoSky");
    public static KeyMapping menu, next, prev, toggle;
    public static final String VERSION = "1.2.1";
    private static boolean broken;
    private static McGfx uploader;

    @Override public void onInitializeClient() {
        Config.load(FabricLoader.getInstance().getConfigDir().resolve("echosky.json"));
        Media.start();
        Thread warm = new Thread(Ui::loadFonts, "EchoSky-Fonts");
        warm.setDaemon(true);
        warm.start();
        LOG.info("EchoSky ready");
    }
    /** Called while the game loads its options, so the keys show up under Controls. */
    public static KeyMapping[] keys() {
        if (menu == null) {
            menu = new KeyMapping("EchoSky: Open menu", InputConstants.KEY_K, KeyMapping.Category.MISC);
            next = new KeyMapping("EchoSky: Next song", InputConstants.KEY_RBRACKET, KeyMapping.Category.MISC);
            prev = new KeyMapping("EchoSky: Previous song", InputConstants.KEY_LBRACKET, KeyMapping.Category.MISC);
            toggle = new KeyMapping("EchoSky: Play or pause", InputConstants.KEY_BACKSLASH, KeyMapping.Category.MISC);
        }
        return new KeyMapping[]{menu, next, prev, toggle};
    }
    public static void control(String cmd) {
        HudView.toast(switch (cmd) { case "next" -> "Next song"; case "prev" -> "Previous song"; default -> Media.playing ? "Paused" : "Playing"; });
        Media.send(cmd);
    }
    public static void tick(Minecraft mc) {
        if (broken) return;
        try {
            TextTex.upload();
            Art.tick();
            if (uploader == null) uploader = new McGfx(null);
            Art.flush(uploader);
            Skies.tick();
            if (menu != null) {
                while (menu.consumeClick()) if (mc.gui.screen() == null) mc.gui.setScreen(new MenuScreen());
                while (next.consumeClick()) control("next");
                while (prev.consumeClick()) control("prev");
                while (toggle.consumeClick()) control("toggle");
            }
            World3D.tick(mc);
        } catch (Throwable t) { broken = true; LOG.error("EchoSky stopped after an error", t); }
    }
    // Mixins live in another package and call these.
    public static void hud(net.minecraft.client.gui.GuiGraphicsExtractor g) { try { Hud.draw(g); } catch (Throwable t) { Hud.fail(t); } }
    public static void world(net.minecraft.client.renderer.SubmitNodeCollector c, net.minecraft.client.renderer.state.level.CameraRenderState s) {
        try { World3D.submit(c, s); } catch (Throwable t) { World3D.fail(t); }
    }
    public static void skyPrepare() { try { Skies.prepare(); } catch (Throwable t) { Skies.fail(t); } }
    public static void skyFail(Throwable t) { Skies.fail(t); }
}
