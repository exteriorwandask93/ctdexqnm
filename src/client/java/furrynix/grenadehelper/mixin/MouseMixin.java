package furrynix.grenadehelper.mixin;

import furrynix.grenadehelper.hud.Keystrokes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
abstract class MouseMixin {
    // Count events, not frames: two clicks may occur between renders.
    @Inject(method = "onMouseButton", at = @At("HEAD"))
    private void gh$countClick(long window, MouseInput input, int action, CallbackInfo ci) {
        if (action == GLFW.GLFW_PRESS && MinecraftClient.getInstance().currentScreen == null) {
            Keystrokes.click(input.button());
        }
    }
}
