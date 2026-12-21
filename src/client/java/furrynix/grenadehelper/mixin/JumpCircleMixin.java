package furrynix.grenadehelper.mixin;

import furrynix.grenadehelper.visuals.WorldEffects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class JumpCircleMixin {
    // TAIL skips the early return for zero jump velocity. The grounded flag changes on the next move.
    @Inject(method = "jump", at = @At("TAIL"))
    private void gh$takeoff(CallbackInfo ci) {
        // ProGuard sees the unmixed class and folds an instanceof ClientPlayerEntity check to false.
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null && (Object) this == player && player.isOnGround()) {
            WorldEffects.onJump(player);
        }
    }
}
