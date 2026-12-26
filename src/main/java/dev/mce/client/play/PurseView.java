package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.client.ui.Cuboids;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.play.Fragments;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** The purse (D168): fragments fly to the player, and a plate in the corner counts them. */
final class PurseView extends PlayView {
    static final int HIGH = 20;
    private static final ResourceLocation PLATE =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/purse/plate.png");
    private static final int LONG = 120, FLIES = 13, STAYS = 90, MOST = 12;

    /** One on its way to the player; {@code age} may be less than 0: it has not set out yet. */
    private static final class Flight {
        final Vec3 from;
        final int worth, turn;
        int age;

        Flight(Vec3 from, int worth, int age) {
            this.from = from;
            this.worth = worth;
            this.age = age;
            turn = from.hashCode() & 255;
        }
    }

    private final List<Flight> flights = new ArrayList<>();
    private boolean on;
    /** What the plate says now, and what was added since it came. */
    private int total, added, left, notes;

    /** The picture of the thing goes by how many there are. */
    static void looks() {
        ItemProperties.register(
                Fragments.item(),
                ResourceLocation.fromNamespaceAndPath("mce", "many"),
                (s, level, who, seed) -> s.getCount() / 64f);
    }

    boolean there() {
        return on;
    }

    /** The bag of the mod has the plate itself; that of the game gets it here. */
    void listen(IEventBus bus) {
        bus.addListener(ScreenEvent.Init.Post.class, e -> {
            if (on && e.getScreen() instanceof InventoryScreen s)
                e.addListener(new PurseButton(s.getGuiLeft() + s.getXSize() / 2, s.getGuiTop() + s.getYSize() + 6));
        });
    }

    @Override
    void on(JsonObject o) {
        on = true;
        if (!o.has("gain")) {
            total = o.get("total").getAsInt();
            return;
        }
        int gain = o.get("gain").getAsInt();
        if (left == 0) {
            added = notes = 0;
            total = o.get("total").getAsInt() - gain;
        }
        left = STAYS;
        List<Vec3> from = points(o, "from");
        if (from.isEmpty()) {
            come(gain);
            return;
        }
        int many = Math.min(MOST, Math.max(from.size(), Math.min(gain, 3)));
        for (int i = 0; i < many; i++)
            flights.add(new Flight(from.get(i % from.size()), gain / many + (i < gain % many ? 1 : 0), -2 * i));
    }

    private void come(int many) {
        total += many;
        added += many;
        left = STAYS;
        float pitch = many < 0 ? 0.7f : Math.min(2, 0.95f + 0.09f * notes++);
        Minecraft.getInstance()
                .getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, pitch, 0.7f));
    }

    @Override
    void off(JsonObject o) {
        reset();
    }

    @Override
    void reset() {
        on = false;
        flights.clear();
        left = 0;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (left > 0) left--;
        for (Flight f : List.copyOf(flights))
            if (++f.age >= FLIES) {
                flights.remove(f);
                come(f.worth);
            }
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (flights.isEmpty() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = e.getCamera().getPosition();
        Vec3 to = mc.player.getPosition(partial).add(0, mc.player.getBbHeight() * 0.62, 0);
        PoseStack pose = e.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        for (Flight f : flights) {
            float t = Mth.clamp((f.age + partial) / FLIES, 0, 1), size = 0.42f * (1 - 0.55f * t * t);
            Vec3 at = way(f, to, t).subtract(eye);
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(Axis.YP.rotationDegrees(f.turn + t * 420));
            pose.mulPose(Axis.XP.rotationDegrees(25 + t * 160));
            pose.scale(size, size, size);
            ScatterView.stack(new ItemStack(Fragments.item()), pose, buffers, LightTexture.pack(13, 13));
            pose.popPose();
        }
        buffers.endBatch();
        BeamLight l = new BeamLight(pose, buffers.getBuffer(Cuboids.shine()), eye, 0);
        for (Flight f : flights)
            for (int i = 0; i < 7; i++) { // what stays behind it in the air
                float t = Mth.clamp((f.age + partial) / FLIES, 0, 1) - i * 0.045f;
                if (t > 0) l.mote(way(f, to, t), 1.3f - i * 0.13f, 0xCFF3E8, 0.75f - i * 0.1f);
            }
        buffers.endBatch(Cuboids.shine());
    }

    /** First up, then faster and faster to the player. */
    private static Vec3 way(Flight f, Vec3 to, float t) {
        float in = t * t * (1.6f - 0.6f * t);
        return f.from.add(0, 0.3, 0).lerp(to, in).add(0, Mth.sin(t * Mth.PI) * 0.45, 0);
    }

    // --- the plate ---

    @Override
    void render(GuiGraphics g, float partial) {
        if (!on || left <= 0) return;
        float a = Mth.clamp(Math.min((left - partial) / 12, (STAYS - left + partial + 2) / 5), 0, 1);
        if (!flights.isEmpty()) a = 1;
        Font font = Minecraft.getInstance().font;
        int w = wide(font, total), x = g.guiWidth() - 10 - w, y = g.guiHeight() - HIGH - 8;
        plate(g, font, x, y, w, total, a);
        if (added == 0) return;
        String s = (added > 0 ? "+" : "") + added;
        Game.words(g, font, s, x - font.width(s) - 5, y + 6, Ui.fade(added > 0 ? 0xFFBFF0DC : 0xFFE8B0A0, a));
    }

    static int wide(Font font, int many) {
        return Math.min(LONG, Math.max(20, font.width(String.valueOf(many))) + 18 + 28);
    }

    /** How many there are, on a plate of any width. */
    static void plate(GuiGraphics g, Font font, int x, int y, int w, int many, float a) {
        int l = w / 2, r = w - l;
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, a);
        g.blit(PLATE, x, y, 0, 0, l, HIGH, LONG, HIGH);
        g.blit(PLATE, x + l, y, LONG - r, 0, r, HIGH, LONG, HIGH);
        g.setColor(1, 1, 1, 1);
        if (a < 0.1f) return;
        String s = String.valueOf(many);
        int from = x + (w - font.width(s) - 18) / 2;
        g.setColor(a, a, a, a);
        g.renderItem(new ItemStack(Fragments.item()), from - 1, y + 2);
        g.setColor(1, 1, 1, 1);
        Game.words(g, font, s, from + 18, y + 6, Ui.fade(0xFFF1F4EE, a));
    }
}
