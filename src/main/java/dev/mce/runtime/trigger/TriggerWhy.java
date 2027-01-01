package dev.mce.runtime.trigger;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Enums;
import dev.mce.data.model.IdOrTag;
import dev.mce.data.model.TriggerDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Inventories;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** What an event still waits for, for the author who wonders why nothing happens (D246). */
final class TriggerWhy {
    private TriggerWhy() {}

    /** @param had how many times the deed it waits for was done */
    static JsonObject of(ServerPlayer p, TriggerDef def, boolean open, boolean busy, double had) {
        JsonObject out = new JsonObject();
        if (!open) {
            if (def.repeat() == Enums.TriggerRepeat.COOLDOWN) out.addProperty("why", "again");
            return out;
        }
        if (def.shape().isPresent()) {
            var at = def.anchor().flatMap(AnchorStore.get(p.server)::find).orElse(null);
            if (at == null) return why(out, "lost");
            if (!p.level().dimension().equals(at.dimension())) return why(out, "world");
            // what it is about may be a block far from the player: where it is counts for the author all the same
            if (!TriggerService.contains(def.shape().get(), at, p.position())) {
                V3 m = middle(def.shape().get()), w = at.frame().toWorld(m);
                out.addProperty("far", (int) Math.round(new Vec3(w.x(), w.y(), w.z()).distanceTo(p.position())));
            }
        }
        if (def.require().isPresent()) {
            JsonArray not = new JsonArray();
            for (Expr e : def.require().get() instanceof Expr.All all ? all.args() : List.of(def.require().get()))
                if (!(Evaluator.eval(e, MceServices.get().npcs().context(p)) instanceof Value.Bool(boolean b) && b))
                    ExprCodec.CODEC.encodeStart(JsonOps.INSTANCE, e).result().ifPresent(not::add);
            if (!not.isEmpty()) {
                out.add("not", not);
                return why(out, "if");
            }
        }
        if (busy) return why(out, "busy");
        if (def.when() == Enums.TriggerWhen.DOES || def.when() == Enums.TriggerWhen.HAS) {
            int now = def.when() == Enums.TriggerWhen.DOES
                    ? (int) had
                    : def.of().map(o -> Inventories.count(p, IdOrTag.of(o))).orElse(0);
            out.addProperty("count", now + "/" + def.count());
        }
        out.addProperty("when", def.when().id);
        return why(out, "waits");
    }

    private static JsonObject why(JsonObject out, String what) {
        out.addProperty("why", what);
        return out;
    }

    private static V3 middle(TriggerDef.Shape shape) {
        return switch (shape) {
            case TriggerDef.Box b ->
                new V3(
                        (b.min().x() + b.max().x()) / 2,
                        (b.min().y() + b.max().y()) / 2,
                        (b.min().z() + b.max().z()) / 2);
            case TriggerDef.Sphere s -> s.center();
        };
    }
}
