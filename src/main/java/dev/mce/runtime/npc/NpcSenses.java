package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.Senses;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.play.Handlights;
import dev.mce.runtime.play.Hunts;
import dev.mce.runtime.story.Actions;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Eyes and ears of a character that keeps watch (D31). */
final class NpcSenses {
    private static final double CAUGHT = 1.7;
    private static final double NEAR = 2.5;
    /** After catching somebody the watcher gives them time to go. */
    private static final int PEACE = 100;
    /** How long it looks around where it thought something was. */
    private static final int SEARCH = 60;

    private final NpcEntity npc;
    private final Map<UUID, Suspicion> about = new HashMap<>();
    private final Map<UUID, Integer> told = new HashMap<>();
    private final Map<UUID, Vec3> before = new HashMap<>();
    private Vec3 place;
    private int peace;
    private int searching;

    NpcSenses(NpcEntity npc) {
        this.npc = npc;
    }

    boolean spotted(UUID player) {
        Suspicion s = about.get(player);
        return s != null && s.state == Suspicion.State.SPOTTED;
    }

    /** True while the watcher is after somebody, so it does not go its usual way. */
    boolean tick(NpcDef def) {
        Optional<Senses> senses = def.senses();
        if (senses.isEmpty() || !(npc.level() instanceof ServerLevel level)) {
            if (!about.isEmpty()) forgetAll();
            return false;
        }
        Senses s = senses.get();
        if (peace > 0) peace--;
        ServerPlayer most = null;
        double top = 0;
        for (ServerPlayer p : level.players()) {
            Suspicion now = notice(s, p);
            if (now != null && now.state != Suspicion.State.CALM && now.level > top) {
                top = now.level;
                most = p;
            }
        }
        about.keySet().removeIf(u -> level.getPlayerByUUID(u) == null);
        before.keySet().retainAll(about.keySet());
        told.keySet().retainAll(about.keySet());
        if (most == null) {
            place = null;
            return false;
        }
        react(s, most, about.get(most.getUUID()));
        return true;
    }

    private Suspicion notice(Senses s, ServerPlayer p) {
        NpcService service = MceServices.get().npcs();
        double far = Math.max(s.sight(), s.hearing()) + 8;
        Suspicion now = about.get(p.getUUID());
        if (now == null && npc.distanceToSqr(p) > far * far) return null;
        Vec3 was = before.put(p.getUUID(), p.position());
        if (now == null) about.put(p.getUUID(), now = new Suspicion());
        boolean blind = p.isSpectator()
                || !p.isAlive()
                || peace > 0
                || npc.talkingTo != null
                || Hunts.hidden(p.getUUID())
                || service.busy(p.getUUID())
                || !npc.seenBy(p)
                || s.require().isPresent() && !Evaluator.test(s.require().get(), service.context(p));
        Suspicion.Clue clue = blind ? Suspicion.Clue.NONE : clue(s, p, was == null ? p.position() : was);
        Suspicion.State old = now.state;
        if (clue.seen() || clue.noise() > 0 && clue.distance() <= s.hearing() * clue.noise()) {
            if (now.state != Suspicion.State.CALM || now.level > 0.2) place = p.position();
        }
        if (now.tick(s, clue)) changed(s, p, old, now.state);
        tell(s, p, now);
        return now;
    }

    private Suspicion.Clue clue(Senses s, ServerPlayer p, Vec3 was) {
        double moved = p.position().subtract(was).horizontalDistance();
        double noise = p.isCrouching() || moved < 0.02 ? 0 : p.isSprinting() ? 1.4 : 0.8;
        // somebody standing at your back is felt, unless they duck
        if (!p.isCrouching() && npc.distanceToSqr(p) < NEAR * NEAR) noise = Math.max(noise, 0.8);
        double light = Mth.clamp(
                Math.max(Handlights.light(p), p.level().getMaxLocalRawBrightness(p.blockPosition())) / 12.0, 0, 1);
        return new Suspicion.Clue(
                sees(s, p), Math.sqrt(npc.distanceToSqr(p)), p.isCrouching(), moved < 0.02, light, noise);
    }

