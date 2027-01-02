package dev.mce.runtime.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mce.runtime.scene.Afloat;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Whom the story holds in the air does not count as flying (D276). */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class FloatingMixin {
    @ModifyReturnValue(method = "noBlocksAround", at = @At("RETURN"))
    private boolean mce$held(boolean nothing, Entity who) {
        return nothing && !Afloat.is(who);
    }
}
