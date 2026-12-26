package dev.mce.runtime.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.MceServices;
import dev.mce.data.validate.Issue;
import dev.mce.runtime.authoring.SceneBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** {@code /mce pack ...} (fork, export, import, list) and {@code /mce create ...} (scene Creator Mode). */
final class AuthoringCommands {
    private AuthoringCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> pack() {
        return Commands.literal("pack")
                .then(Commands.literal("list").executes(c -> {
                    List<String> packs =
                            io(c, () -> MceServices.get().authoring().packs());
                    if (packs == null) return 0;
                    c.getSource()
                            .sendSuccess(
                                    () -> Component.translatable(
                                            "mce.command.pack.list", packs.size(), String.join(", ", packs)),
                                    false);
                    return packs.size();
                }))
                .then(Commands.literal("fork")
                        .then(Commands.argument("namespace", StringArgumentType.word())
                                .executes(c -> fork(c, false))
                                .then(Commands.literal("replace").executes(c -> fork(c, true)))))
                .then(Commands.literal("export")
                        .then(Commands.argument("namespace", StringArgumentType.word())
                                .executes(c -> export(c, "1.0.0"))
                                .then(Commands.argument("version", StringArgumentType.word())
                                        .executes(c -> export(c, StringArgumentType.getString(c, "version"))))))
                .then(Commands.literal("import")
                        .then(Commands.argument("file", StringArgumentType.string())
                                .suggests((c, b) -> {
                                    try {
                                        return SharedSuggestionProvider.suggest(
                                                MceServices.get().authoring().packs().stream()
                                                        .map(s -> "\"" + s + "\""),
                                                b);
                                    } catch (IOException e) {
                                        return b.buildFuture();
                                    }
                                })
                                .executes(c -> {
                                    String file = StringArgumentType.getString(c, "file");
                                    var in = io(
                                            c,
                                            () -> MceServices.get()
                                                    .authoring()
                                                    .importPack(c.getSource().getServer(), file));
                                    if (in == null) return 0;
                                    c.getSource()
                                            .sendSuccess(
                                                    () -> Component.translatable(
                                                            "mce.command.pack.imported",
                                                            in.manifest().namespace(),
                                                            in.manifest().version(),
                                                            in.files().size()),
                                                    true);
                                    return 1;
                                })));
    }

