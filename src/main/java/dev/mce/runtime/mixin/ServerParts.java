package dev.mce.runtime.mixin;

import java.util.concurrent.Executor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What a world needs that is made while the game runs (D214). */
@Mixin(MinecraftServer.class)
public interface ServerParts {
    @Accessor("executor")
    Executor mce$executor();

    @Accessor("storageSource")
    LevelStorageSource.LevelStorageAccess mce$storage();
}
