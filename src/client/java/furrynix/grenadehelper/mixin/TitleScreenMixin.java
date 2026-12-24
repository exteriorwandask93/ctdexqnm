package furrynix.grenadehelper.mixin;

import furrynix.grenadehelper.ui.MainMenu;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TitleScreen.class)
abstract class TitleScreenMixin extends Screen {
    @Unique private MainMenu fc$menu;

    protected TitleScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init()V", at = @At("TAIL"))
    private void fc$init(CallbackInfo ci) {
        fc$menu = new MainMenu((TitleScreen) (Object) this);
        if (fc$menu.styled()) clearChildren();
        for (var button : fc$menu.buttons()) addDrawableChild(button);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void fc$tick(CallbackInfo ci) {
        if (fc$menu != null) fc$menu.tick();
    }

    @Inject(method = "isRealmsNotificationsGuiDisplayed", at = @At("HEAD"), cancellable = true)
    private void fc$hideInactiveNotifications(CallbackInfoReturnable<Boolean> cir) {
        if (fc$menu != null && fc$menu.styled()) cir.setReturnValue(false);
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void fc$render(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (fc$menu == null || !fc$menu.styled()) return;
        fc$menu.render(ctx, width, height, mouseX, mouseY);
        super.render(ctx, mouseX, mouseY, delta);
        ci.cancel();
    }
}
