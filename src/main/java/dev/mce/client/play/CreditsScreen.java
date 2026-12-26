package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Game;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The credits (D107): in a street at night the moth lights one lantern after another, and under each stands somebody. */
final class CreditsScreen extends ReelScreen {
    private static final int GROUND = 14, OUT = 14, NAME = GROUND + 27, HANGS = GROUND + 34, TALL = GROUND + 78;
    private static final int VIEW = 128, WIDEST = 92, BODY = 24, GAP = 44, GO = 46, STAY = 62, DUSK = 70;
    private static final double STAND = 8;

    /**
     * @param lamp the lantern over it
     * @param words where the words begin
     * @param who null: only words
     */
    private record Line(double lamp, int words, int rows, String role, String text, double stand, HeroFigure who) {}

    private final List<Line> lines = new ArrayList<>();
    private final BlockState lantern = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
    private final BlockState chain = Blocks.CHAIN.defaultBlockState();
    private final float[] lit;

    CreditsScreen(PlayTools tools, JsonObject o, Runnable done) {
        super(Component.translatable("mce.play.credits"), done);
        JsonArray all = o.has("lines") ? o.getAsJsonArray("lines") : new JsonArray();
        float pace = o.has("speed") ? o.get("speed").getAsFloat() : 1;
        JsonObject how = o.has("look") ? o.getAsJsonObject("look") : null;
        List<List<boolean[][]>> names = new ArrayList<>();
        int[] at = new int[all.size()];
        int x = VIEW / 2;
        for (int i = 0; i < all.size(); i++) {
            JsonObject l = all.get(i).getAsJsonObject();
            names.add(rows(text(tools, l, "name")));
            at[i] = x;
            x += (l.has("npc") ? BODY : 0) + Math.max(40, Relief.widest(names.get(i))) + GAP;
        }
        Relief r = new Relief(x + VIEW, TALL);
        r.ledge(GROUND + 3, 1);
        r.ledge(HANGS + 24, 2);
        r.ground(GROUND, OUT);
        for (int i = 0; i < all.size(); i++) {
            JsonObject l = all.get(i).getAsJsonObject();
            boolean npc = l.has("npc");
            var rows = names.get(i);
            int left = at[i] + (npc ? BODY : 0), wide = Math.max(40, Relief.widest(rows));
            double middle = (at[i] + left + wide) / 2.0, lamp = npc ? at[i] + BODY - 3 : middle;
            String role = text(tools, l, "role"), text = text(tools, l, "text");
            float begins = stops.isEmpty() ? 0 : end();
            float stays = (STAY + Math.min(200, (role.length() + text.length()) * 0.8f)) / pace;
            stops.add(new Stop(middle, begins, (i == 0 ? 20 : GO) / pace, stays));
            for (int k = 0; k < rows.size(); k++)
                write(
                        r,
                        rows.get(k),
                        left,
                        NAME - k * 13,
                        WallLook.carved(how),
                        stops.get(i).there() + 4 + k * 12);
            beam(r, (int) lamp);
            r.pillar(at[i] - GAP / 2 - 3, 5, HANGS + 24);
            HeroFigure who = !npc
                    ? null
                    : new HeroFigure(
                            tools,
                            new HeroCard(
                                    i,
                                    l.get("npc").getAsString(),
                                    "",
                                    "",
                                    Optional.ofNullable(l.get("move"))
                                            .map(m -> ResourceLocation.parse(m.getAsString())),
                                    Optional.empty(),
                                    Optional.empty(),
                                    null));
            lines.add(new Line(lamp, left, rows.size(), role, text, at[i] + 8, who));
        }
        if (stops.isEmpty()) stops.add(new Stop(VIEW / 2.0, 0, 1, 1));
        lit = new float[lines.size()];
        WallLook l = WallLook.of(how);
        stage = new WallStage(tools, r, l.wall(), l.letters(), l.frame(), new Vec3(VIEW / 2.0 - 70, HANGS + 14, 20));
        stage.moth.size = 0.7f;
        stage.dust.grain = 0.5f;
        stage.air = 1.5f;
        stage.things = this::street;
        MceSounds.play("night_in", 0.9f, 0.5f);
    }

    private static String text(PlayTools tools, JsonObject l, String field) {
        return l.has(field) ? tools.text().apply(l.get(field).getAsString()) : "";
    }

    /** A long name goes on two rows. */
    private static List<boolean[][]> rows(String name) {
        List<boolean[][]> out = new ArrayList<>();
        if (name.isEmpty()) return out;
        var font = Minecraft.getInstance().font;
        String row = "";
        for (String word : name.split(" ")) {
            String more = row.isEmpty() ? word : row + " " + word;
            if (font.width(more) > WIDEST && !row.isEmpty() && out.isEmpty()) {
                out.add(Relief.word(row));
                row = word;
            } else row = more;
        }
        out.add(Relief.word(row));
        return out;
    }

