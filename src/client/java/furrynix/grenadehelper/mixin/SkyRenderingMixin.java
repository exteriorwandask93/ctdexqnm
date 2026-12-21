package furrynix.grenadehelper.mixin;

import furrynix.grenadehelper.visuals.SkyRenderer;
import furrynix.grenadehelper.visuals.SkyStyle;
import furrynix.grenadehelper.visuals.WorldVisuals;
import net.minecraft.client.render.SkyRendering;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Custom sky on the vanilla overworld sky pass: the first vanilla sky draw of the frame is replaced by the custom
 * sky, and the sunrise glow, sun, moon, stars and dark lower disc that would be painted over it are skipped. With the
 * server sky selected, an Iris shader pack active, or a GPU that rejected the sky pipeline, vanilla runs untouched.
 */
@Mixin(SkyRendering.class)
abstract class SkyRenderingMixin {
    @Unique
    private boolean gh$customSkyDrawn;

    @Inject(method = "renderTopSky", at = @At("HEAD"), cancellable = true)
    private void gh$renderCustomSky(int skyColor, CallbackInfo ci) {
        SkyStyle style = WorldVisuals.activeSky();
        gh$customSkyDrawn = style != null && SkyRenderer.render(style);
        if (gh$customSkyDrawn) {
            ci.cancel();
        }
    }

    @Inject(method = {"renderGlowingSky", "renderCelestialBodies", "renderSkyDark"}, at = @At("HEAD"), cancellable = true)
    private void gh$skipVanillaLayers(CallbackInfo ci) {
        if (gh$customSkyDrawn) {
            ci.cancel();
        }
    }
}
