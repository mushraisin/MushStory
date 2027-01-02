package dev.mce.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mce.client.scene.Decks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The player meets the blocks of pieces that fly, besides those of the world (D276). */
@Mixin(Entity.class)
abstract class DeckMoveMixin {
    @WrapOperation(
            method = "move",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/entity/Entity;collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 mce$decks(Entity who, Vec3 wants, Operation<Vec3> usual) {
        return Decks.collide(who, wants, usual.call(who, wants));
    }
}
