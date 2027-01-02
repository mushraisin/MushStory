package dev.mce.runtime.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import dev.mce.MceServices;
import dev.mce.core.MceInfo;
import dev.mce.data.validate.Issue;
import dev.mce.data.validate.Severity;
import dev.mce.data.validate.ValidationReport;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Root of the {@code /mce} command tree. Later milestones attach their subcommands here
 * (dialogue in M3, scene in M4, editor in M7) so there is one entry point.
 */
public final class MceCommands {
    private static final int SHOWN_ISSUES = 10;

    private MceCommands() {}

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("mce")
                .then(Commands.literal("version").executes(MceCommands::version))
                .then(Commands.literal("help").executes(MceCommands::help))
                .then(Commands.literal("status").requires(MceCommands::admin).executes(MceCommands::status))
                .then(Commands.literal("anew").requires(s -> s.hasPermission(3)).executes(c -> {
                    dev.mce.runtime.save.Beginning.anew(c.getSource().getServer());
                    c.getSource().sendSuccess(() -> Component.translatable("mce.command.anew"), true);
                    return 1;
                }))
                .then(Commands.literal("validate").requires(MceCommands::admin).executes(MceCommands::validate))
                .then(DialogueCommands.node().requires(MceCommands::admin))
                .then(SceneCommands.scene().requires(MceCommands::admin))
                .then(SceneCommands.place().requires(MceCommands::admin))
                .then(SceneCommands.anchor().requires(MceCommands::admin))
                .then(NpcCommands.node().requires(MceCommands::admin))
                .then(QuestCommands.quest().requires(MceCommands::admin))
                .then(QuestCommands.trigger().requires(MceCommands::admin))
                .then(NoteCommands.node().requires(MceCommands::admin))
                .then(VariableCommands.node().requires(MceCommands::admin))
                .then(AnimationCommands.node().requires(MceCommands::admin))
                .then(EffectCommands.build().requires(MceCommands::admin))
                .then(ResetCommand.node().requires(MceCommands::admin))
                .then(ResetCommand.start().requires(MceCommands::admin))
                .then(ResetCommand.signal().requires(MceCommands::admin))
                .then(ResetCommand.event().requires(MceCommands::admin))
                .then(AuthoringCommands.pack().requires(MceCommands::admin))
                .then(AuthoringCommands.create().requires(MceCommands::admin)));
    }

    private static boolean admin(CommandSourceStack src) {
        return src.hasPermission(MceServices.get().serverConfig().commandPermissionLevel());
    }

    /** Where to start: the editor key and the main commands, one per line. */
    private static int help(CommandContext<CommandSourceStack> ctx) {
        for (int i = 1; i <= 7; i++) {
            Component line = Component.translatable("mce.command.help." + i);
            ctx.getSource().sendSuccess(() -> line, false);
        }
        return 1;
    }

    private static int version(CommandContext<CommandSourceStack> ctx) {
        MceInfo info = MceServices.get().info();
        ctx.getSource()
                .sendSuccess(
                        () -> Component.translatable(
                                "mce.command.version",
                                info.modVersion(),
                                info.minecraftVersion(),
                                info.neoForgeVersion()),
                        false);
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> ctx) {
        MceServices services = MceServices.get();
        ctx.getSource()
                .sendSuccess(
                        () -> Component.translatable(
                                "mce.command.status",
                                services.info().dist().name(),
                                services.serverConfig().editorPermissionLevel(),
                                services.serverConfig().blockChatDuringScenes()),
                        false);
        return 1;
    }

    private static int validate(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ValidationReport r = MceServices.get().stories().rebuild(src.getServer());
        long errors = r.count(Severity.ERROR);
        long warnings = r.count(Severity.WARNING);
        src.sendSuccess(
                () -> Component.translatable("mce.command.validate.summary", r.files(), errors, warnings, r.millis())
                        .withStyle(
                                errors > 0
                                        ? ChatFormatting.RED
                                        : warnings > 0 ? ChatFormatting.YELLOW : ChatFormatting.GREEN),
                false);
        int shown = 0;
        for (Issue i : r.issues()) {
            if (i.severity() == Severity.INFO) continue;
            if (shown == SHOWN_ISSUES) {
                int rest = (int) (errors + warnings) - SHOWN_ISSUES;
                src.sendSuccess(
                        () -> Component.translatable("mce.command.validate.more", rest)
                                .withStyle(ChatFormatting.GRAY),
                        false);
                break;
            }
            shown++;
            src.sendSuccess(() -> line(i), false);
        }
        return errors > 0 ? 0 : 1;
    }

    private static Component line(Issue i) {
        ChatFormatting color = i.severity() == Severity.ERROR ? ChatFormatting.RED : ChatFormatting.YELLOW;
        MutableComponent c = Component.literal(" - ").withStyle(color);
        c.append(Component.translatable("mce.validation.code." + i.code()).withStyle(color));
        c.append(Component.literal(" " + i.file() + (i.path().isEmpty() ? "" : " @ " + i.path()))
                .withStyle(ChatFormatting.WHITE));
        c.append(Component.literal(": " + i.message()).withStyle(ChatFormatting.GRAY));
        return c;
    }
}
