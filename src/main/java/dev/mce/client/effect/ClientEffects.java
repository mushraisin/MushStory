package dev.mce.client.effect;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.client.anim.ClientAnims;
import dev.mce.client.dialogue.Faces;
import dev.mce.data.model.Contact;
import dev.mce.data.model.EffectDef;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.Grip;
import dev.mce.runtime.anim.Touches;
import dev.mce.runtime.net.EffectPayloads;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.EffectMath;
import dev.mce.runtime.timeline.Place;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Effects on this client (D61): what the stories have, those that go on in the world, and those of a scene. */
public final class ClientEffects {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Effects");
    /** Counts places from the world itself: forward is +x, right is +z. */
    private static final AnchorFrame WORLD = new AnchorFrame(0, 0, 0, -90);

    /** One in the world. {@code trail} remembers where it was, for what it left behind. */
    private record Going(EffectPayloads.Show show, EffectDef def, long start, Trail trail) {}

    /** What the scene that plays shows now. */
    public interface OfScene {
        void draw(Sink sink, float partial);
    }

    public interface Sink {
        /**
         * @param age ticks since it began
         * @param now where it is; the {@code trail} learns it
         */
        void add(TrackKey.Effect key, double age, Place now, Trail trail, AnchorFrame frame);
    }

    private final ClientAnims anims;
    private final EffectPainter painter;
    private final List<Going> going = new ArrayList<>();
    private Map<ResourceLocation, EffectDef> defs = Map.of();
    private OfScene scene = (sink, partial) -> {};
    private Function<NpcEntity, Optional<String>> auras = npc -> Optional.empty();
    private long ticks;

    public ClientEffects(ClientAnims anims, Faces pictures) {
        this.anims = anims;
        anims.marks.effects = (effect, who, at) ->
                onShow(new EffectPayloads.Show(effect.toString(), who.getId(), at.map(c -> c.id), Vec3.ZERO, 0, 0, 1));
        this.painter = new EffectPainter(pictures);
    }

    public void onShaders(RegisterShadersEvent e) {
        painter.onShaders(e);
    }

    public void onAsked(EffectEvent e) {
        e.answer(defs.get(e.effect()));
    }

    public void ofScene(OfScene scene) {
        this.scene = scene;
    }

    public void onTable(EffectPayloads.Table p) {
        Map<ResourceLocation, EffectDef> next = new HashMap<>();
        JsonObject o = JsonParser.parseString(ScenePayloads.gunzip(p.json())).getAsJsonObject();
        o.entrySet()
                .forEach(e -> EffectDef.CODEC
                        .parse(JsonOps.INSTANCE, e.getValue())
                        .resultOrPartial(error -> LOGGER.warn("Effect {}: {}", e.getKey(), error))
                        .ifPresent(def -> next.put(ResourceLocation.parse(e.getKey()), def)));
        defs = Map.copyOf(next);
    }

    public void onShow(EffectPayloads.Show p) {
        EffectDef def = defs.get(ResourceLocation.tryParse(p.effect()));
        if (def != null) going.add(new Going(p, def, ticks, new Trail()));
    }

    public void tick() {
        if (Minecraft.getInstance().isPaused()) return;
        ticks++;
        around();
        going.removeIf(g -> ticks - g.start > g.def.over(length(g)));
    }

    /** Which effect never leaves a character (D74). */
    public void auras(Function<NpcEntity, Optional<String>> auras) {
        this.auras = auras;
    }

    private void around() {
        if (Minecraft.getInstance().level == null) return;
        for (Entity one : Minecraft.getInstance().level.entitiesForRendering())
            if (one instanceof NpcEntity npc && npc.tickCount > 5) // by then it is known how big it is
            auras.apply(npc).ifPresent(effect -> {
                // the next one begins when nothing new comes out of the last
                boolean on = going.stream()
                        .anyMatch(g -> g.show.entity() == npc.getId()
                                && g.show.effect().equals(effect)
                                && ticks - g.start < length(g));
                Vec3 middle = new Vec3(0, npc.getBbHeight() / 2, 0);
                if (!on) onShow(new EffectPayloads.Show(effect, npc.getId(), Optional.empty(), middle, 0, 0, 1));
            });
    }

    public void reset() {
        going.clear();
        defs = Map.of();
    }

    private static int length(Going g) {
        return g.show.ticks() > 0 ? g.show.ticks() : g.def.ticks();
    }

    public void onRender(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        List<EffectMath.Dot> dots = new ArrayList<>();
        for (Going g : going) {
            double age = ticks + partial - g.start;
            where(g.show, partial).ifPresent(at -> g.trail.put(age, at));
            if (g.trail.isEmpty()) continue;
            EffectMath.dots(
                    new EffectMath.Run(
                            g.def, length(g), (int) g.start * 131 + g.show.entity(), g.show.scale(), g.trail::at),
                    age,
                    dots);
        }
        painter.add(dots, WORLD, e.getCamera());
        scene.draw(
                (key, age, now, trail, frame) -> {
                    EffectDef def = defs.get(key.effect());
                    if (def == null) return;
                    int length = key.ticks().orElse(def.ticks());
                    if (age > def.over(length)) return;
                    trail.put(age, now);
                    List<EffectMath.Dot> own = new ArrayList<>();
                    DoubleFunction<Place> where = trail::at;
                    EffectMath.dots(new EffectMath.Run(def, length, key.t() * 131 + 7, key.scale(), where), age, own);
                    painter.add(own, frame, e.getCamera());
                },
                partial);
        painter.draw(e.getPoseStack(), e.getCamera());
    }

    /** Empty when the one it is on is gone: what is in the air already goes on. */
    private Optional<Place> where(EffectPayloads.Show s, float partial) {
        V3 pos = new V3(s.pos().x, s.pos().y, s.pos().z);
        if (s.entity() < 0) return Optional.of(new Place(pos, Place.turn(new V3(0, s.yaw() + 90, 0))));
        Entity who = Minecraft.getInstance().level.getEntity(s.entity());
        if (who == null || who.isRemoved()) return Optional.empty();
        var p = who.getPosition(partial);
        V3 feet = new V3(p.x, p.y, p.z);
        float yaw = who instanceof LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : who.getYRot();
        Optional<Contact> at = s.at().flatMap(id ->
                Arrays.stream(Contact.values()).filter(c -> c.id.equals(id)).findFirst());
        Place on = new Place(feet, Place.turn(new V3(0, yaw + 90, 0)));
        if (at.isPresent() && who instanceof LivingEntity l) {
            float head = Mth.wrapDegrees(Mth.rotLerp(partial, l.yHeadRotO, l.yHeadRot) - yaw);
            on = Grip.of(
                    new Touches.Body(feet, yaw + 90, l.getViewXRot(partial), head, anims.pose(l, partial)), at.get());
        }
        return Optional.of(on.then(new Place(pos, Place.HERE.turn())));
    }
}
