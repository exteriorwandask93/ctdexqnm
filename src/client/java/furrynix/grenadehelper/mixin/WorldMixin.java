package furrynix.grenadehelper.mixin;

import furrynix.grenadehelper.visuals.WorldVisuals;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client-side time of day and clear weather. Only what the client world reports for drawing changes: the stored world
 * time and weather are never written, an integrated or remote server never sees the override, and the logical
 * "is it raining" answers keep following the server.
 */
@Mixin(World.class)
abstract class WorldMixin {
    @Shadow
    @Final
    private boolean isClient;
    @Shadow
    protected float rainGradient;
    @Shadow
    protected float thunderGradient;

    @Shadow
    public abstract boolean canHaveWeather();

    @Inject(method = "getTimeOfDay", at = @At("RETURN"), cancellable = true)
    private void gh$overrideTimeOfDay(CallbackInfoReturnable<Long> cir) {
        if (isClient) {
            long server = cir.getReturnValue();
            long shown = WorldVisuals.timeOfDay(server);
            if (shown != server) {
                cir.setReturnValue(shown);
            }
        }
    }

    @Inject(method = "getRainGradient", at = @At("HEAD"), cancellable = true)
    private void gh$clearWeather(float tickProgress, CallbackInfoReturnable<Float> cir) {
        if (isClient && WorldVisuals.clearWeather()) {
            cir.setReturnValue(0F);
        }
    }

    @Inject(method = "isRaining", at = @At("HEAD"), cancellable = true)
    private void gh$keepLogicalRain(CallbackInfoReturnable<Boolean> cir) {
        if (isClient && WorldVisuals.clearWeather()) {
            cir.setReturnValue(canHaveWeather() && rainGradient > 0.2F);
        }
    }

    @Inject(method = "isThundering", at = @At("HEAD"), cancellable = true)
    private void gh$keepLogicalThunder(CallbackInfoReturnable<Boolean> cir) {
        if (isClient && WorldVisuals.clearWeather()) {
            cir.setReturnValue(canHaveWeather() && thunderGradient * rainGradient > 0.9F);
        }
    }
}
