package dev.mce.runtime.npc;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.React;
import dev.mce.data.model.React.Moves;
import dev.mce.data.model.React.On;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** A character notices what players do and answers with its body, its face and words (D119). */
final class NpcReacts {
    /** Ticks the body goes on after what it is about is over, and for things of a moment. */
    private static final int LINGERS = 12, MOMENT = 45, FLED = 100;
    /** Nobody further away is asked about. */
    private static final double FAR = 26;

    private static final double STEP = 0.09;

    private record Key(UUID who, int which) {}

    /** What this character remembers of one player and one thing. */
    private static final class Memory {
        long since = -1, next = Long.MIN_VALUE;
        int said;
        boolean last;
    }

    private record Happened(On what, UUID who) {}

    private record Present(int which, UUID who) {}

    private record Now(int which, React what, UUID who) {}

    private final NpcEntity npc;
    private final Map<Key, Memory> about = new HashMap<>();
    private final List<Happened> happened = new ArrayList<>();
    /** What was given to it and not yet answered. */
    private final java.util.ArrayDeque<Present> presents = new java.util.ArrayDeque<>();

    private Now now;
    private long until;
    /** Where it stood before it stepped back or ran away. */
    private Vec3 from;

    NpcReacts(NpcEntity npc) {
        this.npc = npc;
    }

    void happens(On what, ServerPlayer p) {
        happened.add(new Happened(what, p.getUUID()));
    }

    /** What it does now, for tests; empty when it is calm. */
    String doing() {
        return now == null ? "" : now.what.to().id;
    }

    void forget(UUID player) {
        about.keySet().removeIf(k -> k.who.equals(player));
        if (now != null && now.who.equals(player)) calm(null);
    }

    /**
     * @param busy its body belongs to something else: only arms, face and words answer
     * @return whether it needs the body for itself
     */
    boolean tick(NpcDef def, boolean busy) {
        if (def.reacts().isEmpty() || !(npc.level() instanceof ServerLevel level)) {
            happened.clear();
            if (now != null) calm(null);
            return false;
        }
        long time = level.getGameTime();
        boolean rests = busy || npc.motion().rests();
        if (npc.talkingTo == null && npc.pair().isEmpty())
            for (ServerPlayer p : level.players()) if (npc.distanceToSqr(p) < FAR * FAR) about(def, p, time, rests);
        happened.clear();
        thanks(def, level, time, rests);
        if (now == null) return false;
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(now.who);
        if (time > until || p == null || p.level() != level || npc.talkingTo != null) {
            calm(rests ? null : def);
            return false;
        }
        if (now.what.to() != On.STARE) npc.getLookControl().setLookAt(p, 30, 30);
        if (rests) return false;
        move(p, moves(now.what), time);
        return true;
    }

    private static Moves moves(React r) {
        return r.moves().orElse(r.to().moves);
    }

    private void about(NpcDef def, ServerPlayer p, long time, boolean rests) {
        NpcService service = MceServices.get().npcs();
        boolean there = !p.isSpectator() && p.isAlive() && !service.busy(p.getUUID()) && npc.seenBy(p);
        for (int i = 0; i < def.reacts().size(); i++) {
            React r = def.reacts().get(i);
            boolean is = there
                    && (r.to().lasts || r.to() == On.BUMP || happened.contains(new Happened(r.to(), p.getUUID())))
                    && ReactSigns.met(npc, p, r)
                    && (r.require().isEmpty() || Evaluator.test(r.require().get(), service.context(p)));
            Key key = new Key(p.getUUID(), i);
            Memory m = about.get(key);
            if (!is) {
                if (m != null) m.since = -1;
                continue;
            }
            if (m == null) about.put(key, m = new Memory());
            if (!r.to().lasts && m.since >= 0) continue; // still the same push
            if (m.since < 0) m.since = time;
            if (time - m.since < r.seconds().orElse(r.to().seconds) * 20) continue;
            boolean mine = now != null && now.which == i && now.who.equals(p.getUUID());
            if (!mine && now != null && now.which <= i) continue; // the first in the list goes before the others
            if (!mine || !r.to().lasts) {
                begin(new Now(i, r, p.getUUID()), rests, mine);
                npc.npcId().ifPresent(id -> Gifts.felt(p, id, r));
            }
            until = time + (r.to().lasts ? moves(r) == Moves.FLEE ? FLED : LINGERS : MOMENT);
            // while it goes on they lose patience: the next words come, but the last ones only once
            if (time >= m.next && (!mine || !r.to().lasts || m.said < r.says().size())) speak(p, r, m, time);
        }
    }

    /** The player gives it something; it answers when its hands are free again. */
    void given(int which, ServerPlayer p) {
        presents.add(new Present(which, p.getUUID()));
    }

