package dev.mce.runtime.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.MceServices;
import java.util.Collection;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** {@code /mce note give|take <id> [players]} (D42). */
final class NoteCommands {
    private NoteCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        var root = Commands.literal("note");
        op(root, "give", (p, id) -> MceServices.get().notes().give(p, id, true));
        op(root, "take", (p, id) -> MceServices.get().notes().take(p, id));
        return root;
    }

    private static void op(
            LiteralArgumentBuilder<CommandSourceStack> root,
            String name,
            BiPredicate<ServerPlayer, ResourceLocation> action) {
        root.then(Commands.literal(name)
                .then(Commands.argument("id", ResourceLocationArgument.id())
                        .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                MceServices.get().stories().current().notes().keySet(), b))
                        .executes(c -> run(c, List.of(c.getSource().getPlayerOrException()), action, name))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(c -> run(c, EntityArgument.getPlayers(c, "targets"), action, name)))));
    }

    private static int run(
            CommandContext<CommandSourceStack> c,
            Collection<ServerPlayer> targets,
            BiPredicate<ServerPlayer, ResourceLocation> action,
            String name)
            throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(c, "id");
        int done = (int) targets.stream().filter(p -> action.test(p, id)).count();
        if (done == 0) {
            c.getSource().sendFailure(Component.translatable("mce.command.note.none", id.toString()));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.translatable("mce.command.note." + name, id.toString(), done), true);
        return done;
    }
}
