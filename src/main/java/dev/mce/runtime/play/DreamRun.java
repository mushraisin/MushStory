package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Action;
import dev.mce.data.model.Dream;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Travel;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** Falls asleep, is somewhere else, wakes up where it began (D97). */
final class DreamRun extends OwnRun<Dream> {
    private static final ResourceLocation MOD = ResourceLocation.fromNamespaceAndPath("mce", "dream");
    /** How long the eyes need to close; as in the view of the client. */
    static final int CLOSE = 18;

    private static final int DEEP = 14;

    private enum Now {
        CLOSING,
        THERE,
        WAKING
    }

    private record Bed(ResourceLocation level, Vec3 at, float yaw, float pitch) {}

    private Now now = Now.CLOSING;
    private int age, left;
    private Bed bed;
    private Vec3 start;

    DreamRun(Dream what) {
        super(what);
        left = (int) Math.round(what.seconds() * 20);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        o.addProperty("now", now.ordinal());
        return true;
    }

    private void say(ServerPlayer p, String what) {
        JsonObject o = new JsonObject();
        o.addProperty(what, true);
        MceNetwork.send(p, new PlayPayloads.Told("dream", true, o.toString()));
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (p.isDeadOrDying()) return true;
        age++;
        switch (now) {
            case CLOSING -> {
                if (age < CLOSE) return true;
                fallAsleep(p);
                now = Now.THERE;
                told = null;
            }
            case THERE -> {
                rules(p, true);
                if (start == null) start = p.position();
                if (what.elsewhere() && lost(p)) {
                    Travel.go(p, what.pos().orElse(V3.ZERO), Optional.empty(), what.anchor());
                    p.setDeltaMovement(Vec3.ZERO);
                    p.hurtMarked = true;
                    say(p, "blink");
                }
                if (what.seconds() == 0 || dev.mce.runtime.story.StoryPause.away(p) || --left > 0) return true;
                now = Now.WAKING;
                age = 0;
                say(p, "close");
            }
            case WAKING -> {
                return age < CLOSE;
            }
        }
        return true;
    }

    private boolean lost(ServerPlayer p) {
        Vec3 way = p.position().subtract(start);
        return way.y < -DEEP || way.horizontalDistance() > Math.max(32, what.far() * 3);
    }

    private void fallAsleep(ServerPlayer p) {
        if (what.elsewhere()) {
            bed = new Bed(p.level().dimension().location(), p.position(), p.getYRot(), p.getXRot());
            V3 to = what.pos().orElse(V3.ZERO);
            if (!Travel.go(p, to, Optional.empty(), what.anchor())) bed = null;
        }
        p.fallDistance = 0;
        start = p.position();
    }

    private void rules(ServerPlayer p, boolean on) {
        set(p, Attributes.GRAVITY, on ? what.falls() - 1 : 0);
        set(p, Attributes.MOVEMENT_SPEED, on ? what.goes() - 1 : 0);
        set(p, Attributes.FALL_DAMAGE_MULTIPLIER, on ? -1 : 0);
    }

    private static void set(ServerPlayer p, Holder<Attribute> what, double by) {
        var a = p.getAttribute(what);
        if (a == null) return;
        AttributeModifier now = a.getModifier(MOD);
        if (now == null ? by == 0 : now.amount() == by) return;
        a.removeModifier(MOD);
        if (by != 0)
            a.addTransientModifier(new AttributeModifier(MOD, by, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    @Override
    protected void end(ServerPlayer p) {
        rules(p, false);
        p.fallDistance = 0;
        if (bed == null || !what.back()) return;
        ServerLevel level = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, bed.level));
        if (level != null) p.teleportTo(level, bed.at.x, bed.at.y, bed.at.z, Set.of(), bed.yaw, bed.pitch);
    }

    @Override
    protected List<Action> over() {
        return what.then();
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("now", now.ordinal());
        o.addProperty("left", left);
        if (bed == null) return;
        o.addProperty("level", bed.level.toString());
        o.add("bed", json(List.of(bed.at, new Vec3(bed.yaw, bed.pitch, 0))));
    }

    @Override
    protected void load(JsonObject o) {
        now = Now.values()[o.get("now").getAsInt()];
        left = o.get("left").getAsInt();
        if (!o.has("bed")) return;
        Vec3 at = vec(o.getAsJsonArray("bed").get(0).getAsJsonArray());
        Vec3 turn = vec(o.getAsJsonArray("bed").get(1).getAsJsonArray());
        bed = new Bed(ResourceLocation.parse(o.get("level").getAsString()), at, (float) turn.x, (float) turn.y);
    }
}
