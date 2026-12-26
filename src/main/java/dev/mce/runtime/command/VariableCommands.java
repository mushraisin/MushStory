package dev.mce.runtime.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.MceServices;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Enums;
import dev.mce.data.model.VariableDecl;
import dev.mce.runtime.variables.VariableStore;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** {@code /mce var list|get|set|add|reset}: look at and change story variables while testing. */
final class VariableCommands {
    private VariableCommands() {}

    private interface Change {
        VariableStore.SetResult apply(VariableStore store, VariableDecl decl, UUID player, String raw);
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("var")
                .then(Commands.literal("list").executes(VariableCommands::list))
                .then(Commands.literal("get")
                        .then(id().executes(c -> show(c, self(c))).then(player().executes(c -> show(c, named(c))))))
                .then(Commands.literal("reset")
                        .then(id().executes(c -> change(c, self(c), "", VariableCommands::reset))
                                .then(player().executes(c -> change(c, named(c), "", VariableCommands::reset)))))
                .then(withValue(
                        "set",
                        (s, d, p, raw) -> parse(d, raw)
                                .map(v -> s.set(d.id(), p, v))
                                .orElse(VariableStore.SetResult.TYPE_MISMATCH)))
                .then(withValue(
                        "add",
                        (s, d, p, raw) -> parse(d, raw)
                                .map(v -> s.apply(d.id(), p, Enums.SetOp.ADD, v))
                                .orElse(VariableStore.SetResult.TYPE_MISMATCH)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> withValue(String name, Change change) {
        return Commands.literal(name)
                .then(id().then(Commands.argument("value", StringArgumentType.string())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                decl(c).map(VariableCommands::examples).orElse(java.util.List.of()), b))
                        .executes(c -> change(c, self(c), StringArgumentType.getString(c, "value"), change))
                        .then(player().executes(
                                        c -> change(c, named(c), StringArgumentType.getString(c, "value"), change)))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> id() {
        return Commands.argument("id", ResourceLocationArgument.id())
                .suggests((c, b) ->
                        SharedSuggestionProvider.suggestResource(variables().keySet(), b));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, net.minecraft.commands.arguments.selector.EntitySelector>
            player() {
        return Commands.argument("player", EntityArgument.player());
    }

    private static Map<ResourceLocation, VariableDecl> variables() {
        return MceServices.get().stories().current().variables();
    }

    private static Optional<VariableDecl> decl(CommandContext<CommandSourceStack> c) {
        return Optional.ofNullable(variables().get(ResourceLocationArgument.getId(c, "id")));
    }

    private static java.util.List<String> examples(VariableDecl d) {
        return d.type() == VariableDecl.Type.BOOL ? java.util.List.of("true", "false") : d.values();
    }

    /** The player who typed the command, or null for the console. */
    private static UUID self(CommandContext<CommandSourceStack> c) {
        return c.getSource().getPlayer() == null
                ? null
                : c.getSource().getPlayer().getUUID();
    }

    private static UUID named(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        return EntityArgument.getPlayer(c, "player").getUUID();
    }

    /** Reads typed text as the declared type; empty when it does not fit. */
    static Optional<Value> parse(VariableDecl d, String raw) {
        try {
            return Optional.of(
                    switch (d.type()) {
                        case BOOL -> {
                            if (!raw.equals("true") && !raw.equals("false")) throw new NumberFormatException(raw);
                            yield Value.of(raw.equals("true"));
                        }
                        case INT -> new Value.Int(Long.parseLong(raw));
                        case FLOAT -> {
                            double v = Double.parseDouble(raw);
                            if (!Double.isFinite(v)) throw new NumberFormatException(raw);
                            yield new Value.Flt(v);
                        }
                        case STRING, ENUM -> new Value.Str(raw);
                    });
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static VariableStore.SetResult reset(VariableStore s, VariableDecl d, UUID player, String raw) {
        return s.set(d.id(), player, d.defaultValue());
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        UUID player = self(c);
        if (variables().isEmpty()) {
            c.getSource().sendSuccess(() -> Component.translatable("mce.command.var.none"), false);
        }
        variables().values().stream()
                .sorted(Comparator.comparing(d -> d.id().toString()))
                .forEach(d -> print(c, d, player));
        return variables().size();
    }

    private static int show(CommandContext<CommandSourceStack> c, UUID player) {
        Optional<VariableDecl> d = decl(c);
        if (d.isEmpty()) return unknown(c);
        print(c, d.get(), player);
        return 1;
    }

    private static int change(CommandContext<CommandSourceStack> c, UUID player, String raw, Change change) {
        Optional<VariableDecl> found = decl(c);
        if (found.isEmpty()) return unknown(c);
        VariableDecl d = found.get();
        VariableStore.SetResult r = change.apply(MceServices.get().variables(), d, player, raw);
        if (r == VariableStore.SetResult.OK) {
            print(c, d, player);
            return 1;
        }
        c.getSource()
                .sendFailure(
                        r == VariableStore.SetResult.NO_PLAYER
                                ? Component.translatable("mce.command.var.no_player", d.id().toString())
                                : Component.translatable(
                                        "mce.command.var.bad_value", raw, d.id().toString(), d.type().id));
        return 0;
    }

    private static int unknown(CommandContext<CommandSourceStack> c) {
        c.getSource()
                .sendFailure(Component.translatable(
                        "mce.command.var.unknown",
                        ResourceLocationArgument.getId(c, "id").toString()));
        return 0;
    }

    private static void print(CommandContext<CommandSourceStack> c, VariableDecl d, UUID player) {
        String value = MceServices.get()
                .variables()
                .get(d.id(), player)
                .map(v -> Value.toJson(v).toString())
                .orElse("?");
        c.getSource()
                .sendSuccess(
                        () -> Component.translatable(
                                "mce.command.var.value", d.id().toString(), value, d.type().id, d.scope().id),
                        false);
    }
}
