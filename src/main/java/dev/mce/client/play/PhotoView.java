package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** A camera in the hands (D85, D173): look through it, turn the wheel to come nearer, click to take the picture. */
final class PhotoView extends PlayView {
    private static final ResourceLocation ITEM = ResourceLocation.fromNamespaceAndPath("mce", "camera");

    private record Subject(String id, String npc, Vec3 pos, double far) {}

    private final PlayTools tools;
    private final ClueBook book;
    private final KeyMapping key;
    private final KeyHints hints;
    private final List<Subject> subjects = new ArrayList<>();
    private final Set<String> taken = new LinkedHashSet<>();
    private final PhotoFinder finder;
    private final PhotoPrint print;
    private boolean can, up, shoot;
    private float zoom = 1, near = 1, nearWas = 1, raised, raisedWas;
    private int nothing, again, since = 100;

    PhotoView(PlayTools tools, ClueBook book, KeyMapping key, KeyHints hints) {
        this.tools = tools;
        this.book = book;
        this.key = key;
        this.hints = hints;
        finder = new PhotoFinder(book.photos);
        print = new PhotoPrint(book);
    }

    boolean up() {
        return up;
    }

    @Override
    void on(JsonObject o) {
        if (!can) hints.show(key, "mce.play.photo", Minecraft.getInstance().options.keyAttack, "mce.play.photo.take");
        can = true;
        subjects.clear();
        taken.clear();
        o.getAsJsonArray("taken").forEach(t -> taken.add(t.getAsString()));
        JsonArray all = o.has("subjects") ? o.getAsJsonArray("subjects") : new JsonArray(),
                at = o.getAsJsonArray("places");
        for (int i = 0; i < all.size(); i++) {
            JsonObject s = all.get(i).getAsJsonObject();
            JsonArray p = at.get(i).getAsJsonArray();
            subjects.add(new Subject(
                    s.get("id").getAsString(),
                    s.has("npc") ? s.get("npc").getAsString() : null,
                    p.isEmpty() ? null : vec(p),
                    s.has("far") ? s.get("far").getAsDouble() : 14));
        }
    }

    @Override
    void off(JsonObject o) {
        can = false;
        subjects.clear();
        taken.clear();
    }

    @Override
    void reset() {
        can = up = shoot = false;
        zoom = 1;
        print.clear();
    }

    /** Whoever holds a camera can always look through it. */
    private static boolean held() {
        ItemStack s = Minecraft.getInstance().player.getMainHandItem();
        return BuiltInRegistries.ITEM.getKey(s.getItem()).equals(ITEM);
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        while (key.consumeClick()) if (can && free) raise(!up);
        if (up && (!free || !can && !held() || Minecraft.getInstance().options.getCameraType() != CameraType.FIRST_PERSON)) raise(false);
        nearWas = near;
        raisedWas = raised;
        near += ((up ? zoom : 1) - near) * 0.4f;
        raised += ((up ? 1 : 0) - raised) * 0.45f;
        since++;
        print.tick();
        finder.tick(up && subjects.stream().anyMatch(s -> !taken.contains(s.id) && seen(Minecraft.getInstance(), s)));
        if (nothing > 0) nothing--;
        if (again > 0) again--;
    }

    private void raise(boolean on) {
        up = on;
        zoom = on ? 1.3f : 1;
        if (on) {
            Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
            print.clear();
            hints.reset(); // the words would lie over the glass
        }
        sound(on ? 1 : 0.8f);
    }

    private static void sound(float pitch) {
        Minecraft.getInstance()
                .getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.SPYGLASS_USE, pitch, 0.8f));
    }

    @Override
    void use(InputEvent.InteractionKeyMappingTriggered e) {
        boolean turn = e.isUseItem() && e.getHand() == InteractionHand.MAIN_HAND && held();
        if (!up && !turn) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        if (turn) raise(!up);
        if (!e.isAttack() || again > 0) return;
        shoot = true;
        again = 16;
    }

    void onWheel(InputEvent.MouseScrollingEvent e) {
        if (!up) return;
        zoom = (float) Mth.clamp(
                zoom * Math.pow(1.15, e.getScrollDeltaY()), PhotoFinder.NEAR, PhotoFinder.FAR);
        e.setCanceled(true);
    }

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        double n = Mth.lerp(e.getPartialTick(), nearWas, near);
        if (n > 1.001) e.setFOV(e.getFOV() / n);
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (!shoot || e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        shoot = false;
        since = 0;
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_STONECUTTER_TAKE_RESULT, 1.7f, 0.9f));
        List<String> seen = subjects.stream()
                .filter(s -> !taken.contains(s.id) && seen(mc, s))
                .map(Subject::id)
                .toList();
        JsonObject o = new JsonObject();
        JsonArray ids = new JsonArray();
        for (String id : seen) {
            NativeImage image = PhotoStore.take();
            book.photos.keep(id, image);
            ids.add(id);
        }
        if (seen.isEmpty()) nothing = 40;
        else print.show(seen.getLast());
        if (!can) return; // the story asks for nothing
        o.add("ids", ids);
        send("photo", o);
    }

    /** In the middle of the frame, near enough, and nothing stands before it. */
    private boolean seen(Minecraft mc, Subject s) {
        Vec3 at = s.pos;
        if (s.npc != null) {
            at = mc
                    .level
                    .getEntitiesOfClass(
                            NpcEntity.class,
                            mc.player.getBoundingBox().inflate(s.far),
                            n -> n.npcId()
                                    .filter(id -> id.toString().equals(s.npc))
                                    .isPresent())
                    .stream()
                    .findFirst()
                    .map(n -> n.position().add(0, n.getBbHeight() * 0.7, 0))
                    .orElse(null);
        }
        Vec3 eye = mc.player.getEyePosition();
        if (at == null || at.distanceTo(eye) > s.far) return false;
        Projection.Spot spot = tools.screen().of(200, 200, at);
        if (spot.behind() || Math.abs(spot.x()) > 62 || Math.abs(spot.y()) > 72) return false;
        HitResult hit =
                mc.level.clip(new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(at) < 1.3;
    }

    @Override
    void render(GuiGraphics g, float partial) {
        float r = Mth.lerp(partial, raisedWas, raised);
        if (r > 0.02f)
            finder.draw(
                    g,
                    r > 0.98f ? 1 : r,
                    Mth.lerp(partial, nearWas, near),
                    since + partial,
                    subjects.stream().map(Subject::id).toList(),
                    taken);
        print.draw(g, partial);
        if (nothing > 0 && up)
            Ui.centered(
                    g,
                    Minecraft.getInstance().font,
                    I18n.get("mce.photo.nothing"),
                    g.guiWidth() / 2f,
                    g.guiHeight() * (0.5f + PhotoFinder.SHARE / 2) - 18,
                    Ui.text(Ui.text(), Math.min(1, nothing / 8f)));
    }
}
