package furrynix.grenadehelper.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import furrynix.grenadehelper.hud.TikTokOverlay;
import furrynix.grenadehelper.visuals.HandOutline;
import furrynix.grenadehelper.visuals.WorldGradePass;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Outline first-person models in isolation; grade the complete scene before vanilla draws the HUD. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Shadow
    @Final
    private MinecraftClient client;

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/MinecraftClient;isWindowFocused()Z"))
    private boolean fc$sharedFocus(MinecraftClient game, Operation<Boolean> original) {
        return original.call(game) || TikTokOverlay.focused();
    }

    // 1.21.11 flushes both hands inside renderItem, before renderHand returns.
    @WrapOperation(method = "renderHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(FLnet/minecraft/client/util/math/MatrixStack;"
                    + "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V"))
    private void gh$outlineHand(HeldItemRenderer renderer, float tickProgress, MatrixStack matrices,
                                OrderedRenderCommandQueue queue, ClientPlayerEntity player, int light, Operation<Void> original) {
        boolean capture = HandOutline.begin(client, false);
        try {
            original.call(renderer, tickProgress, matrices, queue, player, light);
        } finally {
            if (capture) {
                HandOutline.finish(client);
            }
        }
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void gh$closeOutline(CallbackInfo ci) {
        HandOutline.close();
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/WorldRenderer;drawEntityOutlinesFramebuffer()V", shift = At.Shift.AFTER))
    private void gh$gradeWorld(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        WorldGradePass.apply(client.getFramebuffer());
    }
}
