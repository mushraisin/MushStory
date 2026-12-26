package dev.mce.runtime.effect;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.StoryRegistry;
import dev.mce.data.model.Contact;
import dev.mce.data.model.EffectDef;
import dev.mce.runtime.net.EffectPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.ScenePayloads;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Tells clients which effects there are and when one begins (D61); they draw it by themselves. */
public final class EffectService {
    private static final double SEEN = 96;

    private final Supplier<StoryRegistry> registry;
    private byte[] table;
    private int tableRevision = -1;

    public EffectService(Supplier<StoryRegistry> registry) {
        this.registry = registry;
    }

    public boolean exists(ResourceLocation id) {
        return registry.get().effects().containsKey(id);
    }

    /** At a place, for everybody around. {@code ticks}: 0 as the effect itself says. */
    public void at(ServerLevel level, ResourceLocation id, Vec3 pos, float yaw, int ticks, double scale) {
        near(level, pos, new EffectPayloads.Show(id.toString(), -1, Optional.empty(), pos, yaw, ticks, (float) scale));
    }

    /** To have a look at it: a few steps before the player. */
    public void inFront(ServerPlayer p, ResourceLocation id) {
        Vec3 pos = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(4));
        at(p.serverLevel(), id, pos, p.getYRot() + 180, 0, 1);
    }

    /** On somebody, and it goes where they go. */
    public void on(Entity who, ResourceLocation id, Optional<Contact> at, Vec3 aside, int ticks, double scale) {
        var show =
                new EffectPayloads.Show(id.toString(), who.getId(), at.map(c -> c.id), aside, 0, ticks, (float) scale);
        near((ServerLevel) who.level(), who.position(), show);
    }

    private static void near(ServerLevel level, Vec3 pos, EffectPayloads.Show show) {
        for (ServerPlayer p : level.players()) if (p.distanceToSqr(pos) < SEEN * SEEN) MceNetwork.send(p, show);
    }

    private void sendTable(ServerPlayer p) {
        StoryRegistry r = registry.get();
        if (tableRevision != r.revision()) {
            JsonObject o = new JsonObject();
            r.effects()
                    .forEach((id, def) -> o.add(
                            id.toString(),
                            EffectDef.CODEC.encodeStart(JsonOps.INSTANCE, def).getOrThrow()));
            table = ScenePayloads.gzip(o.toString());
            tableRevision = r.revision();
        }
        MceNetwork.send(p, new EffectPayloads.Table(table));
    }

    public void onRebuild(MinecraftServer server, StoryRegistry ignored) {
        server.getPlayerList().getPlayers().forEach(this::sendTable);
    }

    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sendTable(p);
    }
}
