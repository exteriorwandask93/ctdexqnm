package furrynix.grenadehelper.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import furrynix.grenadehelper.visuals.HandOutline;
import furrynix.grenadehelper.visuals.Viewmodel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(WorldRenderer.class)
abstract class WorldRendererMixin {
    @Shadow
    @Final
    private MinecraftClient client;

    @Unique
    private List<EntityRenderState> gh$viewmodels;

    @Inject(method = "fillEntityRenderStates", at = @At("HEAD"))
    private void gh$startExtraction(CallbackInfo ci) {
        if (gh$viewmodels != null) {
            gh$viewmodels.clear();
        }
    }

    @ModifyReturnValue(method = "getAndUpdateRenderState", at = @At("RETURN"))
    private EntityRenderState gh$identifyViewmodel(EntityRenderState state, Entity entity, float tickProgress) {
        if (Viewmodel.matches(client, entity, state)) {
            // No constructor initializer: release mixins have no line-number table.
            if (gh$viewmodels == null) {
                gh$viewmodels = new ArrayList<>(4);
            }
            gh$viewmodels.add(state);
        }
        return state;
    }

    // Defer, rather than duplicate, the original entity submissions. Keep world projection and terrain depth.
    @WrapWithCondition(method = "pushEntityRenders", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/entity/EntityRenderManager;render(Lnet/minecraft/client/render/entity/state/EntityRenderState;"
                    + "Lnet/minecraft/client/render/state/CameraRenderState;DDDLnet/minecraft/client/util/math/MatrixStack;"
                    + "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;)V"))
    private boolean gh$ordinaryEntity(EntityRenderManager renderer, EntityRenderState state, CameraRenderState camera,
                                      double x, double y, double z, MatrixStack matrices, OrderedRenderCommandQueue queue) {
        return gh$viewmodels == null || !gh$viewmodels.contains(state);
    }

    @Inject(method = "pushEntityRenders", at = @At("TAIL"))
    private void gh$submitViewmodels(MatrixStack matrices, WorldRenderState world, OrderedRenderCommandQueue queue, CallbackInfo ci) {
        if (gh$viewmodels != null && !gh$viewmodels.isEmpty()) {
            HandOutline.renderViewmodels(client, gh$viewmodels, world.cameraRenderState, matrices, queue);
            gh$viewmodels.clear();
        }
    }
}
