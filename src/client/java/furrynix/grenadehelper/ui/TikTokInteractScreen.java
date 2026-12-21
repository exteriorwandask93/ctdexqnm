package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.hud.TikTokLayout;
import furrynix.grenadehelper.hud.TikTokOverlay;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.module.ClientModules;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

public final class TikTokInteractScreen extends Screen {
    private final Screen parent;

    public TikTokInteractScreen(Screen parent) {
        super(Text.literal("TikTok"));
        this.parent = parent;
    }

    private TikTokLayout.Bounds bounds() {
        var hud = UiRuntime.settings().hud;
        return TikTokLayout.Viewport.of(client.getWindow(), hud).resolve(hud);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {}

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        var b = bounds();
        var theme = ThemeTokens.current();
        int radius = Math.max(3, Math.round(12F / client.getWindow().getScaleFactor()));
        GlassRenderer.panel(context, b.x() - 3, b.y() - 3, b.width() + 6, b.height() + 6, radius + 3,
                Colors.withAlpha(theme.shell, 128));
        GlassRenderer.ring(context, b.x() - 2, b.y() - 2, b.width() + 4, b.height() + 4, radius + 2, theme.accentStroke);
        String hint = Tr.t("fc.ui.tiktok.exit_hint");
        int w = Fonts.width(hint, Fonts.Kind.CAPTION) + 16;
        int x = (width - w) / 2, y = height - 24;
        if (b.bottom() + 4 > y && b.right() > x && b.x() < x + w) {
            if (b.x() >= w + 8) x = (b.x() - w) / 2;
            else if (width - b.right() >= w + 8) x = (width + b.right() - w) / 2;
            else y = Math.max(2, b.y() - 22);
        }
        GlassRenderer.panel(context, x, y, w, 16, 7, Colors.withAlpha(theme.shell, 220));
        Fonts.drawCenteredBoth(context, hint, Fonts.Kind.CAPTION, x, y, w, 16, theme.textPrimary);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (!bounds().contains(click.x(), click.y())) close();
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.isEscape() || input.key() > 0 && input.key() == ClientModules.bind(TikTokOverlay.BIND)) close();
        return true;
    }

    @Override
    public void close() {
        if (client.currentScreen == this) {
            TikTokOverlay.leave(client);
            client.setScreen(parent);
        }
    }
}
