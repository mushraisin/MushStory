package dev.mce.runtime.mixin;

import dev.mce.runtime.play.HungerRun;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** In a peaceful world health and food come back by themselves; not with other rules for them (D100). */
@Mixin(Player.class)
abstract class PlayerMixin {
    @Redirect(
            method = "aiStep",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
    private boolean mce$regenerates(GameRules rules, GameRules.Key<GameRules.BooleanValue> key) {
        boolean own = (Object) this instanceof ServerPlayer p && HungerRun.rules(p);
        return !own && rules.getBoolean(key);
    }
}
