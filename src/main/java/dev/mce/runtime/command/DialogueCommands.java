package dev.mce.runtime.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.MceServices;
import dev.mce.runtime.dialogue.DialogueService;
import java.util.Collection;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** {@code /mce dialogue start <id> [targets]} and {@code /mce dialogue stop [targets]}: NPC-less test trigger. */
final class DialogueCommands {
    private DialogueCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("dialogue")
                .then(Commands.literal("start")
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                        service().known(), b))
                                .executes(c -> start(c, List.of(c.getSource().getPlayerOrException())))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> start(c, EntityArgument.getPlayers(c, "targets"))))))
                .then(Commands.literal("stop")
                        .executes(c -> stop(c, List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(c -> stop(c, EntityArgument.getPlayers(c, "targets")))));
    }

    private static DialogueService service() {
        return MceServices.get().dialogues();
    }

    private static int start(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> targets)
            throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(c, "id");
        int started = 0;
        for (ServerPlayer p : targets) {
            if (service().start(p, id) == DialogueService.StartResult.UNKNOWN_DIALOGUE) {
                c.getSource().sendFailure(Component.translatable("mce.command.dialogue.unknown", id.toString()));
                return 0;
            }
            started++;
        }
        int n = started;
        c.getSource().sendSuccess(() -> Component.translatable("mce.command.dialogue.started", id.toString(), n), true);
        return n;
    }

    private static int stop(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> targets) {
        int stopped = 0;
        for (ServerPlayer p : targets) if (service().stop(p)) stopped++;
        int n = stopped;
        c.getSource().sendSuccess(() -> Component.translatable("mce.command.dialogue.stopped", n), true);
        return n;
    }
}