    private boolean sees(Senses s, ServerPlayer p) {
        Vec3 eye = npc.getEyePosition(), way = p.getEyePosition().subtract(eye);
        if (p.isInvisible() || way.lengthSqr() > s.sight() * s.sight()) return false;
        double turned = Math.toDegrees(Math.atan2(-way.x, way.z)) - npc.getYHeadRot();
        if (Math.abs(Mth.wrapDegrees(turned)) > s.angle() / 2) return false;
        // the head or the chest is enough
        return clear(eye, p.getEyePosition()) || clear(eye, p.position().add(0, p.getBbHeight() * 0.5, 0));
    }

    private boolean clear(Vec3 from, Vec3 to) {
        return npc.level()
                        .clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, npc))
                        .getType()
                == HitResult.Type.MISS;
    }

    private void changed(Senses s, ServerPlayer p, Suspicion.State from, Suspicion.State to) {
        switch (to) {
            case WARY -> say(p, s.suspect());
            case SPOTTED -> say(p, s.spot());
            case CALM -> {
                if (from == Suspicion.State.SPOTTED) say(p, s.lose());
            }
        }
        if (to == Suspicion.State.WARY) searching = SEARCH;
    }

    private void say(ServerPlayer p, Optional<Senses.Reaction> what) {
        if (what.isEmpty()) return;
        what.get()
                .text()
                .ifPresent(t -> MceNetwork.send(p, new NpcPayloads.Bark(npc.getId(), t, NpcService.BARK_TICKS)));
        Actions.run(p, what.get().actions(), "senses of " + npc.npcId().orElse(null));
    }

    private void react(Senses s, ServerPlayer p, Suspicion now) {
        boolean sure = now.state == Suspicion.State.SPOTTED;
        if (now.lost == 0) npc.getLookControl().setLookAt(p, 30, 30);
        else if (place != null) npc.getLookControl().setLookAt(place.x, place.y + 1.4, place.z, 30, 30);
        if (sure && s.chase().isPresent()) {
            if (npc.tickCount % 5 == 0 && place != null)
                npc.getNavigation().moveTo(place.x, place.y, place.z, s.chase().get());
            if (now.lost == 0 && npc.distanceToSqr(p) < CAUGHT * CAUGHT) caught(s, p);
            return;
        }
        if (sure || place == null || now.lost == 0 && now.level < 0.6) {
            npc.getNavigation().stop(); // stands and stares first
            turn();
            return;
        }
        if (npc.position().distanceToSqr(place) > 2.5 * 2.5) {
            if (npc.tickCount % 10 == 0) npc.getNavigation().moveTo(place.x, place.y, place.z, 0.7);
        } else if (searching-- > 0 && searching % 20 == 0) {
            float a = npc.getRandom().nextFloat() * Mth.TWO_PI;
            place = npc.position().add(Math.cos(a) * 2, 0, Math.sin(a) * 2);
        }
    }

    /** The body follows the head, or one that stands would lose sight of those who walk round it. */
    private void turn() {
        npc.setYRot(Mth.approachDegrees(npc.getYRot(), npc.getYHeadRot(), 6));
        npc.setYBodyRot(npc.getYRot());
    }

    private void caught(Senses s, ServerPlayer p) {
        peace = PEACE;
        npc.getNavigation().stop();
        Suspicion now = about.get(p.getUUID());
        now.level = 0;
        now.state = Suspicion.State.CALM;
        place = null;
        tell(s, p, now);
        say(p, s.caught());
    }

    /** Sends the mark over the head to the one it is about, when it looks different. */
    private void tell(Senses s, ServerPlayer p, Suspicion now) {
        int mark = !s.marks()
                ? 0
                : now.state == Suspicion.State.SPOTTED ? NpcPayloads.Notice.SPOTTED : (int) Math.round(now.level * 20);
        if (told.getOrDefault(p.getUUID(), 0) == mark) return;
        told.put(p.getUUID(), mark);
        MceNetwork.send(p, new NpcPayloads.Notice(npc.getId(), mark));
    }

    private void forgetAll() {
        if (npc.level() instanceof ServerLevel level) {
            told.forEach((id, mark) -> {
                if (mark != 0 && level.getPlayerByUUID(id) instanceof ServerPlayer p)
                    MceNetwork.send(p, new NpcPayloads.Notice(npc.getId(), 0));
            });
        }
        about.clear();
        told.clear();
        before.clear();
    }
}
