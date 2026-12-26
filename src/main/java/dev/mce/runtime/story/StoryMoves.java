package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Enums;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Players who go in another way than usual (D69): wounded, on all fours, with a burden. It begins when the scene
 * that asked for it is over and lasts until they come to the place or an action ends it. Part of {@link StoryProgress}.
 */
public final class StoryMoves {
    private static final ResourceLocation SLOW = ResourceLocation.fromNamespaceAndPath("mce", "story_move");
    /** The place may be on a step or a stair. */
    private static final double HIGH = 3;

    private static final class Item {
        private final Action.Move what;
        private final String where;
        private ResourceKey<Level> level;
        private Vec3 to;
        private boolean begun;

        private Item(Action.Move what, String where) {
            this.what = what;
            this.where = where;
        }
    }

    private final Map<UUID, Item> all = new HashMap<>();
    private boolean dirty;

    void start(ServerPlayer p, Action.Move m, String where) {
        all.put(p.getUUID(), new Item(m, where));
        slow(p, 1);
        dirty = true;
        // known before the scene ends, so that not one frame between them is seen
        if (MceServices.get().scenes().watching(p.getUUID()).isPresent())
            MceNetwork.send(p, on(p, all.get(p.getUUID())));
    }

    /** @param blend how long the camera flies back */
    void stop(ServerPlayer p, int blend) {
        if (all.remove(p.getUUID()) == null) return;
        slow(p, 1);
        everyone(p, off(p, blend));
        dirty = true;
    }

    void tick(MinecraftServer server) {
        for (UUID who : List.copyOf(all.keySet())) { // what is run at the end may begin another
            ServerPlayer p = server.getPlayerList().getPlayer(who);
            Item i = all.get(who);
            if (p == null || i == null || p.isDeadOrDying()) continue;
            if (MceServices.get().scenes().watching(who).isPresent()) continue;
            if (!i.begun) begin(p, i);
            slow(p, i.what.speed()); // a new body after death has none
            if (i.to == null || i.level != p.level().dimension()) continue;
            Vec3 way = i.to.subtract(p.position());
            if (way.horizontalDistance() > i.what.to().get().radius() || Math.abs(way.y) > HIGH) continue;
            stop(p, i.what.blend());
            Actions.run(p, i.what.then(), i.where);
        }
    }

    private void begin(ServerPlayer p, Item i) {
        i.begun = true;
        if (i.to == null && i.what.to().isPresent()) { // from where the scene has left the player
            Action.To to = i.what.to().get();
            Travel.spot(p, to.pos(), to.anchor()).ifPresent(s -> {
                i.to = s.pos();
                i.level = s.level().dimension();
            });
        }
        dirty = true;
        everyone(p, on(p, i));
    }

    private static void slow(ServerPlayer p, double speed) {
        var a = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (a == null) return;
        AttributeModifier now = a.getModifier(SLOW);
        if (now == null ? speed == 1 : now.amount() == speed - 1) return;
        a.removeModifier(SLOW);
        if (speed != 1)
            a.addTransientModifier(
                    new AttributeModifier(SLOW, speed - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static KitPayloads.Move on(ServerPlayer p, Item i) {
        Action.Move m = i.what;
        boolean here = i.to != null && i.level == p.level().dimension();
        return new KitPayloads.Move(
                p.getId(),
                true,
                m.gait().map(ResourceLocation::toString),
                m.idle().map(ResourceLocation::toString),
                m.perspective() == Enums.Perspective.THIRD,
                m.blend(),
                m.run(),
                m.jump(),
                here ? Optional.of(i.to) : Optional.empty(),
                m.text());
    }

    private static KitPayloads.Move off(ServerPlayer p, int blend) {
        Optional<String> no = Optional.empty();
        return new KitPayloads.Move(p.getId(), false, no, no, false, blend, true, true, Optional.empty(), no);
    }

    private static void everyone(ServerPlayer p, KitPayloads.Move m) {
        MceNetwork.send(p, m);
        for (ServerPlayer other : p.serverLevel().players())
            if (other != p && other.distanceToSqr(p) < 160 * 160) MceNetwork.send(other, m);
    }

    public void onStartTracking(PlayerEvent.StartTracking e) {
        Item i = all.get(e.getTarget().getUUID());
        if (i != null && i.begun && e.getTarget() instanceof ServerPlayer p && e.getEntity() instanceof ServerPlayer to)
            MceNetwork.send(to, on(p, i));
    }

    /** After a login, a death or a change of the world the player is another one for the client. */
    public void again(ServerPlayer p) {
        Item i = all.get(p.getUUID());
        if (i != null) i.begun = false;
    }

    void forget(ServerPlayer p, String story) {
        Item i = all.get(p.getUUID());
        if (i != null && StoryWorld.story(i.where).equals(story)) stop(p, 0);
    }

    public boolean moves(UUID who) {
        return all.containsKey(who);
    }

    void clear() {
        all.clear();
        dirty = false;
    }

    boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    JsonArray save() {
        JsonArray out = new JsonArray();
        all.forEach((who, i) -> Action.CODEC
                .encodeStart(JsonOps.INSTANCE, i.what)
                .result()
                .ifPresent(what -> {
                    JsonObject o = new JsonObject();
                    o.addProperty("player", who.toString());
                    o.addProperty("where", i.where);
                    o.add("move", what);
                    if (i.to != null) {
                        o.addProperty("level", i.level.location().toString());
                        o.addProperty("x", i.to.x);
                        o.addProperty("y", i.to.y);
                        o.addProperty("z", i.to.z);
                    }
                    out.add(o);
                }));
        return out;
    }

    void load(JsonArray from) {
        for (JsonElement e : from) {
            JsonObject o = e.getAsJsonObject();
            Action.CODEC.parse(JsonOps.INSTANCE, o.get("move")).result().ifPresent(what -> {
                if (!(what instanceof Action.Move m)) return;
                Item i = new Item(m, o.get("where").getAsString());
                if (o.has("level")) {
                    i.level = ResourceKey.create(
                            Registries.DIMENSION,
                            ResourceLocation.parse(o.get("level").getAsString()));
                    i.to = new Vec3(
                            o.get("x").getAsDouble(),
                            o.get("y").getAsDouble(),
                            o.get("z").getAsDouble());
                }
                all.put(UUID.fromString(o.get("player").getAsString()), i);
            });
        }
    }
}
