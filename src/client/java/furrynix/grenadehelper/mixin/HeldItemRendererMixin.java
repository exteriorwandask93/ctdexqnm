package furrynix.grenadehelper.mixin;

import furrynix.grenadehelper.visuals.WorldVisuals;
import net.minecraft.client.render.item.HeldItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Weapon shading: the first-person hands and held items sample a darker lightmap coordinate. */
@Mixin(HeldItemRenderer.class)
abstract class HeldItemRendererMixin {
    @ModifyVariable(
            method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;"
                    + "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;"
                    + "Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("HEAD"), argsOnly = true)
    private int gh$shadeViewModel(int light) {
        return WorldVisuals.shadeModelLight(light);
    }
}
