package dev.mce.runtime.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.MceServices;
import dev.mce.data.model.Contact;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** {@code /mce effect <id> at <pos>} and {@code /mce effect <id> on <who> [spot]} (D61). */
final class EffectCommands {
    private EffectCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        var spot = Commands.argument("spot", com.mojang.brigadier.arguments.StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                        java.util.Arrays.stream(Contact.values()).map(x -> x.id), b))
                .executes(c -> on(c, c.getArgument("spot", String.class)));
        var id = Commands.argument("effect", ResourceLocationArgument.id())
                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                        MceServices.get().stories().current().effects().keySet(), b))
                .then(Commands.literal("at")
                        .then(Commands.argument("pos", Vec3Argument.vec3())
                                .executes(c -> at(c, Vec3Argument.getVec3(c, "pos")))))
                .then(Commands.literal("on")
                        .then(Commands.argument("who", EntityArgument.entities())
                                .executes(c -> on(c, ""))
                                .then(spot)));
        return Commands.literal("effect").then(id);
    }

    private static Optional<ResourceLocation> known(CommandContext<CommandSourceStack> c) {
        ResourceLocation id = ResourceLocationArgument.getId(c, "effect");
        if (MceServices.get().effects().exists(id)) return Optional.of(id);
        c.getSource().sendFailure(Component.translatable("mce.command.effect.unknown", id.toString()));
        return Optional.empty();
    }

    private static int at(CommandContext<CommandSourceStack> c, Vec3 pos) {
        Optional<ResourceLocation> id = known(c);
        id.ifPresent(e -> MceServices.get()
                .effects()
                .at(c.getSource().getLevel(), e, pos, c.getSource().getRotation().y, 0, 1));
        return id.isPresent() ? 1 : 0;
    }

    private static int on(CommandContext<CommandSourceStack> c, String spot) throws CommandSyntaxException {
        Optional<ResourceLocation> id = known(c);
        if (id.isEmpty()) return 0;
        Optional<Contact> at = java.util.Arrays.stream(Contact.values())
                .filter(x -> x.id.equals(spot))
                .findFirst();
        int n = 0;
        for (Entity e : EntityArgument.getEntities(c, "who")) {
            MceServices.get().effects().on(e, id.get(), at, Vec3.ZERO, 0, 1);
            n++;
        }
        return n;
    }
}
