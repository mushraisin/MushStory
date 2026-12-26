package dev.mce.runtime.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.MceServices;
import dev.mce.data.model.NpcDef;
import dev.mce.runtime.anim.AnimationService;
import dev.mce.runtime.npc.Leaning;
import dev.mce.runtime.npc.NpcEntity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** {@code /mce anim play <who> <animation>} and {@code stop <who>} for players and characters. */
final class AnimationCommands {
    private AnimationCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("anim")
                .then(Commands.literal("play")
                        .then(Commands.argument("who", EntityArgument.entities())
                                .then(Commands.argument("anim", ResourceLocationArgument.id())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                                MceServices.get()
                                                        .stories()
                                                        .current()
                                                        .animations()
                                                        .keySet(),
                                                b))
                                        .executes(c -> run(c, ResourceLocationArgument.getId(c, "anim"))))))
                .then(Commands.literal("stop")
                        .then(Commands.argument("who", EntityArgument.entities())
                                .executes(c -> run(c, AnimationService.NONE))));
    }

    private static int run(CommandContext<CommandSourceStack> c, ResourceLocation anim) throws CommandSyntaxException {
        AnimationService service = MceServices.get().animations();
        boolean own = EntityArgument.getEntities(c, "who").stream() // a 3D model brings its own along
                .anyMatch(e -> e instanceof NpcEntity n
                        && n.def()
                                .filter(d -> d.model() instanceof NpcDef.GeoModel)
                                .isPresent());
        if (!own && !service.exists(anim)) {
            c.getSource().sendFailure(Component.translatable("mce.command.anim.unknown", anim.toString()));
            return 0;
        }
        int n = 0;
        for (Entity e : EntityArgument.getEntities(c, "who")) {
            if (e instanceof ServerPlayer p) service.play(p, anim, false, 1);
            else if (e instanceof NpcEntity npc) Leaning.show(npc, anim, false);
            else continue;
            n++;
        }
        int count = n;
        c.getSource().sendSuccess(() -> Component.translatable("mce.command.anim.done", anim.toString(), count), true);
        return n;
    }
}
