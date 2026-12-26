package dev.mce.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Per-world settings (SERVER config type: stored in the world's serverconfig folder and synced
 * to clients), because permissions and scene rules belong to the world, not to the machine.
 */
public final class ServerConfig {
    private final ModConfigSpec spec;
    private final ModConfigSpec.IntValue commandPermissionLevel;
    private final ModConfigSpec.IntValue editorPermissionLevel;
    private final ModConfigSpec.BooleanValue blockChatDuringScenes;

    public ServerConfig() {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("permissions");
        commandPermissionLevel = b.comment("Permission level for /mce admin and debug commands.")
                .translation("mce.config.commandPermissionLevel")
                .defineInRange("commandPermissionLevel", 2, 0, 4);
        editorPermissionLevel = b.comment("Permission level needed to enter Creator Mode (/mce editor).")
                .translation("mce.config.editorPermissionLevel")
                .defineInRange("editorPermissionLevel", 2, 0, 4);
        b.pop();
        b.push("scenes");
        blockChatDuringScenes = b.comment("Block the chat screen while a cutscene is playing.")
                .translation("mce.config.blockChatDuringScenes")
                .define("blockChatDuringScenes", true);
        b.pop();
        spec = b.build();
    }

    public ModConfigSpec spec() {
        return spec;
    }

    /** Datapack functions are read before the world config is; until then the default counts. */
    public int commandPermissionLevel() {
        return spec.isLoaded() ? commandPermissionLevel.get() : commandPermissionLevel.getDefault();
    }

    public int editorPermissionLevel() {
        return editorPermissionLevel.get();
    }

    public boolean blockChatDuringScenes() {
        return blockChatDuringScenes.get();
    }
}
