package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Comic;
import dev.mce.data.model.Reel;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Memories or credits are shown (D107); over when the client says so. */
public final class ReelRun<A extends Reel> extends OwnRun<A> {
    private boolean over;

    ReelRun(A what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (busy(p)) return false; // after the scene or the talk
        if (what instanceof Reel.Previously r) {
            JsonArray all = new JsonArray();
            MomentRun.newest(p, r.last()).forEach(all::add);
            if (all.isEmpty()) {
                if (p.hasPermissions(2)) // the author has asked to see it
                p.displayClientMessage(Component.translatable("mce.play.previously.none"), true);
                over = true;
                return false;
            }
            o.add("moments", all);
        } else if (what instanceof Reel.Credits c) {
            JsonArray lines = o.getAsJsonArray("lines");
            for (int i = 0; lines != null && i < lines.size(); i++) {
                JsonObject l = lines.get(i).getAsJsonObject();
                c.lines()
                        .get(i)
                        .npc()
                        .filter(n -> !l.has("name"))
                        .flatMap(MceServices.get().npcs()::def)
                        .ifPresent(d -> l.addProperty("name", d.name()));
            }
        }
        return true;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        over = true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        return !over;
    }

    @Override
    protected List<Action> over() {
        return switch (what) {
            case Reel.Previously r -> r.then();
            case Reel.Credits c -> c.then();
            case Comic c -> c.then();
            default -> List.of();
        };
    }
}
