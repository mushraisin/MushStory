package dev.mce.runtime.authoring;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.model.Action;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.Grow;
import dev.mce.data.model.Hero;
import dev.mce.data.model.Party;
import dev.mce.data.model.Reel;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.play.HeroStands;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * An author looks at one action as it is in the form, saved or not (D93). It runs for them alone as a story of its
 * own, so that everything it began, changed or put up is taken back when they return to the editor.
 */
public final class TryOut {
    private static final String STORY = "mce_try", WHERE = STORY + ":look";

    private TryOut() {}

    /** @return what to say to the author; {@code mce.editor.try.goes} when it runs */
    static String begin(ServerPlayer p, JsonObject body) {
        var parsed = Action.CODEC.parse(JsonOps.INSTANCE, body.get("try"));
        if (parsed.error().isPresent())
            return "mce.editor.error:" + parsed.error().get().message();
        end(p);
        Action a = parsed.result().orElseThrow();
        if (a instanceof Hero.Heroes h && h.on()) look(p, h, body.get("story").getAsString());
        else if (a instanceof Grow.Skills g && g.on()) skills(p, g);
        else {
            people(p, body.getAsJsonObject("try"));
            Actions.run(p, List.of(a), WHERE);
        }
        return "mce.editor.try.goes";
    }

    /** The window of the skills with some memories to try. */
    private static void skills(ServerPlayer p, Grow.Skills g) {
        List<Action> all = new ArrayList<>(List.of(g));
        Grow.Skills whole = g.whole();
        for (int i = 0; i < whole.skills().size(); i++) {
            var picture = ResourceLocation.fromNamespaceAndPath("mce", "mce/pictures/comic_" + (i % 3 + 1) + ".png");
            String kind = whole.kinds().get(i % whole.kinds().size()).id();
            String text = whole.skills().get(i).name();
            all.add(new Reel.Moment(text, Optional.of(picture), 0, Optional.of(kind), Optional.empty()));
        }
        all.add(new Grow.Open(List.of()));
        Actions.run(p, all, WHERE);
    }

    /** A talk is tried: whoever has no place in the world yet stands before the author until the editor is opened. */
    static void talk(ServerPlayer p, DialogueDef d) {
        end(p);
        people(p, Party.around(d));
    }

    private static void people(ServerPlayer p, JsonObject action) {
        List<ResourceLocation> all = new ArrayList<>();
        for (var e : action.entrySet())
            if (e.getValue() instanceof JsonPrimitive v && v.isString())
                all.add(ResourceLocation.tryParse(v.getAsString()));
        people(p, all);
    }

    /** Whoever it is about and who is not around comes for as long as the author looks. */
    private static void people(ServerPlayer p, List<ResourceLocation> all) {
        var npcs = MceServices.get().npcs();
        var known = MceServices.get().stories().current().npcs();
        List<ResourceLocation> come = all.stream()
                .filter(id -> id != null && known.containsKey(id))
                .filter(id -> npcs.find(p, id, 48).isEmpty())
                .toList();
        float turn = p.getYRot() * Mth.DEG_TO_RAD;
        Vec3 ahead = new Vec3(-Mth.sin(turn), 0, Mth.cos(turn)), side = new Vec3(-ahead.z, 0, ahead.x);
        for (int i = 0; i < come.size(); i++) { // half a ring, the first of them in the middle
            double angle = Math.min(0.55, 2.4 / come.size()) * ((i + 1) / 2) * (i % 2 == 0 ? 1 : -1);
            Vec3 at = p.position()
                    .add(ahead.scale(3.6 * Math.cos(angle)))
                    .add(side.scale(3.6 * Math.sin(angle)));
            float back = p.getYRot() + 180 + (float) Math.toDegrees(angle);
            npcs.spawn(p.serverLevel(), come.get(i), ground(p.serverLevel(), at), back).passing = p.getUUID();
        }
    }

    private static Vec3 ground(ServerLevel level, Vec3 at) {
        BlockPos.MutableBlockPos b = BlockPos.containing(at).above(3).mutable();
        for (int i = 0; i < 40; i++, b.move(0, -1, 0)) {
            boolean stands = !level.getBlockState(b.below())
                    .getCollisionShape(level, b.below())
                    .isEmpty();
            boolean room = level.getBlockState(b).getCollisionShape(level, b).isEmpty()
                    && level.getBlockState(b.above())
                            .getCollisionShape(level, b.above())
                            .isEmpty();
            if (stands && room) return new Vec3(at.x, b.getY(), at.z);
        }
        return at;
    }

    /** Also when the author leaves the game. */
    public static void end(ServerPlayer p) {
        var s = MceServices.get();
        for (ServerLevel level : p.server.getAllLevels()) {
            List<NpcEntity> passing = new ArrayList<>();
            for (Entity e : level.getAllEntities())
                if (e instanceof NpcEntity n && p.getUUID().equals(n.passing)) passing.add(n);
            passing.forEach(Entity::discard);
        }
        s.progress().forget(p, STORY);
        s.progress().own("heroes").again(p); // the picture was borrowed from it
    }

    private static void look(ServerPlayer p, Hero.Heroes h, String story) {
        List<JsonElement> all = new ArrayList<>();
        StoryRegistry r = MceServices.get().stories().current();
        for (FileKind k : List.of(FileKind.DIALOGUE, FileKind.QUEST, FileKind.TRIGGER, FileKind.SCENE))
            EditorService.defs(r, k).forEach((id, def) -> {
                if (h.cast().isEmpty() && id.getNamespace().equals(story)) all.add(EditorService.encode(k, def));
            });
        JsonObject o = HeroStands.look(p, h, HeroStands.cast(all));
        MceNetwork.send(p, new PlayPayloads.Told("heroes", true, o.toString()));
    }
}
