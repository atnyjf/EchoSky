package echosky;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.*;

public class Config {
    public enum Layout { FLOAT("Floating"), FRONT("Follow you"), WALL("Karaoke"), SKY("In the sky");
        public final String label; Layout(String l) { label = l; } }
    public enum Effect { SOLID("Solid 3D"), NEON("Neon"), SOFT("Soft"), OUTLINE("Outline"), STICKER("Sticker");
        public final String label; Effect(String l) { label = l; } }
    public enum Face { ROUNDED("Rounded"), HEAVY("Heavy"), CLEAN("Clean"), SCRIPT("Handwritten"), BUBBLE("Bubble"), TALL("Tall"), PIXEL("Pixel"), ELEGANT("Elegant");
        public final String label; Face(String l) { label = l; } }
    public enum Tint { WHITE("White"), SKY("Match sky"), ALBUM("Album art"), RAINBOW("Rainbow"), GOLD("Gold"), SUNSET("Sunset"), CANDY("Candy"), ICE("Ice");
        public final String label; Tint(String l) { label = l; } }
    public enum Hud { PILL("Pill"), CARD("Player card"), LYRIC("Lyric bar"), OFF("Off");
        public final String label; Hud(String l) { label = l; } }
    public enum Side { LEFT("Left"), CENTER("Center"), RIGHT("Right");
        public final String label; Side(String l) { label = l; } }

    public boolean lyrics = true, title = true, wipe = true, countdown = true, throughWalls = false;
    public Layout layout = Layout.FLOAT;
    public Effect effect = Effect.SOLID;
    public Face face = Face.ROUNDED;
    public Tint tint = Tint.WHITE;
    public float size = .8f, distance = 7f;
    public int offsetMs = 0;
    public Skies.Preset sky = Skies.Preset.ALBUM;
    public float skySpeed = 1f, starAmount = 1f;
    public boolean fog = true, clouds = true;
    public Hud hud = Hud.PILL;
    public boolean pillFps = true, pillPing = true, toasts = true, bottom = false;
    public float hudScale = 1f;
    public Side side = Side.CENTER;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path path;
    public static Config get = new Config();

    static void load(Path p) {
        path = p;
        try {
            if (Files.exists(p)) {
                Config c = GSON.fromJson(Files.readString(p), Config.class);
                if (c != null) {
                    Config d = new Config();
                    if (c.layout == null) c.layout = d.layout;
                    if (c.effect == null) c.effect = d.effect;
                    if (c.face == null) c.face = d.face;
                    if (c.tint == null) c.tint = d.tint;
                    if (c.sky == null) c.sky = d.sky;
                    if (c.hud == null) c.hud = d.hud;
                    if (c.side == null) c.side = d.side;
                    get = c;
                }
            }
        } catch (Exception e) { EchoSky.LOG.warn("Could not read settings, using defaults", e); }
    }
    static void save() {
        try { Files.createDirectories(path.getParent()); Files.writeString(path, GSON.toJson(get)); }
        catch (Exception e) { EchoSky.LOG.warn("Could not save settings", e); }
    }
}
