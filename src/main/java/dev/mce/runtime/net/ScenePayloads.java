package dev.mce.runtime.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Scene payloads (ARCHITECTURE §5): the server sends the definition and clock once, clients
 * evaluate the timeline themselves; only pauses, resumes and stops are sent later.
 */
public final class ScenePayloads {
    private ScenePayloads() {}

    /** Hard cap for a compressed scene definition. */
    static final int MAX_SCENE_BYTES = 16 * 1024 * 1024;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("mce", path));
    }

    public static byte[] gzip(String json) {
        return gzip(json.getBytes(StandardCharsets.UTF_8));
    }

    public static byte[] gzip(byte[] data) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
                GZIPOutputStream z = new GZIPOutputStream(out)) {
            z.write(data);
            z.finish();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String gunzip(byte[] data) {
        return new String(unzip(data), StandardCharsets.UTF_8);
    }

    public static byte[] unzip(byte[] data) {
        try (GZIPInputStream z = new GZIPInputStream(new ByteArrayInputStream(data))) {
            return z.readNBytes(64 * 1024 * 1024);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Name, colour and face of a subtitle speaker, already resolved for this player (D10). */
    public record Speaker(String id, String nameKey, int color, Optional<String> skin) {
        static Speaker read(FriendlyByteBuf buf) {
            return new Speaker(
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readInt(),
                    buf.readBoolean() ? Optional.of(buf.readUtf()) : Optional.empty());
        }

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(id);
            buf.writeUtf(nameKey);
            buf.writeInt(color);
            buf.writeBoolean(skin.isPresent());
            skin.ifPresent(buf::writeUtf);
        }
    }

    /**
     * Starts playback. {@code sceneJson} is gzipped {@code {"scene": SceneDef, "curves": {...}}};
     * {@code tick} is the scene tick at send time.
     */
    public record Start(
            int instance,
            String sceneId,
            byte[] sceneJson,
            double x,
            double y,
            double z,
            float yaw,
            int tick,
            long seed,
            boolean lockInput,
            boolean skippable,
            List<Speaker> speakers)
            implements CustomPacketPayload {
        public static final Type<Start> TYPE = typeOf("scene_start");
        public static final StreamCodec<RegistryFriendlyByteBuf, Start> CODEC =
                CustomPacketPayload.codec(Start::write, Start::read);

        private static Start read(RegistryFriendlyByteBuf buf) {
            int instance = buf.readVarInt();
            String id = buf.readUtf();
            byte[] json = buf.readByteArray(MAX_SCENE_BYTES);
            double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
            float yaw = buf.readFloat();
            int tick = buf.readVarInt();
            long seed = buf.readLong();
            boolean lock = buf.readBoolean(), skippable = buf.readBoolean();
            int n = Math.min(buf.readVarInt(), 256);
            List<Speaker> speakers = new ArrayList<>(n);
            for (int i = 0; i < n; i++) speakers.add(Speaker.read(buf));
            return new Start(instance, id, json, x, y, z, yaw, tick, seed, lock, skippable, speakers);
        }

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(instance);
            buf.writeUtf(sceneId);
            buf.writeByteArray(sceneJson);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeFloat(yaw);
            buf.writeVarInt(tick);
            buf.writeLong(seed);
            buf.writeBoolean(lockInput);
            buf.writeBoolean(skippable);
            buf.writeVarInt(speakers.size());
            speakers.forEach(s -> s.write(buf));
        }

        @Override
        public Type<Start> type() {
            return TYPE;
        }
    }

    /**
     * Re-anchors the client clock: pause (dialogue in a scene), another speed, a jump, a control.
     *
     * @param rate scene ticks per game tick from here on
     * @param held an author has stopped it (D189)
     * @param jump the clock went to another place; nothing between is played
     * @param control the control that waits for the player, or -1
     * @param left game ticks left for it, or -1
     * @param result {@link #GOING}, {@link #MISSED}, or the key that decided the control that just ended
     */
    public record Clock(
            int instance,
            double time,
            float rate,
            boolean paused,
            boolean held,
            boolean jump,
            int control,
            int left,
            int result,
            int closed)
            implements CustomPacketPayload {
        public static final int GOING = -2;
        public static final int MISSED = -1;
        public static final Type<Clock> TYPE = typeOf("scene_clock");
        public static final StreamCodec<RegistryFriendlyByteBuf, Clock> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeVarInt(p.instance);
                    buf.writeDouble(p.time);
                    buf.writeFloat(p.rate);
                    buf.writeBoolean(p.paused);
                    buf.writeBoolean(p.held);
                    buf.writeBoolean(p.jump);
                    buf.writeVarInt(p.control + 1);
                    buf.writeVarInt(p.left + 1);
                    buf.writeVarInt(p.result + 2);
                    buf.writeVarInt(p.closed);
                },
                buf -> new Clock(
                        buf.readVarInt(),
                        buf.readDouble(),
                        buf.readFloat(),
                        buf.readBoolean(),
                        buf.readBoolean(),
                        buf.readBoolean(),
                        buf.readVarInt() - 1,
                        buf.readVarInt() - 1,
                        buf.readVarInt() - 2,
                        buf.readVarInt()));

        @Override
        public Type<Clock> type() {
            return TYPE;
        }
    }

    /** Client → server: a key of the running control went down or up. */
    public record Press(int instance, int control, int key, boolean down) implements CustomPacketPayload {
        public static final Type<Press> TYPE = typeOf("scene_press");
        public static final StreamCodec<RegistryFriendlyByteBuf, Press> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeVarInt(p.instance);
                    buf.writeVarInt(p.control);
                    buf.writeVarInt(p.key);
                    buf.writeBoolean(p.down);
                },
                buf -> new Press(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));

        @Override
        public Type<Press> type() {
            return TYPE;
        }
    }

    public record Stop(int instance) implements CustomPacketPayload {
        public static final Type<Stop> TYPE = typeOf("scene_stop");
        public static final StreamCodec<RegistryFriendlyByteBuf, Stop> CODEC =
                CustomPacketPayload.codec((p, buf) -> buf.writeVarInt(p.instance), buf -> new Stop(buf.readVarInt()));

        @Override
        public Type<Stop> type() {
            return TYPE;
        }
    }

    /** How an author goes through a scene (D189). */
    public enum How {
        BACK,
        ON,
        HOLD,
        AGAIN,
        /** The scene is left, all is as before it, and it can be played again after a change. */
        EDIT
    }

    /** Client → server: an author winds the scene, or goes back to the last one. */
    public record Wind(How how) implements CustomPacketPayload {
        public static final Type<Wind> TYPE = typeOf("scene_wind");
        public static final StreamCodec<RegistryFriendlyByteBuf, Wind> CODEC =
                CustomPacketPayload.codec((p, buf) -> buf.writeEnum(p.how), buf -> new Wind(buf.readEnum(How.class)));

        @Override
        public Type<Wind> type() {
            return TYPE;
        }
    }

    /** Client → server: the player confirmed skipping. */
    public record Skip(int instance) implements CustomPacketPayload {
        public static final Type<Skip> TYPE = typeOf("scene_skip");
        public static final StreamCodec<RegistryFriendlyByteBuf, Skip> CODEC =
                CustomPacketPayload.codec((p, buf) -> buf.writeVarInt(p.instance), buf -> new Skip(buf.readVarInt()));

        @Override
        public Type<Skip> type() {
            return TYPE;
        }
    }
}
