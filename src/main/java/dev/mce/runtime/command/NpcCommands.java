package dev.mce.runtime.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Together;
import dev.mce.runtime.npc.NpcEntity;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** {@code /mce npc spawn <id>}, {@code /mce npc remove}, {@code /mce npc list}. */
final class NpcCommands {
    private static final double NEAR = 6;
    private static final double LIST_RANGE = 64;

    private NpcCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("npc")
                .then(Commands.literal("spawn")
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                        MceServices.get()
                                                .stories()
                                                .current()
                                                .npcs()
                                                .keySet(),
                                        b))
                                .executes(NpcCommands::spawn)))
                .then(Commands.literal("together")
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                        MceServices.get()
                                                .stories()
                                                .current()
                                                .npcs()
                                                .keySet(),
                                        b))
                                .then(Commands.argument("how", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                                Arrays.stream(Together.values()).map(t -> t.id), b))
                                        .executes(NpcCommands::together))))
                .then(Commands.literal("remove").executes(NpcCommands::remove))
                .then(Commands.literal("list").executes(NpcCommands::list));
    }

    /** Tries out what a "together" action does, with the one who typed it. */
    private static int together(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(c, "id");
        Optional<Together> how = Arrays.stream(Together.values())
                .filter(t -> t.id.equals(StringArgumentType.getString(c, "how")))
                .findFirst();
        ServerPlayer player = c.getSource().getPlayerOrException();
        boolean ok = how.isPresent()
                && MceServices.get()
                        .npcs()
                        .pairs()
                        .start(player, new Action.Pair(Optional.of(id), how.get(), Optional.empty(), 1, true));
        if (!ok) c.getSource().sendFailure(Component.translatable("mce.command.npc.not_together", id.toString()));
        return ok ? 1 : 0;
    }

    private static int spawn(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(c, "id");
        CommandSourceStack src = c.getSource();
        if (MceServices.get().npcs().def(id).isEmpty()) {
            src.sendFailure(Component.translatable("mce.command.npc.unknown", id.toString()));
            return 0;
        }
        Vec3 pos = src.getPosition();
        // face the one who placed it
        float yaw = src.getRotation().y + 180f;
        MceServices.get().npcs().spawn(src.getLevel(), id, pos, yaw);
        src.sendSuccess(() -> Component.translatable("mce.command.npc.spawned", id.toString()), true);
        return 1;
    }

    private static List<NpcEntity> near(CommandSourceStack src, double range) {
        Vec3 pos = src.getPosition();
        return src
                .getLevel()
                .getEntitiesOfClass(
                        NpcEntity.class,
                        new net.minecraft.world.phys.AABB(pos, pos).inflate(range),
                        n -> !n.sceneActor())
                .stream()
                .sorted(Comparator.comparingDouble(n -> n.distanceToSqr(pos)))
                .toList();
    }

    private static int remove(CommandContext<CommandSourceStack> c) {
        List<NpcEntity> list = near(c.getSource(), NEAR);
        if (list.isEmpty()) {
            c.getSource().sendFailure(Component.translatable("mce.command.npc.none_near"));
            return 0;
        }
        NpcEntity npc = list.get(0);
        String id = npc.npcId().map(ResourceLocation::toString).orElse("?");
        npc.discard();
        c.getSource().sendSuccess(() -> Component.translatable("mce.command.npc.removed", id), true);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        List<NpcEntity> list = near(c.getSource(), LIST_RANGE);
        c.getSource().sendSuccess(() -> Component.translatable("mce.command.npc.list", list.size()), false);
        Vec3 pos = c.getSource().getPosition();
        for (NpcEntity n : list) {
            String line = String.format(
                    " - %s at %.0f %.0f %.0f (%.0f m)",
                    n.npcId().map(ResourceLocation::toString).orElse("?"),
                    n.getX(),
                    n.getY(),
                    n.getZ(),
                    Math.sqrt(n.distanceToSqr(pos)));
            c.getSource().sendSuccess(() -> Component.literal(line), false);
        }
        return list.size();
    }
}
