package dev.mce.runtime.dialogue;

import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.Enums;
import dev.mce.runtime.npc.NpcEntity;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A talk whose player may walk away in the middle of it (D148): it waits, calls after them, or is over. */
final class Living {
    /** A step too far does not count yet; and as near as this they are back. */
    private static final int GONE = 15;

    private static final double BACK = 0.7, HEARD = 64;
    private static final int FIRST = 60, AGAIN = 160, MORE = 80;

    /** Where one stands. */
    record Body(Level level, Vec3 at) {}

    private final DialogueDef.Settings how;
    private final Function<ResourceLocation, Optional<Body>> bodies;
    /** Those the player has been with in this talk. */
    private final Set<ResourceLocation> met = new HashSet<>();
    /** The one whose words wait for the player. */
    private ResourceLocation owes;
    private NpcEntity who;
    private ResourceLocation whom;
    private boolean near, waits, stopped;
    private int out, since, next, called;

    Living(DialogueDef.Settings how, Function<ResourceLocation, Optional<Body>> bodies) {
        this.how = how;
        this.bodies = bodies;
    }

    /** The player was with this one and has gone away; a voice from afar was never near and is heard. */
    boolean left(ServerPlayer p, ResourceLocation id) {
        if (!how.alive() || how.away() != Enums.Away.WAIT || id == null) return false;
        // who was never near is a voice of a device, or stands somewhere else and has to be found (D258)
        if (voice && !met.contains(id)) return false;
        boolean gone = far(p, null, id) > how.far();
        if (gone) owes = id;
        return gone;
    }

    /** It comes out of a device: it is heard from anywhere. */
    boolean voice;

    /** Nothing is said until the player is with the one who speaks again. */
    boolean waiting(ServerPlayer p) {
        if (!how.alive() || how.away() != Enums.Away.WAIT) return false;
        return owes != null ? left(p, owes) : waits && far(p, who, whom) >= how.far() * BACK;
    }

    /** How far they are, also when their land is not loaded; -1: they are nowhere. */
    private double far(ServerPlayer p, NpcEntity known, ResourceLocation id) {
        if (known != null && !known.isRemoved() && known.level() == p.level()) return known.distanceTo(p);
        if (id == null) return -1;
        return bodies.apply(id)
                .map(b -> b.level == p.level() ? b.at.distanceTo(p.position()) : Double.MAX_VALUE)
                .orElse(-1.0);
    }

    /** Dead, or in a scene: nothing is said meanwhile. */
    private boolean stops(ServerPlayer p, DialogueRunner runner, boolean elsewhere) {
        if (elsewhere && !stopped && runner.speaks()) {
            stopped = true;
            runner.hold();
        } else if (!elsewhere && stopped) {
            stopped = false;
            if (!waits && !left(p, whom)) runner.goOn(); // who has died wakes up far away
        }
        return elsewhere;
    }

    /** @return false when the talk is over because of it */
    boolean tick(ServerPlayer p, DialogueRunner runner, NpcEntity speaks, boolean elsewhere, Caller calls) {
        if (!how.alive() || stops(p, runner, elsewhere) || how.away() == Enums.Away.GO_ON) return true;
        if (speaks != null && speaks != who) {
            who = speaks;
            whom = speaks.npcId().orElse(null);
            if (!waits) near = false;
        }
        double far = far(p, who, whom);
        if (far >= 0 && far < how.far()) {
            near = true;
            if (whom != null) met.add(whom);
        }
        if (owes != null && !waits && runner.held()) {
            if (left(p, owes)) return true;
            owes = null;
            runner.goOn();
            return true;
        }
        if (waits) {
            since++;
            if (far < how.far() * BACK) {
                waits = false;
                out = 0;
                runner.goOn();
            } else if (since >= next && far < HEARD && !who.isRemoved()) call(calls);
            return true;
        }
        // whoever was never near speaks from afar: by a device, from a tower
        out = near && far > how.far() ? out + 1 : 0;
        if (out < GONE || !runner.speaks()) return true;
        if (how.away() == Enums.Away.END) return false;
        waits = true;
        since = 0;
        next = FIRST;
        called = 0;
        runner.hold();
        return true;
    }

    private void call(Caller calls) {
        List<String> words = how.calls();
        next = since + AGAIN + MORE * called;
        if (!words.isEmpty()) calls.call(who, words.get(called % words.size()));
        called++;
    }

    interface Caller {
        void call(NpcEntity who, String text);
    }
}
