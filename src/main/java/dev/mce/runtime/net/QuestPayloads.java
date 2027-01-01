package dev.mce.runtime.net;

import dev.mce.data.model.ProjectDef;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Quest payloads: the player's journal (sent on change) and short notifications. */
public final class QuestPayloads {
    private QuestPayloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("mce", path));
    }

    /** @param answer what is written under a thought that is closed; {@code have}/{@code need} show "3/8" for kill and collect objectives (need 1 otherwise). */
    public record Objective(String kind, String textKey, boolean done, boolean optional, int have, int need, Optional<String> answer) {
        static Objective read(FriendlyByteBuf b) {
            return new Objective(
                    b.readUtf(), b.readUtf(), b.readBoolean(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readOptional(x -> x.readUtf()));
        }

        void write(FriendlyByteBuf b) {
            b.writeUtf(kind);
            b.writeUtf(textKey);
            b.writeBoolean(done);
            b.writeBoolean(optional);
            b.writeVarInt(have);
            b.writeVarInt(need);
            b.writeOptional(answer, (x, a) -> x.writeUtf(a));
        }
    }

    /** {@code status}: 1 active, 2 completed, 3 failed. {@code marker}: world point of the current objective. */
    public record Quest(
            String id,
            String titleKey,
            Optional<String> descKey,
            int status,
            List<Objective> objectives,
            Optional<Vec3> marker,
            long order) {
        /** What the hero thinks, no task (D255). */
        public boolean thoughts() {
            return !objectives.isEmpty() && objectives.stream().allMatch(o -> o.kind().equals("think"));
        }

        static Quest read(FriendlyByteBuf b) {
            String id = b.readUtf(), title = b.readUtf();
            Optional<String> desc = b.readBoolean() ? Optional.of(b.readUtf()) : Optional.empty();
            int status = b.readByte();
            int n = Math.min(b.readVarInt(), 64);
            List<Objective> obj = new ArrayList<>(n);
            for (int i = 0; i < n; i++) obj.add(Objective.read(b));
            Optional<Vec3> marker = b.readBoolean()
                    ? Optional.of(new Vec3(b.readDouble(), b.readDouble(), b.readDouble()))
                    : Optional.empty();
            return new Quest(id, title, desc, status, obj, marker, b.readVarLong());
        }

        void write(FriendlyByteBuf b) {
            b.writeUtf(id);
            b.writeUtf(titleKey);
            b.writeBoolean(descKey.isPresent());
            descKey.ifPresent(b::writeUtf);
            b.writeByte(status);
            b.writeVarInt(objectives.size());
            objectives.forEach(o -> o.write(b));
            b.writeBoolean(marker.isPresent());
            marker.ifPresent(m -> {
                b.writeDouble(m.x);
                b.writeDouble(m.y);
                b.writeDouble(m.z);
            });
            b.writeVarLong(order);
        }
    }

    /** @param tasks when the box with the quest is on the screen */
    public record Journal(List<Quest> quests, ProjectDef.Tasks tasks) implements CustomPacketPayload {
        public static final Type<Journal> TYPE = typeOf("quest_journal");
        public static final StreamCodec<RegistryFriendlyByteBuf, Journal> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeVarInt(p.quests.size());
                    p.quests.forEach(q -> q.write(b));
                    b.writeEnum(p.tasks);
                },
                b -> {
                    int n = Math.min(b.readVarInt(), 1024);
                    List<Quest> list = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) list.add(Quest.read(b));
                    return new Journal(list, b.readEnum(ProjectDef.Tasks.class));
                });

        @Override
        public Type<Journal> type() {
            return TYPE;
        }
    }

    /** {@code kind}: 0 started, 1 objective done, 2 completed, 3 failed, 8 a thought, 9 what a thought was answered with. */
    public record Notify(int kind, String titleKey, Optional<String> textKey) implements CustomPacketPayload {
        public static final Type<Notify> TYPE = typeOf("quest_notify");
        public static final StreamCodec<RegistryFriendlyByteBuf, Notify> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeByte(p.kind);
                    b.writeUtf(p.titleKey);
                    b.writeBoolean(p.textKey.isPresent());
                    p.textKey.ifPresent(b::writeUtf);
                },
                b -> new Notify(
                        b.readByte(), b.readUtf(), b.readBoolean() ? Optional.of(b.readUtf()) : Optional.empty()));

        @Override
        public Type<Notify> type() {
            return TYPE;
        }
    }
}
