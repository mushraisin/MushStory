package dev.mce.runtime.stage;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Lamp;
import dev.mce.runtime.net.EditorPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.ScenePayloads;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What a light in the air is like and where it shines (D235). */
public final class LightEntity extends BlockEntity {
    /**
     * @param lamp its colour and strength
     * @param yaw where a beam shines, as a player looks
     */
    public record Shine(Lamp lamp, float yaw, float pitch) {
        /** As a lantern. */
        public static final Shine USUAL = new Shine(new Lamp(0xFFD9A0, 1.5, 10, java.util.Optional.empty(), 0.35, 1, true, 0), 0, 90);

        public Vec3 way() {
            return Vec3.directionFromRotation(pitch, yaw);
        }

        public String write() {
            JsonObject o = new JsonObject();
            o.add("light", Lamp.CODEC.encodeStart(JsonOps.INSTANCE, lamp).getOrThrow());
            o.addProperty("yaw", yaw);
            o.addProperty("pitch", pitch);
            return o.toString();
        }

        /** @return what is written there, or the usual one when it cannot be read */
        public static Shine read(String s) {
            try {
                JsonObject o = JsonParser.parseString(s).getAsJsonObject();
                Lamp lamp = Lamp.CODEC.parse(JsonOps.INSTANCE, o.get("light")).getOrThrow();
                return new Shine(lamp, Mth.wrapDegrees(o.get("yaw").getAsFloat()), Mth.clamp(o.get("pitch").getAsFloat(), -90, 90));
            } catch (RuntimeException e) {
                return USUAL;
            }
        }
    }

    /** Those a client has loaded: they shine from behind the player as well, where nothing is drawn. */
    public static final Set<LightEntity> LOADED = ConcurrentHashMap.newKeySet();

    private static final Map<UUID, Shine> LAST = new ConcurrentHashMap<>();

    private Shine shine = Shine.USUAL;

    LightEntity(BlockPos at, BlockState s) {
        super(LightBlock.kind(), at, s);
    }

    public Shine shine() {
        return shine;
    }

    /** On a client: how it would be, while its window is open. */
    public void show(Shine s) {
        shine = s;
    }

    void placed(ServerPlayer by, boolean copied) {
        if (!copied) {
            Shine last = LAST.getOrDefault(by.getUUID(), Shine.USUAL);
            shine = new Shine(last.lamp, by.getYRot(), by.getXRot());
        }
        told();
    }

    private void told() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    // --- the author ---

    void ask(ServerPlayer p) {
        JsonObject o = new JsonObject();
        o.addProperty("at", worldPosition.getX() + " " + worldPosition.getY() + " " + worldPosition.getZ());
        o.addProperty("shine", shine.write());
        MceNetwork.send(p, new EditorPayloads.Reply("light", ScenePayloads.gzip(o.toString())));
    }

    /**
     * @param where the block, as three numbers
     * @param text how it is to shine, or empty to take it away
     */
    public static String answer(ServerPlayer p, String where, String text) {
        String[] t = where.split(" ");
        BlockPos at = new BlockPos(Integer.parseInt(t[0]), Integer.parseInt(t[1]), Integer.parseInt(t[2]));
        if (!p.level().isLoaded(at) || !(p.level().getBlockEntity(at) instanceof LightEntity l)) return "mce.editor.light.gone";
        if (text.isEmpty()) {
            p.level().removeBlock(at, false);
            return "mce.editor.light.away";
        }
        l.shine = Shine.read(text);
        LAST.put(p.getUUID(), l.shine);
        l.told();
        return "mce.editor.light.saved";
    }

    // --- where it is loaded ---

    @Override
    public void onLoad() {
        super.onLoad();
        if (level.isClientSide) LOADED.add(this);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        LOADED.remove(this);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        LOADED.remove(this);
    }

    // --- the file ---

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        shine = Shine.read(tag.getString("shine"));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("shine", shine.write());
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putString("shine", shine.write());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