    /** Wood that comes out of the wall and carries a lantern. */
    private static void beam(Relief r, int x) {
        for (int y = 0; y < 3; y++)
            for (int k = -1; k < 1; k++) {
                int i = r.at(x + k, HANGS + 17 + y);
                r.out[i] = (float) (STAND - 0.5);
                r.kind[i] = Relief.FRAME;
            }
    }

    @Override
    void paint(GuiGraphics g, float dt, int i) {
        float gone = Mth.clamp((time - end()) / DUSK, 0, 1);
        List<WallStage.Lamp> lamps = new ArrayList<>();
        for (int k = 0; k < lit.length; k++) {
            boolean burns =
                    time > stops.get(k).there() && gone < 0.25f + 0.1f * (lit.length - 1 - k) || lit.length == 0;
            if (burns && lit[k] == 0) MceSounds.play(SoundEvents.FLINTANDSTEEL_USE, 1.3f, 0.25f);
            lit[k] = Mth.clamp(lit[k] + (burns ? dt * 2.5f : -dt * 2), 0, 1);
            float flicker = 0.94f + 0.06f * Mth.sin(time * 0.4f + k * 2);
            lamps.add(new WallStage.Lamp(new Vec3(lines.get(k).lamp, HANGS + 3, STAND), 3.4f * lit[k] * flicker));
        }
        stage.lamps = lamps;
        stage.letters = 1 - gone;
        stage.moth.power = Math.max(0.05f, 0.65f - gone * 0.8f);
        fly(dt, i);
        double away = WallStage.away(VIEW, width, height), fx = focus();
        Stop s = stops.get(i);
        double slow = Mth.clamp((time - s.begins()) / (s.goes() + s.stays()), 0, 1), y = GROUND + 27;
        stage.aim(
                new Vec3(fx - 8 + 12 * slow, y + 2 + gone * 6, away * (1 + 0.2 * gone)),
                new Vec3(fx + 1, y + gone * 10, 0),
                width,
                height);
        stage.draw(g, time);
        if (i < lines.size()) told(g, lines.get(i), reads(s));
        veil(g, Mth.clamp(gone * 2.2f - 1.1f, 0, 1));
        if (gone >= 1) onClose();
    }

    private void told(GuiGraphics g, Line l, float alpha) {
        Vec3 over = stage.seen(new Vec3(l.words, NAME + 3, 1)),
                below = stage.seen(new Vec3(l.words, NAME - 13 * l.rows, 1));
        int most = Math.max(120, width - (int) over.x - 16);
        words(g, l.role, (int) over.x, (int) over.y - 10, most, false, Game.soft(), alpha);
        words(g, l.text, (int) over.x, (int) below.y + 2, most, false, Game.bright(), alpha);
    }

    private void fly(float dt, int i) {
        if (lines.isEmpty()) return;
        double t = time, k = ease((t - stops.get(i).begins()) / stops.get(i).goes()), moving = i == 0 ? 0 : moving(i);
        double from = i == 0 ? lines.get(0).lamp - 60 : lines.get(i - 1).lamp;
        Vec3 goal = new Vec3(Mth.lerp(k, from, lines.get(i).lamp) + 7, HANGS + 7, STAND + 3);
        goal = goal.add(Math.sin(t * 0.09) * 1.2, Math.sin(t * 0.19) * 1.1 - moving * 5, moving * 8);
        Vec3 at = stage.moth.at().scale(1 / WallStage.BLOCK).lerp(goal, 1 - Math.exp(-dt * 6));
        stage.moth.step(dt, WallStage.real(at), Vec3.ZERO, k < 0.95 ? -78 : -100, 14);
    }

    /** The people and the lanterns, as big as in the world. */
    private void street(Vec3 eye, PoseStack pose, MultiBufferSource.BufferSource to) {
        double fx = focus();
        var blocks = Minecraft.getInstance().getBlockRenderer();
        for (int k = 0; k < lines.size(); k++) {
            Line l = lines.get(k);
            if (Math.abs(l.lamp - fx) > VIEW) continue;
            int light = LightTexture.pack(Math.round(1 + 13 * lit[k]), 0);
            for (int n = 0; n < 2; n++) {
                pose.pushPose();
                Vec3 at = WallStage.real(new Vec3(l.lamp - 8, HANGS + n * 16, STAND - 8))
                        .subtract(eye);
                pose.translate(at.x, at.y, at.z);
                blocks.renderSingleBlock(
                        n == 0 ? lantern : chain,
                        pose,
                        to,
                        n == 0 && lit[k] > 0.5f ? LightTexture.FULL_BRIGHT : light,
                        OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
            if (l.who == null) continue;
            l.who.put(WallStage.real(new Vec3(l.stand, GROUND, STAND)), -14, -20, 2);
            l.who.draw(eye, pose, to, light);
        }
        to.endBatch();
    }

    @Override
    public void removed() {
        super.removed();
        for (Line l : lines) if (l.who != null) l.who.gone();
    }
}
