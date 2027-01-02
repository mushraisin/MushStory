package dev.mce.runtime.net;

import dev.mce.data.model.FaceDef;
import dev.mce.data.model.Figure;
import dev.mce.data.model.Lamp;
import dev.mce.data.model.Manner;
import dev.mce.data.model.Routine;
import dev.mce.data.model.NpcDef;
import dev.mce.runtime.story.GeoFiles;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** NPC payloads: the per-player NPC table (names already resolved, D10) and barks. */
public final class NpcPayloads {
    /** Before the id of a player: what is seen on them now, and what their own body wears (D268). */
    public static final String WORN = "mce:worn/", OWN = "mce:own/";

    private NpcPayloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("mce", path));
    }

    /**
     * How one NPC looks to this player. {@code nameplate}: 0 always, 1 near, 2 never.
     * {@code bubbles}: barks over the head, otherwise above the hotbar.
     * {@code skin} is a texture id, "default" or "default_slim"; empty for non-player models.
     */
    public record Entry(
            String id,
            String nameKey,
            int color,
            Optional<String> skin,
            boolean slim,
            int nameplate,
            Optional<String> promptKey,
            float promptRange,
            Optional<Geo> geo,
            boolean bubbles,
            Manner manner,
            FaceDef face,
            Optional<Lamp> light,
            Optional<String> aura,
            List<String> gifts,
            boolean mark,
            Figure figure,
            float grown,
            Routine.Held held) {
        private static Optional<ResourceLocation> maybe(FriendlyByteBuf buf) {
            return buf.readBoolean() ? Optional.of(buf.readResourceLocation()) : Optional.empty();
        }

        private static void maybe(FriendlyByteBuf buf, Optional<ResourceLocation> id) {
            buf.writeBoolean(id.isPresent());
            id.ifPresent(buf::writeResourceLocation);
        }

        static Entry read(FriendlyByteBuf buf) {
            return new Entry(
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readInt(),
                    buf.readBoolean() ? Optional.of(buf.readUtf()) : Optional.empty(),
                    buf.readBoolean(),
                    buf.readByte(),
                    buf.readBoolean() ? Optional.of(buf.readUtf()) : Optional.empty(),
                    buf.readFloat(),
                    buf.readBoolean()
                            ? Optional.of(new Geo(
                                    buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readFloat(), buf.readBoolean()))
                            : Optional.empty(),
                    buf.readBoolean(),
                    Manner.of(maybe(buf), maybe(buf), maybe(buf), buf.readBoolean()),
                    new FaceDef(
                            buf.readBoolean(),
                            buf.readBoolean(),
                            buf.readBoolean(),
                            new FaceDef.Marks(boxes(buf), boxes(buf), boxes(buf), boxes(buf)),
                            new FaceDef.Colors(color(buf), color(buf), color(buf), color(buf))),
                    buf.readBoolean() ? Optional.of(Lamp.read(buf)) : Optional.empty(),
                    buf.readBoolean() ? Optional.of(buf.readUtf()) : Optional.empty(),
                    buf.readList(FriendlyByteBuf::readUtf),
                    buf.readBoolean(),
                    buf.readEnum(Figure.class),
                    buf.readFloat(),
                    new Routine.Held(maybe(buf), maybe(buf), buf.readList(FriendlyByteBuf::readResourceLocation)));
        }

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(id);
            buf.writeUtf(nameKey);
            buf.writeInt(color);
            buf.writeBoolean(skin.isPresent());
            skin.ifPresent(buf::writeUtf);
            buf.writeBoolean(slim);
            buf.writeByte(nameplate);
            buf.writeBoolean(promptKey.isPresent());
            promptKey.ifPresent(buf::writeUtf);
            buf.writeFloat(promptRange);
            buf.writeBoolean(geo.isPresent());
            geo.ifPresent(g -> {
                buf.writeUtf(g.model());
                buf.writeUtf(g.texture());
                buf.writeUtf(g.animations());
                buf.writeFloat(g.scale());
                buf.writeBoolean(g.glass());
            });
            buf.writeBoolean(bubbles);
            maybe(buf, manner.idle());
            maybe(buf, manner.walk());
            maybe(buf, manner.run());
            buf.writeBoolean(manner.lively());
            buf.writeBoolean(face.eyes());
            buf.writeBoolean(face.brows());
            buf.writeBoolean(face.mouth());
            boxes(buf, face.marks().eyes());
            boxes(buf, face.marks().pupils());
            boxes(buf, face.marks().brows());
            boxes(buf, face.marks().mouth());
            color(buf, face.colors().eyes());
            color(buf, face.colors().pupils());
            color(buf, face.colors().brows());
            color(buf, face.colors().mouth());
            buf.writeBoolean(light.isPresent());
            light.ifPresent(l -> l.write(buf));
            buf.writeBoolean(aura.isPresent());
            aura.ifPresent(buf::writeUtf);
            buf.writeCollection(gifts, FriendlyByteBuf::writeUtf);
            buf.writeBoolean(mark);
            buf.writeEnum(figure);
            buf.writeFloat(grown);
            maybe(buf, held.hand());
            maybe(buf, held.offhand());
            buf.writeCollection(held.wears(), FriendlyByteBuf::writeResourceLocation);
        }

        private static void color(FriendlyByteBuf buf, Optional<Integer> rgb) {
            buf.writeInt(rgb.orElse(-1));
        }

        private static Optional<Integer> color(FriendlyByteBuf buf) {
            int rgb = buf.readInt();
            return rgb < 0 ? Optional.empty() : Optional.of(rgb);
        }

        /** Parts of the face; -1 when nobody marked them. */
        private static void boxes(FriendlyByteBuf buf, Optional<List<FaceDef.Box>> all) {
            buf.writeByte(all.map(List::size).orElse(-1));
            all.ifPresent(l -> l.forEach(b -> {
                buf.writeFloat(b.x());
                buf.writeFloat(b.y());
                buf.writeFloat(b.width());
                buf.writeFloat(b.height());
            }));
        }

        private static Optional<List<FaceDef.Box>> boxes(FriendlyByteBuf buf) {
            int n = buf.readByte();
            if (n < 0) return Optional.empty();
            List<FaceDef.Box> out = new ArrayList<>();
            for (int i = 0; i < n; i++)
                out.add(new FaceDef.Box(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));
            return Optional.of(List.copyOf(out));
        }
    }

    /** GeckoLib asset ids of a {@code geckolib} model NPC. */
    public record Geo(String model, String texture, String animations, float scale, boolean glass) {
        /** What is not named lies beside the model. */
        public static Geo of(NpcDef.GeoModel g) {
            return new Geo(
                    g.model().toString(),
                    g.texture().orElse(GeoFiles.beside(g.model(), ".png")).toString(),
                    g.animations().orElse(GeoFiles.beside(g.model(), GeoFiles.MOVES)).toString(),
                    (float) g.scale(),
                    g.glass());
        }
    }

    public record Table(List<Entry> entries) implements CustomPacketPayload {
        public static final Type<Table> TYPE = typeOf("npc_table");
        public static final StreamCodec<RegistryFriendlyByteBuf, Table> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeVarInt(p.entries.size());
                    p.entries.forEach(e -> e.write(buf));
                },
                buf -> {
                    int n = Math.min(buf.readVarInt(), 4096);
                    List<Entry> list = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) list.add(Entry.read(buf));
                    return new Table(list);
                });

        @Override
        public Type<Table> type() {
            return TYPE;
        }
    }

    /** A speech bubble over an NPC for {@code ticks}. */
    /** How sure a watcher is about this player (D31): 0..20, or {@link #SPOTTED}. */
    public record Notice(int entityId, int level) implements CustomPacketPayload {
        public static final int SPOTTED = 100;
        public static final Type<Notice> TYPE = typeOf("npc_notice");
        public static final StreamCodec<RegistryFriendlyByteBuf, Notice> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeVarInt(p.entityId);
                    buf.writeByte(p.level);
                },
                buf -> new Notice(buf.readVarInt(), buf.readByte()));

        @Override
        public Type<Notice> type() {
            return TYPE;
        }
    }

    public record Bark(int entityId, String textKey, int ticks) implements CustomPacketPayload {
        public static final Type<Bark> TYPE = typeOf("npc_bark");
        public static final StreamCodec<RegistryFriendlyByteBuf, Bark> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeVarInt(p.entityId);
                    buf.writeUtf(p.textKey);
                    buf.writeVarInt(p.ticks);
                },
                buf -> new Bark(buf.readVarInt(), buf.readUtf(), buf.readVarInt()));

        @Override
        public Type<Bark> type() {
            return TYPE;
        }
    }
}
