package furrynix.grenadehelper.mixin;

import furrynix.grenadehelper.visuals.WorldVisuals;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.world.dimension.DimensionType;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fog and horizon sync: in open air under an overworld-type sky, the fog colour becomes the custom sky's horizon
 * colour. Water, lava, powder snow, blindness and darkness keep their own fog, and fog distances are never touched.
 */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
    @Inject(method = "getFogColor", at = @At("RETURN"))
    private void gh$syncFogToSky(Camera camera, float tickProgress, ClientWorld world, int viewDistance, float skyDarkness,
                                 CallbackInfoReturnable<Vector4f> cir) {
        Vector4f color = cir.getReturnValue();
        if (color == null || world == null || camera.getSubmersionType() != CameraSubmersionType.NONE
                || world.getDimension().skybox() != DimensionType.Skybox.OVERWORLD) {
            return;
        }
        if (camera.getFocusedEntity() instanceof LivingEntity living
                && (living.hasStatusEffect(StatusEffects.BLINDNESS) || living.hasStatusEffect(StatusEffects.DARKNESS))) {
            return;
        }
        WorldVisuals.tintFog(color);
    }
}