    private void thanks(NpcDef def, ServerLevel level, long time, boolean rests) {
        if (presents.isEmpty() || npc.pair().isPresent()) return;
        Present g = presents.removeFirst();
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(g.who);
        if (p == null || g.which >= def.reacts().size()) return;
        React r = def.reacts().get(g.which);
        begin(new Now(g.which, r, g.who), rests, false);
        until = time + MOMENT;
        speak(p, r, about.computeIfAbsent(new Key(g.who, g.which), k -> new Memory()), time);
        npc.npcId().ifPresent(id -> Gifts.felt(p, id, r));
    }

    private void speak(ServerPlayer p, React r, Memory m, long time) {
        m.next = time + Math.round(r.again() * 20);
        int n = r.says().size();
        if (n > 0)
            MceNetwork.send(
                    p, new NpcPayloads.Bark(npc.getId(), r.says().get(Math.min(m.said, n - 1)), NpcService.BARK_TICKS));
        m.said++;
        String where = npc.npcId().map(ResourceLocation::toString).orElse("");
        Actions.run(p, r.does(), where);
        if (m.said < n || m.last) return;
        m.last = true;
        Actions.run(p, r.last(), where);
    }

    private void begin(Now next, boolean rests, boolean again) {
        now = next;
        if (from == null) from = npc.position();
        if (!rests && !again) npc.getNavigation().stop();
        React r = next.what;
        ResourceLocation anim = r.anim().orElse(r.to().anim);
        boolean own = npc.def().map(NpcDef::model).orElse(null) instanceof NpcDef.GeoModel;
        if (own && r.anim().isPresent() && !rests) npc.playAnimation(anim, r.to().lasts, 1);
        JsonObject o = new JsonObject();
        o.addProperty("entity", npc.getId());
        o.addProperty("anim", anim.toString());
        o.addProperty("lasts", r.to().lasts);
        o.addProperty("mood", r.mood().orElse(r.to().mood).id);
        o.addProperty("upper", rests || npc.storyAnim() != null || moves(r) != Moves.STAY);
        PacketDistributor.sendToPlayersTrackingEntity(npc, new PlayPayloads.Told("react", true, o.toString()));
    }

    /** @param def goes back to where it stood; null when somebody else moves it */
    private void calm(NpcDef def) {
        if (now.what.anim().isPresent()
                && npc.def().map(NpcDef::model).orElse(null) instanceof NpcDef.GeoModel
                && def != null) npc.stopAnimation();
        now = null;
        JsonObject o = new JsonObject();
        o.addProperty("entity", npc.getId());
        PacketDistributor.sendToPlayersTrackingEntity(npc, new PlayPayloads.Told("react", false, o.toString()));
        if (def != null && from != null) {
            npc.getNavigation().stop();
            boolean own = !def.day().isEmpty() || def.patrol().isPresent(); // they know themselves where to go
            if (!own && npc.position().distanceTo(from) > 1) npc.getNavigation().moveTo(from.x, from.y, from.z, 0.6);
        }
        from = null;
    }

    private void move(ServerPlayer p, Moves how, long time) {
        Vec3 way = p.position().subtract(npc.position()).multiply(1, 0, 1);
        double far = way.length();
        switch (how) {
            case FLEE -> {
                if (time % 15 != 0 && !npc.getNavigation().isDone()) return;
                Vec3 to = DefaultRandomPos.getPosAway(npc, 14, 5, p.position());
                if (to != null) npc.getNavigation().moveTo(to.x, to.y, to.z, 1.2);
                return;
            }
            case COME -> {
                if (far > 2.2) {
                    if (time % 10 == 0) npc.getNavigation().moveTo(p, 1);
                    return;
                }
                npc.getNavigation().stop();
            }
            case BACK -> {
                if (far < Math.min(4.5, now.what.reach() * 0.7) && far > 0.01) back(way.scale(-1 / far));
            }
            case STAY -> {}
        }
        if (now.what.to() == On.STARE || far < 0.01) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        npc.setYRot(net.minecraft.util.Mth.approachDegrees(npc.getYRot(), yaw, 14));
        npc.setYBodyRot(npc.getYRot());
    }

    /** A step backwards, not over an edge and not into a wall. */
    private void back(Vec3 away) {
        if (!npc.onGround()) return;
        BlockPos next = BlockPos.containing(npc.position().add(away.scale(0.7)));
        boolean ground = npc.level().getBlockState(next.below()).isSolid()
                || npc.level().getBlockState(next).isSolid();
        if (!ground || !npc.level().noCollision(npc, npc.getBoundingBox().move(away.scale(0.25)))) return;
        npc.setDeltaMovement(away.x * STEP, npc.getDeltaMovement().y, away.z * STEP);
    }
}
