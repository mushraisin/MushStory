package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Ground;
import dev.mce.data.model.V3;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.Travel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** Where the player comes back to after a death (D181); the game itself keeps it. */
final class ReviveRun extends OwnRun<Ground.Revive> {
    private BlockPos at;

    ReviveRun(Ground.Revive what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (at != null) return true;
        var s = Travel.spot(p, what.pos().orElse(new V3(0, 0, 0)), what.anchor());
        if (s.isEmpty()) return false;
        at = BlockPos.containing(s.get().pos().add(0, 0.01, 0));
        float yaw = what.anchor()
                .flatMap(a -> AnchorStore.get(p.server).find(a))
                .map(AnchorStore.Anchor::yaw)
                .orElse(p.getYRot());
        p.setRespawnPosition(s.get().level().dimension(), at, yaw, true, false);
        return true;
    }

    /** They are back. */
    void back(ServerPlayer p) {
        Actions.run(p, what.then(), where);
    }

    @Override
    protected void end(ServerPlayer p) {
        if (at != null && at.equals(p.getRespawnPosition())) p.setRespawnPosition(Level.OVERWORLD, null, 0, false, false);
    }

    @Override
    protected void save(JsonObject o) {
        if (at != null) o.addProperty("at", at.asLong());
    }

    @Override
    protected void load(JsonObject o) {
        if (o.has("at")) at = BlockPos.of(o.get("at").getAsLong());
    }
}
