package dev.mce.runtime.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.model.VariableDecl;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /mce reset <story> [players]}: the story starts from zero for these players (D22): quests,
 * variables, triggers, who they have met and answers that can be picked only once. World variables
 * and triggers are shared, so they start over for everyone; so do blocks, doors and characters the story moved (D65).
 */
public final class ResetCommand {
    private ResetCommand() {}

    /** {@code /mce start <story>}: from zero and right away from its start (D54). */
    static LiteralArgumentBuilder<CommandSourceStack> start() {
        return Commands.literal("start")
                .then(Commands.argument("story", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(stories(), b))
                        .executes(c -> {
                            String story = StringArgumentType.getString(c, "story");
                            if (begin(c.getSource().getPlayerOrException(), story)) return 1;
                            c.getSource().sendFailure(Component.translatable("mce.command.start.none", story));
                            return 0;
                        }));
    }

    /** False when the story has no start; then nothing is reset either. */
    public static boolean begin(ServerPlayer p, String story) {
        boolean can = MceServices.get().stories().current().projects().values().stream()
                .anyMatch(s -> s.id().getNamespace().equals(story) && s.start().isPresent());
        if (!can) return false;
        reset(p, story);
        return MceServices.get().progress().start(p, story);
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("reset")
                .then(Commands.argument("story", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(stories(), b))
                        .executes(c -> run(c, List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(c -> run(c, EntityArgument.getPlayers(c, "targets")))));
    }

    /** {@code /mce signal <name> [players]}: a data pack, a command block or another mod starts what waits for it (D202). */
    static LiteralArgumentBuilder<CommandSourceStack> signal() {
        return Commands.literal("signal")
                .then(Commands.argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                MceServices.get().stories().current().triggers().values().stream()
                                        .filter(t -> t.when() == dev.mce.data.model.Enums.TriggerWhen.SIGNAL)
                                        .flatMap(t -> t.of().stream()),
                                b))
                        .executes(c -> signal(c, List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(c -> signal(c, EntityArgument.getPlayers(c, "targets")))));
    }

    /** {@code /mce event next|again|back}: whoever leads a large event on a server goes through its stages (D277). */
    static LiteralArgumentBuilder<CommandSourceStack> event() {
        var out = Commands.literal("event");
        for (var way : List.of(java.util.Map.entry("next", 1), java.util.Map.entry("again", 0), java.util.Map.entry("back", -1)))
            out.then(Commands.literal(way.getKey()).executes(c -> {
                if (dev.mce.runtime.play.HappeningRun.go(c.getSource().getPlayerOrException(), way.getValue())) return 1;
                c.getSource().sendFailure(Component.translatable("mce.command.event.none"));
                return 0;
            }));
        return out;
    }

    private static int signal(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> targets) {
        var s = new dev.mce.data.model.Journey.Signal(StringArgumentType.getString(c, "name"), false);
        targets.forEach(p -> MceServices.get().triggers().signal(p, s));
        return targets.size();
    }

    private static Set<String> stories() {
        StoryRegistry r = MceServices.get().stories().current();
        Set<String> out = new TreeSet<>();
        Stream.of(r.dialogues(), r.quests(), r.scenes(), r.npcs(), r.triggers(), r.variables(), r.notes(), r.realms(), r.roles(), r.folks(), r.panels())
                .forEach(m -> m.keySet().forEach(id -> out.add(id.getNamespace())));
        return out;
    }

    private static int run(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> targets) {
        String story = StringArgumentType.getString(c, "story");
        if (!stories().contains(story)) {
            c.getSource().sendFailure(Component.translatable("mce.command.reset.unknown", story));
            return 0;
        }
        targets.forEach(p -> reset(p, story));
        c.getSource().sendSuccess(() -> Component.translatable("mce.command.reset.done", story, targets.size()), true);
        return targets.size();
    }

    public static void reset(ServerPlayer p, String story) {
        MceServices mce = MceServices.get();
        StoryRegistry r = mce.stories().current();
        // what is running could change the values again right after the reset
        mce.scenes().stop(p);
        mce.dialogues().stop(p);
        of(r.quests().keySet(), story).forEach(id -> {
            mce.quests().reset(p, id);
            mce.variables().resetQuest(id);
        });
        for (ResourceLocation id : of(r.variables().keySet(), story)) {
            VariableDecl d = r.variables().get(id);
            if (d.scope() != VariableDecl.Scope.QUEST) mce.variables().set(id, p.getUUID(), d.defaultValue());
        }
        of(r.triggers().keySet(), story).forEach(mce.triggers()::reset);
        of(r.npcs().keySet(), story).forEach(id -> mce.npcs().acquaintances().forget(p.getUUID(), id));
        of(r.notes().keySet(), story).forEach(id -> mce.notes().take(p, id));
        mce.progress().forget(p, story);
        mce.dialogues().picked().forget(p.getUUID(), story);
    }

    private static List<ResourceLocation> of(Set<ResourceLocation> ids, String story) {
        return ids.stream().filter(id -> id.getNamespace().equals(story)).toList();
    }
}
