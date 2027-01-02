package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.play.StillBowl;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The player has skills (D109): how they get to them, and a word about each new memory. */
final class GrowView extends PlayView {
    private static final int LONG = 90;

    private final PlayTools tools;
    /** What the server has told last; null while there are no skills. */
    private GrowLook known;

    private String where = "place";
    private JsonObject waiting;
    private GrowScreen screen;
    private final GrowHall hall;
    /** What the slip says, the memory it is about, and its kind. */
    private String title = "", line = "", fresh = "";

    private int left;
    /** What a large event takes of the top of the screen. */
    java.util.function.IntSupplier event = () -> 0;
    /** How far a memory is moved down, under the news. */
    private float down, downWas;
    private float fire, fireWas;

    GrowView(PlayTools tools) {
        this.tools = tools;
        hall = new GrowHall(tools);
    }

    /** The hall is seen, or it is on the way out of it. */
    boolean busy() {
        return hall.on();
    }

    /** From the fire of a camp. */
    void ask() {
        JsonObject o = new JsonObject();
        o.addProperty("open", true);
        send("growth", o);
    }

    /** Where the author lets them be seen by a fire. */
    boolean byFire() {
        return known != null && where.equals("fire");
    }

    /** A memory that can be used has come. */
    void memory(String kind) {
        if (known == null) return;
        title = "mce.play.skills.memory";
        line = "";
        fresh = kind;
        left = LONG;
    }

    @Override
    void on(JsonObject o) {
        Minecraft mc = Minecraft.getInstance();
        if (o.has("news")) {
            news(o);
            return;
        }
        if (!o.has("skills")) {
            if (o.has("in") && screen != null && mc.screen == screen) screen.inside(o.getAsJsonObject("in"));
            else if (o.has("in") && known != null) known.inside(o.getAsJsonObject("in"));
            return;
        }
        if (o.has("open")) {
            waiting = o;
            return;
        }
        where = GrowLook.string(o, "where", "place");
        known = new GrowLook(tools.text(), o);
    }

    /** A memory has faded, or one has kept the player alive. */
    private void news(JsonObject o) {
        if (known == null) return;
        boolean faded = o.get("news").getAsString().equals("faded");
        title = faded ? "mce.play.skills.faded" : "mce.play.skills.second";
        line = faded ? known.text(o.get("text").getAsString()) : "";
        fresh = GrowLook.string(o, "kind", "");
        left = LONG;
        if (faded) MceSounds.play(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8f, 0.5f);
    }

    @Override
    void off(JsonObject o) {
        reset();
        if (screen != null && Minecraft.getInstance().screen == screen) screen.onClose();
        screen = null;
    }

    @Override
    void reset() {
        known = null;
        waiting = null;
        left = 0;
        hall.shut();
    }

    @Override
    void placed(CameraPlacedEvent e) {
        hall.step();
        hall.camera(e);
    }

    @Override
    boolean instead() {
        return hall.on();
    }

    @Override
    void world(RenderLevelStageEvent e) {
        hall.render(e);
    }

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        hall.fov(e);
    }

    @Override
    void fog(ViewportEvent.RenderFog e) {
        hall.fog(e);
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        Minecraft mc = Minecraft.getInstance();
        if (waiting != null && (free || mc.screen instanceof CampScreen)) {
            GrowLook look = new GrowLook(tools.text(), waiting);
            if (look.look.equals("wing")) hall.open(look);
            screen = new GrowScreen(look, place(look));
            waiting = null;
            mc.setScreen(screen);
        }
        if (left > 0 && free) {
            if (left == LONG && title.endsWith("memory")) MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 0.8f);
            left--;
        }
        downWas = down;
        down += (Math.max(tools.taken().getAsInt(), event.getAsInt() - 14) - down) * (left == LONG || left == 0 ? 1 : 0.3f);
        fireWas = fire;
        fire = Math.clamp(fire + (free && at(mc, p) ? 0.15f : -0.2f), 0, 1);
    }

    /** Whether the player looks at something their skills can be opened with. */
    private boolean at(Minecraft mc, LocalPlayer p) {
        if (known == null || where.equals("story") || !(mc.hitResult instanceof BlockHitResult hit)) return false;
        var s = mc.level.getBlockState(hit.getBlockPos());
        if (StillBowl.is(s)) return !p.isShiftKeyDown();
        return byFire()
                && p.getMainHandItem().isEmpty()
                && s.is(BlockTags.CAMPFIRES) && s.getValue(CampfireBlock.LIT);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof GrowScreen)) hall.veil(g);
        if (mc.screen != null) return;
        float at = net.minecraft.util.Mth.lerp(partial, fireWas, fire);
        if (at > 0.02f)
            Keys.row(
                    g,
                    mc.font,
                    g.guiWidth() / 2,
                    g.guiHeight() / 2 + 22,
                    at,
                    List.of(new Keys.Does(mc.options.keyUse, I18n.get("mce.play.skills.open"))));
        if (left <= 0 || known == null) return;
        float a = Math.min(1, Math.min(left, LONG - left + 1) / 10f);
        JsonObject kind = known.kind(fresh);
        String words = I18n.get(title),
                name =
                        !line.isEmpty() || fresh.isEmpty()
                                ? line
                                : known.text(kind.get("name").getAsString());
        int w = Math.max(Ui.ink(mc.font, words), Ui.ink(mc.font, name)) + 38, x = (g.guiWidth() - w) / 2,
                y = 18 + Math.round(net.minecraft.util.Mth.lerp(partial, downWas, down));
        Game.slip(g, x, y, x + w, y + 30, a);
        if (a > 0.5f) g.renderItem(GrowCard.item(kind), x + 8, y + 7);
        Game.words(g, mc.font, words, x + 29, y + 6, Ui.text(Game.text(), a));
        Game.words(g, mc.font, name, x + 29, y + 16, Ui.text(0xFF000000 | GlassPaint.tone(known.color(fresh), 0.7), a));
    }

    private GrowPlace place(GrowLook look) {
        return switch (look.look) {
            case "wing" -> hall;
            case "own" -> new GrowOwn(look);
            default -> new GrowFlat(look);
        };
    }
}