    static LiteralArgumentBuilder<CommandSourceStack> create() {
        return Commands.literal("create")
                .then(Commands.literal("scene")
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                        MceServices.get()
                                                .stories()
                                                .current()
                                                .scenes()
                                                .keySet(),
                                        b))
                                .executes(c -> begin(c, null))
                                .then(Commands.argument("anchor", StringArgumentType.word())
                                        .executes(c -> begin(c, StringArgumentType.getString(c, "anchor"))))))
                .then(Commands.literal("cam")
                        .executes(c -> step(c, p -> builder().camera(p, 60, false)))
                        .then(Commands.argument("gap", IntegerArgumentType.integer(1, 6000))
                                .executes(c -> step(
                                        c, p -> builder().camera(p, IntegerArgumentType.getInteger(c, "gap"), false)))
                                .then(Commands.argument("cut", BoolArgumentType.bool())
                                        .executes(c -> step(
                                                c,
                                                p -> builder()
                                                        .camera(
                                                                p,
                                                                IntegerArgumentType.getInteger(c, "gap"),
                                                                BoolArgumentType.getBool(c, "cut")))))))
                .then(Commands.literal("say")
                        .then(Commands.argument("ticks", IntegerArgumentType.integer(10, 600))
                                .then(Commands.argument("text", StringArgumentType.greedyString())
                                        .executes(c -> step(
                                                c,
                                                p -> builder()
                                                        .say(
                                                                p,
                                                                IntegerArgumentType.getInteger(c, "ticks"),
                                                                null,
                                                                StringArgumentType.getString(c, "text")))))
                                .then(Commands.literal("as")
                                        .then(Commands.argument("speaker", ResourceLocationArgument.id())
                                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                                        MceServices.get()
                                                                .stories()
                                                                .current()
                                                                .npcs()
                                                                .keySet(),
                                                        b))
                                                .then(Commands.argument("text", StringArgumentType.greedyString())
                                                        .executes(c -> step(
                                                                c,
                                                                p -> builder()
                                                                        .say(
                                                                                p,
                                                                                IntegerArgumentType.getInteger(
                                                                                        c, "ticks"),
                                                                                ResourceLocationArgument.getId(
                                                                                        c, "speaker"),
                                                                                StringArgumentType.getString(
                                                                                        c, "text")))))))))
                .then(Commands.literal("remove")
                        .executes(c -> step(c, p -> builder().removeLast(p))))
                .then(Commands.literal("undo")
                        .executes(c -> step(c, p -> builder().undo(p, false))))
                .then(Commands.literal("redo")
                        .executes(c -> step(c, p -> builder().undo(p, true))))
                .then(Commands.literal("info").executes(c -> step(c, p -> SceneBuilder.Result.OK)))
                .then(Commands.literal("save").executes(c -> save(c, false)))
                .then(Commands.literal("play").executes(c -> save(c, true)))
                .then(Commands.literal("exit").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (builder().leave(p) != SceneBuilder.Result.OK) return fail(c, "mce.command.create.no_draft");
                    c.getSource().sendSuccess(() -> Component.translatable("mce.command.create.exit"), false);
                    return 1;
                }));
    }

    private static SceneBuilder builder() {
        return MceServices.get().authoring().builder();
    }

    private static int begin(CommandContext<CommandSourceStack> c, String anchor) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ResourceLocation id = ResourceLocationArgument.getId(c, "id");
        String a = anchor != null ? anchor : id.getPath().replace('/', '_');
        return switch (builder().begin(p, id, a)) {
            case OK -> {
                c.getSource()
                        .sendSuccess(() -> Component.translatable("mce.command.create.begin", id.toString()), false);
                yield 1;
            }
            case LOCKED -> fail(c, "mce.command.create.locked");
            case BUSY -> fail(c, "mce.command.create.busy");
            default -> 0;
        };
    }

    private static int step(CommandContext<CommandSourceStack> c, Function<ServerPlayer, SceneBuilder.Result> action)
            throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SceneBuilder.Result r = action.apply(p);
        if (r == SceneBuilder.Result.NO_DRAFT) return fail(c, "mce.command.create.no_draft");
        if (r == SceneBuilder.Result.NOTHING) return fail(c, "mce.command.create.nothing");
        String summary = builder().summary(p).orElse("");
        c.getSource().sendSuccess(() -> Component.literal(summary).withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int save(CommandContext<CommandSourceStack> c, boolean play) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        var id = builder().draftId(p);
        if (id.isEmpty()) return fail(c, "mce.command.create.no_draft");
        List<Issue> errors = io(c, () -> builder().save(p));
        if (errors == null) return 0;
        if (!errors.isEmpty()) {
            errors.forEach(i -> c.getSource().sendFailure(Component.literal(i.path() + ": " + i.message())));
            return 0;
        }
        c.getSource()
                .sendSuccess(
                        () -> Component.translatable(
                                "mce.command.create.saved", id.get().toString()),
                        true);
        if (play) {
            builder().leave(p);
            MceServices.get().scenes().start(id.get(), p, List.of(p));
        }
        return 1;
    }

    private static int fork(CommandContext<CommandSourceStack> c, boolean replace) {
        String ns = StringArgumentType.getString(c, "namespace");
        Integer n = io(c, () -> MceServices.get().authoring().fork(c.getSource().getServer(), ns, replace));
        if (n == null) return 0;
        c.getSource().sendSuccess(() -> Component.translatable("mce.command.pack.forked", ns, n), true);
        return n;
    }

    private static int export(CommandContext<CommandSourceStack> c, String version) {
        String ns = StringArgumentType.getString(c, "namespace");
        Path out =
                io(c, () -> MceServices.get().authoring().export(c.getSource().getServer(), ns, version));
        if (out == null) return 0;
        c.getSource().sendSuccess(() -> Component.translatable("mce.command.pack.exported", ns, out.toString()), true);
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> c, String key) {
        c.getSource().sendFailure(Component.translatable(key));
        return 0;
    }

    private interface Io<T> {
        T run() throws IOException;
    }

    private static <T> T io(CommandContext<CommandSourceStack> c, Io<T> body) {
        try {
            return body.run();
        } catch (IOException | RuntimeException e) {
            c.getSource().sendFailure(Component.translatable("mce.command.pack.error", String.valueOf(e.getMessage())));
            return null;
        }
    }
}
