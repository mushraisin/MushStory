package dev.mce.runtime.play;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.model.Own;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** The rope of a hook: all see it, and who hangs on it does not fall. */
final class HookRun extends OwnRun<Own.Hook> {
    private boolean holds;
    private JsonElement at;
    /** A little while after letting go the fall is still a soft one. */
    private int soft;

    HookRun(Own.Hook what) {
        super(what);
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (!o.has("to")) {
            if (holds) let(p);
            return;
        }
        Vec3 to = vec(o.getAsJsonArray("to"));
        if (to.distanceTo(p.getEyePosition()) > what.length() + 4) return;
        holds = true;
        p.level().playSound(null, p.blockPosition(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.PLAYERS, 0.8f, 0.7f);
        p.level().playSound(null, to.x, to.y, to.z, SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.2f, 0.8f);
        play(p, "hang", true, 1);
        JsonObject rope = new JsonObject();
        rope.add("to", o.get("to"));
        at = o.get("to");
        show(p, "rope", true, rope);
    }

    @Override
    protected void seen(ServerPlayer p, ServerPlayer by) {
        if (!holds) return;
        JsonObject rope = new JsonObject();
        rope.add("to", at);
        rope.addProperty("entity", p.getId());
        MceNetwork.send(by, new PlayPayloads.Told("rope", true, rope.toString()));
    }

    private void let(ServerPlayer p) {
        holds = false;
        soft = 30;
        still(p);
        show(p, "rope", false, new JsonObject());
    }

    @Override
    protected boolean lifts() {
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (soft > 0) soft--;
        if (holds || soft > 0) p.resetFallDistance();
        return true;
    }

    @Override
    protected void end(ServerPlayer p) {
        if (holds) let(p);
    }
}
