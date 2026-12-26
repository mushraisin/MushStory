package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.Action;
import dev.mce.data.model.Ground;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Actions;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The rules of one place for one player (D181); what the game does there is asked by {@link Zones}. */
final class ZoneRun extends OwnRun<Ground.Zone> {
    /** The words come no more often than so, in ticks. */
    private static final int WORDS = 40;
    /** Whoever is so far past the edge was brought there by the story. */
    private static final double BROUGHT = 6;

    private ZoneArea area;
    private ResourceKey<Level> level;
    private boolean holds = true, in;
    private long said = -WORDS;

    ZoneRun(Ground.Zone what) {
        super(what);
    }

    Ground.Zone what() {
        return what;
    }

    /** Whether this point of the world is in it, and the rules hold now. */
    boolean at(Level l, Vec3 at) {
        return area != null && holds && l.dimension() == level && area.has(at);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        var a = AnchorStore.get(p.server).find(what.anchor().orElse(""));
        if (a.isEmpty() || what.shape().isEmpty()) return false; // it may be put there later
        area = new ZoneArea(what.shape().get(), a.get().frame());
        level = a.get().dimension();
        JsonArray frame = new JsonArray();
        for (double v : new double[] {a.get().x(), a.get().y(), a.get().z(), a.get().yaw()}) frame.add(v);
        o.add("frame", frame);
        o.addProperty("level", level.location().toString());
        o.addProperty("name", what.name());
        o.addProperty("holds", holds);
        o.addProperty("in", in);
        if (first && p.gameMode.isCreative())
            p.displayClientMessage(Component.translatable("mce.play.zone.creative"), true);
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (area == null) return true;
        boolean now = what.require().isEmpty()
                || Evaluator.test(what.require().get(), MceServices.get().npcs().context(p));
        if (now != holds) {
            holds = now;
            told = null;
        }
        if (!holds || p.level().dimension() != level) {
            in = false;
            return true;
        }
        if (!what.monsters() && p.tickCount % 10 == 0) clear(p.serverLevel());
        if (!what.leave() || !what.enter()) keep(p);
        return true;
    }

    /** The client stops the player at the edge; this is for whoever is past it all the same. */
    private void keep(ServerPlayer p) {
        boolean there = area.has(p.position());
        if (there && !in && what.enter()) in = true;
        if (Zones.free(p) || busy(p)) return;
        Vec3 to = !what.enter() && there ? area.outside(p.position()) : in && !what.leave() ? area.inside(p.position()) : null;
        if (to == null) return;
        double far = to.distanceTo(p.position());
        if (far > BROUGHT && what.enter()) in = false;
        else if (far > 0.8) {
            p.stopRiding();
            p.teleportTo(p.serverLevel(), to.x, to.y, to.z, p.getYRot(), p.getXRot());
        }
    }

    /** Monsters that have come in go up in smoke. */
    private void clear(ServerLevel l) {
        for (Mob mob : l.getEntitiesOfClass(
                Mob.class, area.around(), x -> Zones.monster(x) && area.has(x.position()))) {
            l.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY(0.5), mob.getZ(), 12, 0.3, 0.4, 0.3, 0.02);
            mob.discard();
        }
    }

    /** It was not allowed: the player reads why. */
    void say(ServerPlayer p, String rule) {
        long now = p.serverLevel().getGameTime();
        if (now - said < WORDS && now >= said) return;
        said = now;
        if (what.text().isPresent()) Actions.run(p, List.of(new Action.Message(what.text().get())), where);
        else p.displayClientMessage(Component.translatable("mce.play.zone." + rule), true);
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        String rule = o.get("rule").getAsString();
        if (rule.matches("break|build|use|enter|leave")) say(p, rule);
    }
}
