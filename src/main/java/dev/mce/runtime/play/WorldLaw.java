package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.model.RealmDef;
import dev.mce.data.model.V3;
import dev.mce.data.model.WorldRules;
import dev.mce.data.model.WorldRules.Death;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.stage.Stages;
import dev.mce.runtime.story.Travel;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * In which world of the story somebody is, and what holds there (D254).
 *
 * @param realm nothing for land no world of the story has
 * @param spawn the place one comes back to, or nothing when the game knows one
 */
record WorldLaw(Optional<ResourceLocation> realm, WorldRules rules, Optional<String> spawn) {
    static final WorldLaw NONE = new WorldLaw(Optional.empty(), WorldRules.NONE, Optional.empty());

    static WorldLaw of(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        var project = MceServices.get().progress().plays(p.getUUID()).map(s -> s.rules().worlds());
        WorldRules all = project.orElse(WorldRules.NONE);
        Optional<Realms.Seen> in = at(p, l, p.position());
        if (in.isEmpty()) {
            Optional<String> spawn = Stages.around(l, p.position()).or(all::spawn);
            return new WorldLaw(Optional.empty(), all, spawn);
        }
        RealmDef d = in.get().now();
        WorldRules own = d.rules();
        // where the usual world is one of those at the gate, the game goes on as before until somebody says otherwise
        boolean told = own.spawn().isPresent() || own.death().isPresent() || all.death().isPresent();
        Optional<String> spawn =
                l.dimension() == Level.OVERWORLD && !told ? all.spawn() : own.spawn().or(d::anchor);
        return new WorldLaw(Optional.of(in.get().id()), own.over(all), spawn);
    }

    /** The world one is in: of several in the same land the one that begins nearest. */
    static Optional<Realms.Seen> at(ServerPlayer p, ServerLevel l, Vec3 pos) {
        Realms.Seen best = null;
        double near = Double.MAX_VALUE;
        for (ResourceLocation id : MceServices.get().stories().current().realms().keySet()) {
            Realms.Seen s = Realms.of(p, id).orElse(null);
            if (s == null || s.now().anchor().isEmpty()) continue;
            var a = AnchorStore.get(p.server).find(s.now().anchor().get()).orElse(null);
            if (a == null || a.dimension() != l.dimension()) continue;
            Vec3 to = new Vec3(a.x(), a.y(), a.z());
            if (!Stages.same(l, to, pos)) continue;
            double far = to.distanceToSqr(pos);
            if (far >= near) continue;
            near = far;
            best = s;
        }
        return Optional.ofNullable(best);
    }

    boolean here() {
        return spawn.isPresent() && rules.death().orElse(Death.HERE) == Death.HERE;
    }

    Optional<Travel.Spot> spot(ServerPlayer p) {
        return spawn.flatMap(a -> Travel.spot(p, V3.ZERO, Optional.of(a)));
    }

    float yaw(ServerPlayer p) {
        return spawn.flatMap(a -> AnchorStore.get(p.server).find(a)).map(AnchorStore.Anchor::yaw).orElse(0f);
    }
}
