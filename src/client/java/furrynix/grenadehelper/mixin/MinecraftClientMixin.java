package furrynix.grenadehelper.mixin;

import furrynix.grenadehelper.hud.TikTokOverlay;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
abstract class MinecraftClientMixin {
    @Inject(method = "isWindowFocused", at = @At("RETURN"), cancellable = true)
    private void fc$sharedFocus(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && TikTokOverlay.focused()) cir.setReturnValue(true);
    }

    @Inject(method = "onWindowFocusChanged", at = @At("TAIL"))
    private void fc$focusChanged(boolean focused, CallbackInfo ci) {
        if (!focused) TikTokOverlay.lostFocus((MinecraftClient) (Object) this);
    }
}
