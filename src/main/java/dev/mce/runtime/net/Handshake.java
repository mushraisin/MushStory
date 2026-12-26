package dev.mce.runtime.net;

import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Version check while joining (M8, D15). The play channel itself is registered with a fixed
 * wire version, so NeoForge never refuses it with its generic text; instead the server asks the
 * client for its {@link MceNetwork#PROTOCOL} and mod version and disconnects with a message that
 * names both versions when they differ.
 */
public final class Handshake {
    public static final ConfigurationTask.Type TASK =
            new ConfigurationTask.Type(ResourceLocation.fromNamespaceAndPath("mce", "handshake"));

    /** Server -> client: what the server runs. Client -> server: what the client runs. */
    public record Hello(String protocol, String modVersion) implements CustomPacketPayload {
        public static final Type<Hello> TO_CLIENT = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "hello"));
        public static final StreamCodec<ByteBuf, Hello> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32),
                Hello::protocol,
                ByteBufCodecs.stringUtf8(64),
                Hello::modVersion,
                Hello::new);

        @Override
        public Type<Hello> type() {
            return TO_CLIENT;
        }
    }

    public record Reply(String protocol, String modVersion) implements CustomPacketPayload {
        public static final Type<Reply> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "hello_reply"));
        public static final StreamCodec<ByteBuf, Reply> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32),
                Reply::protocol,
                ByteBufCodecs.stringUtf8(64),
                Reply::modVersion,
                Reply::new);

        @Override
        public Type<Reply> type() {
            return TYPE;
        }
    }

    private final String modVersion;

    public Handshake(String modVersion) {
        this.modVersion = modVersion;
    }

    void register(PayloadRegistrar r) {
        r.configurationToClient(
                Hello.TO_CLIENT, Hello.CODEC, (p, c) -> c.reply(new Reply(MceNetwork.PROTOCOL, modVersion)));
        r.configurationToServer(Reply.TYPE, Reply.CODEC, this::onReply);
    }

    public void onRegisterTasks(RegisterConfigurationTasksEvent event) {
        if (event.getListener().hasChannel(Hello.TO_CLIENT)) event.register(new Task());
    }

    private void onReply(Reply reply, IPayloadContext c) {
        Component problem = check(reply);
        if (problem != null) {
            c.disconnect(problem);
        } else {
            c.finishCurrentTask(TASK);
        }
    }

    /** Null when the client may join. */
    Component check(Reply reply) {
        if (reply.protocol().equals(MceNetwork.PROTOCOL)) return null;
        return Component.translatableWithFallback(
                "mce.handshake.mismatch",
                "This server runs MCE %s, you have MCE %s. Install the same version to join.",
                modVersion,
                reply.modVersion());
    }

    private final class Task implements ICustomConfigurationTask {
        @Override
        public void run(Consumer<CustomPacketPayload> sender) {
            sender.accept(new Hello(MceNetwork.PROTOCOL, modVersion));
        }

        @Override
        public ConfigurationTask.Type type() {
            return TASK;
        }
    }
}
