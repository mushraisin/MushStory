package dev.mce.runtime.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.MceServices;
import java.util.Collection;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** {@code /mce quest start|complete|fail|reset|event} and {@code /mce trigger fire|reset}. */
final class QuestCommands {
    private QuestCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> quest() {
        var root = Commands.literal("quest");
        op(root, "start", (p, id) -> MceServices.get().quests().start(p, id));
        op(root, "complete", (p, id) -> MceServices.get().quests().complete(p, id));
        op(root, "fail", (p, id) -> MceServices.get().quests().fail(p, id));
        op(root, "reset", (p, id) -> MceServices.get().quests().reset(p, id));
        root.then(Commands.literal("event")
                .then(Commands.argument("id", ResourceLocationArgument.id())
                        .executes(c -> run(
                                c,
                                self(c),
                                (p, id) -> MceServices.get().quests().event(p, id),
                                "event"))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(c -> run(
                                        c,
                                        EntityArgument.getPlayers(c, "targets"),
                                        (p, id) -> MceServices.get().quests().event(p, id),
                                        "event")))));
        return root;
    }

    static LiteralArgumentBuilder<CommandSourceStack> trigger() {
        return Commands.literal("trigger")
                .then(Commands.literal("fire")
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                        MceServices.get()
                                                .stories()
                                                .current()
                                                .triggers()
                                                .keySet(),
                                        b))
                                .executes(c -> run(
                                        c,
                                        self(c),
                                        (p, id) -> MceServices.get().triggers().fire(p, id),
                                        "trigger"))))
                .then(Commands.literal("reset")
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .executes(c -> {
                                    ResourceLocation id = ResourceLocationArgument.getId(c, "id");
                                    MceServices.get().triggers().reset(id);
                                    c.getSource()
                                            .sendSuccess(
                                                    () -> Component.translatable(
                                                            "mce.command.trigger.reset", id.toString()),
                                                    true);
                                    return 1;
                                })));
    }

    private static void op(
            LiteralArgumentBuilder<CommandSourceStack> root,
            String name,
            BiConsumer<ServerPlayer, ResourceLocation> action) {
        root.then(Commands.literal(name)
                .then(Commands.argument("id", ResourceLocationArgument.id())
                        .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                MceServices.get().stories().current().quests().keySet(), b))
                        .executes(c -> run(c, self(c), action, name))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(c -> run(c, EntityArgument.getPlayers(c, "targets"), action, name)))));
    }

    private static Collection<ServerPlayer> self(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        return List.of(c.getSource().getPlayerOrException());
    }

    private static int run(
            CommandContext<CommandSourceStack> c,
            Collection<ServerPlayer> targets,
            BiConsumer<ServerPlayer, ResourceLocation> action,
            String what) {
        ResourceLocation id = ResourceLocationArgument.getId(c, "id");
        targets.forEach(p -> action.accept(p, id));
        c.getSource()
                .sendSuccess(
                        () -> Component.translatable("mce.command.quest." + what, id.toString(), targets.size()), true);
        return targets.size();
    }
}
