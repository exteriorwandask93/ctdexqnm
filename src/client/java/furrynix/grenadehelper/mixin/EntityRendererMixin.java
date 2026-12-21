package furrynix.grenadehelper.mixin;

import furrynix.grenadehelper.visuals.WorldVisuals;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Model shading: players and other living entities are drawn with a darker lightmap coordinate, which carries through
 * to their armour and held items. Emissive parts and full-bright GUI previews are left alone.
 */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
    @Inject(method = "getAndUpdateRenderState", at = @At("RETURN"))
    private void gh$shadeLivingModels(Entity entity, float tickProgress, CallbackInfoReturnable<EntityRenderState> cir) {
        EntityRenderState state = cir.getReturnValue();
        if (state instanceof LivingEntityRenderState) {
            state.light = WorldVisuals.shadeModelLight(state.light);
        }
    }
}
