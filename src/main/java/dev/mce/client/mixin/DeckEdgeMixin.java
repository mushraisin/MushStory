package dev.mce.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mce.client.scene.Decks;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Who sneaks on a piece that flies does not fall over its edge (D276). */
@Mixin(Player.class)
abstract class DeckEdgeMixin {
    @ModifyReturnValue(method = "canFallAtLeast", at = @At("RETURN"))
    private boolean mce$deck(boolean falls, double x, double z, float deep) {
        return falls && !Decks.under((Player) (Object) this, x, z, deep);
    }
}
