package dev.mce.runtime.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.MceServices;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.scene.SceneDirector;
import java.util.Collection;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** {@code /mce scene play|stop} and {@code /mce anchor set|remove|list} (D1 anchors). */
final class SceneCommands {
    private SceneCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> scene() {
        return Commands.literal("scene")
                .then(Commands.literal("play")
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                        MceServices.get()
                                                .stories()
                                                .current()
                                                .scenes()
                                                .keySet(),
                                        b))
                                .executes(c -> play(c, List.of(c.getSource().getPlayerOrException())))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> play(c, EntityArgument.getPlayers(c, "targets"))))))
                .then(Commands.literal("stop")
                        .executes(c -> stop(c, List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(c -> stop(c, EntityArgument.getPlayers(c, "targets")))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> anchor() {
        return Commands.literal("anchor")
                .then(Commands.literal("set")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(c -> set(c, null))
                                .then(Commands.argument("yaw", FloatArgumentType.floatArg(-360, 360))
                                        .executes(c -> set(c, FloatArgumentType.getFloat(c, "yaw"))))))
                .then(Commands.literal("remove")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        AnchorStore.get(c.getSource().getServer())
                                                .all()
                                                .keySet(),
                                        b))
                                .executes(SceneCommands::remove)))
                .then(Commands.literal("list").executes(SceneCommands::list));
    }

    /** {@code /mce place save <file> <corner> <corner>}: what the editor does with two corners (D90). */
    static LiteralArgumentBuilder<CommandSourceStack> place() {
        return Commands.literal("place")
                .then(Commands.literal("save")
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .then(Commands.argument("from", BlockPosArgument.blockPos())
                                        .then(Commands.argument("to", BlockPosArgument.blockPos())
                                                .executes(SceneCommands::savePlace)))));
    }

    private static int savePlace(CommandContext<CommandSourceStack> c) {
        ResourceLocation id = ResourceLocationArgument.getId(c, "id");
        ResourceLocation file = id.withPath(dev.mce.runtime.story.Builds.DIR + id.getPath() + ".nbt");
        try {
            dev.mce.runtime.authoring.PlaceFiles.save(
                    c.getSource().getLevel(),
                    file,
                    BlockPosArgument.getBlockPos(c, "from"),
                    BlockPosArgument.getBlockPos(c, "to"),
                    "-");
        } catch (java.io.IOException e) {
            c.getSource().sendFailure(Component.translatable("mce.editor.error", e.getMessage()));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.translatable("mce.editor.place_saved", file.toString()), true);
        return 1;
    }

    private static int play(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> targets)
            throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(c, "id");
        ServerPlayer origin = targets.iterator().next();
        SceneDirector.StartResult r = MceServices.get().scenes().start(id, origin, targets);
        switch (r) {
            case STARTED -> {
                // a shared scene also takes players nearby
                int viewers = MceServices.get()
                        .scenes()
                        .watching(origin.getUUID())
                        .map(s -> s.viewerCount())
                        .orElse(targets.size());
                c.getSource()
                        .sendSuccess(
                                () -> Component.translatable("mce.command.scene.started", id.toString(), viewers),
                                true);
            }
            case UNKNOWN_SCENE ->
                c.getSource().sendFailure(Component.translatable("mce.command.scene.unknown", id.toString()));
            case BUSY -> c.getSource().sendFailure(Component.translatable("mce.command.scene.busy"));
        }
        return r == SceneDirector.StartResult.STARTED ? 1 : 0;
    }

    private static int stop(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> targets) {
        int n = 0;
        for (ServerPlayer p : targets) if (MceServices.get().scenes().stop(p)) n++;
        int stopped = n;
        c.getSource().sendSuccess(() -> Component.translatable("mce.command.scene.stopped", stopped), true);
        return n;
    }

    private static int set(CommandContext<CommandSourceStack> c, Float yaw) throws CommandSyntaxException {
        String name = StringArgumentType.getString(c, "name");
        if (!name.matches("[a-z0-9_]+")) {
            c.getSource().sendFailure(Component.translatable("mce.command.anchor.bad_name", name));
            return 0;
        }
        CommandSourceStack src = c.getSource();
        Vec3 pos = src.getPosition();
        // snap to the block centre and to whole degrees so anchors are easy to reproduce
        double x = Math.floor(pos.x) + 0.5, y = Math.floor(pos.y), z = Math.floor(pos.z) + 0.5;
        float rot = yaw != null ? yaw : Math.round(src.getRotation().y / 15f) * 15f;
        AnchorStore.get(src.getServer())
                .put(name, new AnchorStore.Anchor(src.getLevel().dimension(), x, y, z, rot));
        dev.mce.runtime.save.TrialWorld.place(src.getServer(), name);
        src.sendSuccess(
                () -> Component.translatable(
                        "mce.command.anchor.set", name, String.format("%.1f %.1f %.1f", x, y, z), rot),
                true);
        return 1;
    }

    private static int remove(CommandContext<CommandSourceStack> c) {
        String name = StringArgumentType.getString(c, "name");
        boolean ok = AnchorStore.get(c.getSource().getServer()).remove(name);
        if (ok) c.getSource().sendSuccess(() -> Component.translatable("mce.command.anchor.removed", name), true);
        else c.getSource().sendFailure(Component.translatable("mce.command.anchor.unknown", name));
        return ok ? 1 : 0;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        var all = AnchorStore.get(c.getSource().getServer()).all();
        c.getSource().sendSuccess(() -> Component.translatable("mce.command.anchor.list", all.size()), false);
        all.forEach((name, a) -> c.getSource()
                .sendSuccess(
                        () -> Component.literal(String.format(
                                " - %s: %s %.1f %.1f %.1f, yaw %.0f",
                                name, a.dimension().location(), a.x(), a.y(), a.z(), a.yaw())),
                        false));
        return all.size();
    }
}
