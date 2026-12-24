package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.ui.MainMenuLayout.Box;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhScreen;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.MenuParticles;
import furrynix.grenadehelper.ui.core.Surfaces;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.Tween;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.widget.GhLogo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.input.AbstractInput;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class MainMenu {
    private static final Identifier PANORAMA = Identifier.of(FurrynixClient.MOD_ID, "textures/gui/title.png");
    private static final MenuUpdates UPDATES = new MenuUpdates();
    private final AnimClock clock = new AnimClock();
    private final MainMenuLayout layout;
    private final boolean styled;
    private final List<ButtonWidget> buttons = new ArrayList<>();
    private final MenuButton updateButton;

    public MainMenu(TitleScreen title) {
        layout = MainMenuLayout.fit(title.width, title.height);
        Map<String, ButtonWidget> vanilla = new HashMap<>();
        for (var child : title.children()) {
            if (child instanceof ButtonWidget button && button.getMessage().getContent() instanceof TranslatableTextContent text) {
                vanilla.put(text.getKey(), button);
            }
        }
        // Delegate to the original callbacks, including parental controls and the multiplayer warning.
        styled = UiRuntime.settings().theme.customMainMenu && vanilla.keySet().containsAll(List.of(
                "menu.singleplayer", "menu.multiplayer", "menu.options", "menu.quit", "options.language", "options.accessibility"));
        if (styled) {
            buttons.add(nativeButton(layout.row(0), "single", Icons.LAYERS, vanilla.get("menu.singleplayer"), true));
            buttons.add(nativeButton(layout.row(1), "multi", Icons.GRID, vanilla.get("menu.multiplayer"), false));
            buttons.add(new MenuButton(layout.row(2), "client", Icons.SPARKLE, ignored -> openClient(), false));
            buttons.add(nativeButton(layout.row(3), "options", Icons.INTERFACE, vanilla.get("menu.options"), false));
            buttons.add(nativeButton(layout.quit(), "quit", null, vanilla.get("menu.quit"), false));
            buttons.add(nativeButton(layout.utility(1), "language", null, vanilla.get("options.language"), false));
            buttons.add(nativeButton(layout.utility(0), "accessibility", null, vanilla.get("options.accessibility"), false));
            updateButton = updateAction(layout.updates());
        } else {
            // Keep both settings and updates reachable after opting out of the restyle.
            buttons.add(new MenuButton(new Box(title.width - 132, 5, 20, 18), "client", Icons.SPARKLE,
                    ignored -> openClient(), false));
            updateButton = new MenuButton(new Box(title.width - 108, 5, 103, 18), "updates", null,
                    ignored -> MinecraftClient.getInstance().setScreen(new UpdatesScreen(title)), false);
        }
        buttons.add(updateButton);
        FurrynixClient.access().requestRefresh(false);
        tick();
    }

    private static MenuButton nativeButton(Box box, String key, Icons icon, ButtonWidget original, boolean primary) {
        MenuButton button = new MenuButton(box, key, icon, original::onPress, primary);
        button.active = original.active;
        if (!button.active) button.setTooltip(Tooltip.of(Text.literal(Tr.t("fc.ui.title.disabled"))));
        return button;
    }

    private static void openClient() {
        var access = FurrynixClient.access();
        MinecraftClient.getInstance().setScreen(access.proof().isPresent() ? new ClientConfigScreen() : new AccessGateScreen(access));
    }

    public List<ButtonWidget> buttons() {
        return buttons;
    }

    public boolean styled() {
        return styled;
    }

    public void tick() {
        UPDATES.tick();
        if (styled) {
            updateButton.label(UPDATES.action());
            updateButton.active = !UPDATES.state().busy();
        } else {
            updateButton.label(UPDATES.headline());
        }
    }

    public void render(DrawContext ctx, int width, int height, int mx, int my) {
        AnimClock.frame();
        var theme = ThemeTokens.current();
        backdrop(ctx, theme, width, height, clock.tick(), mx, my);
        var nav = layout.navigation();
        panel(ctx, theme, nav);
        int x = nav.x() + 11, y = nav.y() + 12;
        GlassRenderer.panel(ctx, x, y, 26, 26, 8, theme.accent);
        GhLogo.monogram(ctx, x, y, 26, 26, theme.onAccent);
        String brand = "Furrynix Client";
        var font = Fonts.width(brand, Fonts.Kind.TITLE) <= nav.width() - 54 ? Fonts.Kind.TITLE : Fonts.Kind.BODY;
        Fonts.drawCentered(ctx, brand, font, x + 34, y, 14, theme.textPrimary);
        String version = "v" + FurrynixClient.access().clientVersion();
        int badge = Fonts.width(version, Fonts.Kind.BADGE) + 10;
        GlassRenderer.panel(ctx, x + 34, y + 16, badge, 11, 4, theme.accentSoft);
        Fonts.drawCenteredBoth(ctx, version, Fonts.Kind.BADGE, x + 34, y + 16, badge, 11, theme.accentText);
        ctx.fill(x, nav.y() + 46, nav.right() - 11, nav.y() + 47, theme.divider);
        updatePanel(ctx, theme, layout.updates());
    }

    private static void backdrop(DrawContext ctx, ThemeTokens theme, int width, int height, float dt, int mx, int my) {
        double time = AnimClock.reduceMotion() ? 0 : AnimClock.animTime() / 18000;
        double scale = Math.max(width / 1920.0, height / 1080.0) * 1.055;
        int w = (int) Math.ceil(1920 * scale), h = (int) Math.ceil(1080 * scale);
        int x = (int) Math.round((width - w) * (0.5 + 0.04 * Math.sin(time)));
        int y = (int) Math.round((height - h) * (0.5 + 0.24 * Math.sin(time * 0.7)));
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, PANORAMA, x, y, 0, 0, w, h, 1920, 1080, 1920, 1080, 0xFFFFFFFF);
        ctx.fillGradient(0, 0, width, height, 0x18060917, 0x5C060917);
        MenuParticles.render(ctx, theme, width, height, dt, 0.44F, mx, my);
    }

    private static void panel(DrawContext ctx, ThemeTokens theme, Box b) {
        Surfaces.elevation(ctx, theme, GlassRenderer.Shadow.MODAL, b.x(), b.y(), b.width(), b.height(), 0.54F, 1, 1);
        int radius = Math.clamp(theme.cardRadius + 3, 4, 12);
        GlassRenderer.panel(ctx, b.x(), b.y(), b.width(), b.height(), radius, Colors.withAlpha(theme.shell, theme.solid ? 246 : 206));
        GlassRenderer.noise(ctx, b.x(), b.y(), b.width(), b.height(), 12);
        GlassRenderer.ring(ctx, b.x(), b.y(), b.width(), b.height(), radius, theme.strokeDefault);
        Surfaces.topSheen(ctx, theme, b.x() + radius, b.right() - radius, b.y(), 1);
    }

    private static MenuButton updateAction(Box panel) {
        return new MenuButton(MainMenuLayout.updateAction(panel), "check", null, ignored -> UPDATES.act(), false);
    }

    private static void updatePanel(DrawContext ctx, ThemeTokens theme, Box b) {
        var state = UPDATES.state();
        if (state == MenuUpdates.State.CURRENT) {
            b = new Box(b.x(), b.bottom() - 60, b.width(), 60);
            panel(ctx, theme, b);
            GlassRenderer.panel(ctx, b.x() + 11, b.y() + 11, 6, 6, 3, theme.success);
            Fonts.drawCentered(ctx, UPDATES.headline(), Fonts.Kind.BODY, b.x() + 23, b.y() + 5, 18, theme.textPrimary);
            return;
        }
        panel(ctx, theme, b);
        int x = b.x() + 11, w = b.width() - 22;
        int tint = switch (state) {
            case CURRENT, READY -> theme.success;
            case OFFLINE, LOCKED, FAILED -> theme.warning;
            default -> theme.accentText;
        };
        if (state.busy()) Icons.spinner(ctx, x, b.y() + 11, 8, tint);
        else GlassRenderer.panel(ctx, x + 1, b.y() + 12, 6, 6, 3, tint);
        Fonts.drawCentered(ctx, Tr.t("fc.ui.title.updates"), Fonts.Kind.BADGE, x + 13, b.y() + 8, 14, theme.textSecondary);
        String heading = UPDATES.headline();
        var kind = Fonts.width(heading, Fonts.Kind.BODY) <= w ? Fonts.Kind.BODY : Fonts.Kind.BADGE;
        Fonts.drawCentered(ctx, Fonts.ellipsize(heading, kind, w), kind, x, b.y() + 23, 14, theme.textPrimary);
        var lines = GhScreen.wrap(UPDATES.detail(), Fonts.Kind.CAPTION, w);
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            String line = i == 2 && lines.size() > 3 ? Fonts.ellipsize(lines.get(i) + "…", Fonts.Kind.CAPTION, w) : lines.get(i);
            Fonts.drawCentered(ctx, line, Fonts.Kind.CAPTION, x, b.y() + 38 + i * 10, 10, theme.textSecondary);
        }
        if (state == MenuUpdates.State.DOWNLOADING) {
            ctx.fill(x, b.y() + 70, x + w, b.y() + 72, theme.divider);
            ctx.fill(x, b.y() + 70, x + w * UPDATES.progress() / 100, b.y() + 72, theme.accent);
        }
    }

    private static final class MenuButton extends ButtonWidget {
        private final Icons icon;
        private final Identifier sprite;
        private final Consumer<AbstractInput> action;
        private final boolean primary;
        private final Tween hover = new Tween(0), press = new Tween(0);

        MenuButton(Box b, String key, Icons icon, Consumer<AbstractInput> action, boolean primary) {
            super(b.x(), b.y(), b.width(), b.height(), net.minecraft.text.Text.literal(Tr.t("fc.ui.title." + key)), ignored -> {}, DEFAULT_NARRATION_SUPPLIER);
            this.icon = icon;
            this.action = action;
            this.primary = primary;
            sprite = key.equals("language") || key.equals("accessibility") ? Identifier.ofVanilla("icon/" + key) : null;
            if (sprite != null || b.width() < 32) setTooltip(Tooltip.of(getMessage()));
        }

        void label(String text) {
            if (!text.equals(getMessage().getString())) setMessage(net.minecraft.text.Text.literal(text));
        }

        @Override
        public void onPress(AbstractInput input) {
            if (!active) return;
            press.restart(1, 0, 155, Easing.OUT_CUBIC);
            action.accept(input);
        }

        @Override
        protected void drawIcon(DrawContext ctx, int mx, int my, float delta) {
            var t = ThemeTokens.current();
            float amount = hover.toggle(isSelected() && active, 115, 160, Easing.OUT_CUBIC);
            int x = getX(), y = getY() + Math.round(press.value()), w = getWidth(), h = getHeight();
            int fill = primary ? Colors.mix(t.accent, t.accentHover, amount) : Colors.mix(t.fieldBg, t.cardHover, amount);
            int ink = !active ? t.textDisabled : primary ? t.onAccent : t.textPrimary;
            int radius = Math.min(7, t.cardRadius);
            GlassRenderer.panel(ctx, x, y, w, h, radius, fill);
            GlassRenderer.ring(ctx, x, y, w, h, radius, isFocused() ? t.focus : Colors.mix(t.strokeDefault, t.accentStroke, amount));
            if (sprite != null) {
                ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, sprite, x + (w - 12) / 2, y + (h - 12) / 2, 12, 12, ink);
                return;
            }
            if (icon != null) {
                icon.draw(ctx, w < 32 ? x + (w - 10) / 2 : x + 9, y + (h - 10) / 2, 10, ink);
                if (w < 32) return;
            }
            int left = icon == null ? 0 : 26;
            String label = getMessage().getString();
            var font = Fonts.width(label, Fonts.Kind.BODY) <= w - left - 8 ? Fonts.Kind.BODY : Fonts.Kind.BADGE;
            label = Fonts.ellipsize(label, font, w - left - 8);
            if (icon == null) Fonts.drawCenteredBoth(ctx, label, font, x, y, w, h, ink);
            else Fonts.drawCentered(ctx, label, font, x + left, y, h, ink);
        }
    }

    private static final class UpdatesScreen extends Screen {
        private final Screen parent;
        private final AnimClock clock = new AnimClock();
        private Box card;
        private MenuButton action;

        UpdatesScreen(Screen parent) {
            super(Text.literal(Tr.t("fc.ui.title.updates")));
            this.parent = parent;
        }

        @Override
        protected void init() {
            card = new Box((width - 244) / 2, (height - 136) / 2, 244, 108);
            action = addDrawableChild(updateAction(card));
            addDrawableChild(new MenuButton(new Box(card.x(), card.bottom() + 6, card.width(), 22),
                    "back", null, ignored -> close(), false));
            tick();
        }

        @Override
        public void tick() {
            UPDATES.tick();
            action.label(UPDATES.action());
            action.active = !UPDATES.state().busy();
        }

        @Override
        public void close() {
            client.setScreen(parent);
        }

        @Override
        public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {}

        @Override
        public void render(DrawContext ctx, int mx, int my, float delta) {
            AnimClock.frame();
            var theme = ThemeTokens.current();
            backdrop(ctx, theme, width, height, clock.tick(), mx, my);
            updatePanel(ctx, theme, card);
            super.render(ctx, mx, my, delta);
        }
    }
}
