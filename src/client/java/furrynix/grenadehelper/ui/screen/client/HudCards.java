package furrynix.grenadehelper.ui.screen.client;

import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.afk.AntiAfkController;
import furrynix.grenadehelper.config.TikTokProxy;
import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.display.WindowsDisplay;
import furrynix.grenadehelper.hud.TikTokOverlay;
import furrynix.grenadehelper.hud.MusicOverlay;
import furrynix.grenadehelper.ui.ClientConfigScreen;
import furrynix.grenadehelper.ui.OverlayMoveScreen;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhContainer;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.module.ClientModules;
import furrynix.grenadehelper.ui.widget.GhAccordion;
import furrynix.grenadehelper.ui.widget.GhBindChip;
import furrynix.grenadehelper.ui.widget.GhButton;
import furrynix.grenadehelper.ui.widget.GhFieldRow;
import furrynix.grenadehelper.ui.widget.GhKeyHint;
import furrynix.grenadehelper.ui.widget.GhModuleCard;
import furrynix.grenadehelper.ui.widget.GhSegmented;
import furrynix.grenadehelper.ui.widget.GhSlider;
import furrynix.grenadehelper.ui.widget.GhTextField;
import furrynix.grenadehelper.ui.widget.GhToastHost;
import net.minecraft.client.gui.screen.option.KeybindsScreen;
import net.minecraft.client.option.KeyBinding;

import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;

final class HudCards {
    private HudCards() {
    }

    static void build(ClientConfigScreen host, List<GhModuleCard> out) {
        GhModuleCard overlay = new GhModuleCard(ClientModules.byId("overlay"), false);
        overlay.row(new GhModuleCard.Note(() -> Tr.t("fc.ui.hud.overlay_note"), 3));
        overlay.row(new GhModuleCard.Actions(
                GhButton.of("fc.ui.hud.overlay_move", GhButton.Variant.PRIMARY, () -> {
                    if (host.client() != null) {
                        host.client().setScreen(new OverlayMoveScreen(host));
                    }
                }).enabledWhen(() -> Boolean.TRUE.equals(s().hud.overlay.enabled), () -> Tr.t("fc.ui.hud.overlay_disabled")),
                GhButton.of("fc.ui.hud.overlay_reset", GhButton.Variant.SECONDARY, () -> {
                    edit(() -> s().hud.overlay.resetPosition());
                    host.toast(Tr.t("fc.ui.toast.overlay_reset"), GhToastHost.Kind.SUCCESS);
                }).icon(Icons.UNDO)), GhModuleCard.Actions.HEIGHT);
        overlay.keyword(() -> Tr.t("fc.ui.hud.overlay_move")).keyword(() -> Tr.t("fc.ui.hud.overlay_reset"));
        out.add(overlay);

        GhModuleCard music = new GhModuleCard(ClientModules.byId("music"), false);
        music.row(MusicOverlay.controlsRow(), 20);
        music.row(MusicOverlay.seekRow(), 20);
        music.row(VisualsCards.toggle(() -> Tr.t("fc.ui.music.controls"), () -> s().hud.music.showControls,
                value -> s().hud.music.showControls = value));
        music.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.music.mode"),
                new GhAccordion<>(() -> List.of(UiSettings.ControlsMode.values()), () -> s().hud.music.controlsMode,
                        value -> edit(() -> s().hud.music.controlsMode = value),
                        value -> Tr.t(value == UiSettings.ControlsMode.ALWAYS ? "fc.ui.music.always" : "fc.ui.music.cursor")),
                GhAccordion.HEAD_H));
        music.keyword(() -> Tr.t("fc.ui.music.always")).keyword(() -> Tr.t("fc.ui.music.cursor"));
        music.row(new GhModuleCard.Note(() -> Tr.t("fc.ui.music.note"), 3));
        music.row(VisualsCards.toggle(() -> Tr.t("fc.ui.music.artist"), () -> s().hud.music.showArtist,
                value -> s().hud.music.showArtist = value));
        music.row(VisualsCards.toggle(() -> Tr.t("fc.ui.music.progress"), () -> s().hud.music.showProgress,
                value -> s().hud.music.showProgress = value));
        music.row(VisualsCards.toggle(() -> Tr.t("fc.ui.music.cover"), () -> s().hud.music.showCover,
                value -> s().hud.music.showCover = value));
        music.row(VisualsCards.toggle(() -> Tr.t("fc.ui.music.hide_paused"), () -> s().hud.music.hidePaused,
                value -> s().hud.music.hidePaused = value));
        music.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.music.width"),
                new GhSegmented<Boolean>(() -> s().hud.music.compact, value -> edit(() -> s().hud.music.compact = value))
                        .option(false, () -> Tr.t("fc.ui.music.normal"), null)
                        .option(true, () -> Tr.t("fc.ui.music.compact"), null), 18));
        music.row(new GhModuleCard.Actions(GhButton.of("fc.ui.music.move", GhButton.Variant.PRIMARY, () -> {
            if (host.client() != null) {
                host.client().setScreen(new OverlayMoveScreen(host, OverlayMoveScreen.Target.MUSIC));
            }
        })), GhModuleCard.Actions.HEIGHT);
        music.keyword(() -> Tr.t("fc.ui.music.move")).keyword(() -> Tr.t("fc.ui.music.compact"))
                .keyword(() -> Tr.t("fc.ui.music.normal")).keyword(() -> Tr.t("fc.ui.music.note"));
        out.add(music);

        GhModuleCard strokes = new GhModuleCard(ClientModules.byId("keystrokes"), false);
        strokes.row(VisualsCards.toggle(() -> Tr.t("fc.ui.keystrokes.wasd"), () -> s().hud.keystrokes.showWasd,
                value -> s().hud.keystrokes.showWasd = value));
        strokes.row(VisualsCards.toggle(() -> Tr.t("fc.ui.keystrokes.mouse"), () -> s().hud.keystrokes.showMouse,
                value -> s().hud.keystrokes.showMouse = value));
        strokes.row(VisualsCards.toggle(() -> Tr.t("fc.ui.keystrokes.space"), () -> s().hud.keystrokes.showSpace,
                value -> s().hud.keystrokes.showSpace = value));
        strokes.row(slider("fc.ui.keystrokes.scale", 60, 180, 5, () -> s().hud.keystrokes.scale,
                value -> s().hud.keystrokes.scale = (int) value, HudCards::percent));
        strokes.row(slider("fc.ui.keystrokes.opacity", 10, 100, 5, () -> s().hud.keystrokes.opacity,
                value -> s().hud.keystrokes.opacity = (int) value, HudCards::percent));
        strokes.row(new GhModuleCard.Actions(GhButton.of("fc.ui.keystrokes.move", GhButton.Variant.PRIMARY, () -> {
            if (host.client() != null) host.client().setScreen(new OverlayMoveScreen(host, OverlayMoveScreen.Target.KEYSTROKES));
        }).enabledWhen(() -> s().hud.keystrokes.hasElements(), () -> Tr.t("fc.ui.keystrokes.empty"))),
                GhModuleCard.Actions.HEIGHT);
        out.add(strokes);

        GhModuleCard tiktok = new GhModuleCard(ClientModules.byId("tiktok"), false);
        tiktok.row(new GhModuleCard.Note(TikTokOverlay::status, 5));
        if (WindowsDisplay.supported()) {
            tiktok.row(GhFieldRow.inline(() -> Tr.t("fc.ui.tiktok.interact"),
                    new GhBindChip(() -> ClientModules.keyName(ClientModules.bind(TikTokOverlay.BIND)),
                            key -> ClientModules.setBind(TikTokOverlay.BIND, key)), 64, GhBindChip.HEIGHT));
            tiktok.row(slider("fc.ui.tiktok.opacity", 10, 100, 5, () -> s().hud.tiktokOpacity,
                    value -> s().hud.tiktokOpacity = (int) value, HudCards::percent));
            tiktok.row(VisualsCards.toggle(() -> Tr.t("fc.ui.tiktok.chat"), () -> s().hud.tiktokHideWhenInactive,
                    value -> s().hud.tiktokHideWhenInactive = value));
            tiktok.row(VisualsCards.toggle(() -> Tr.t("fc.ui.tiktok.stretch"), () -> s().hud.tiktokStretchCompensate,
                    value -> s().hud.tiktokStretchCompensate = value));
            ProxyField proxy = new ProxyField();
            tiktok.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.tiktok.proxy"), proxy, 18));
            tiktok.row(new GhModuleCard.Note(proxy::hint, 3));
            tiktok.row(new GhModuleCard.Actions(
                    GhButton.of("fc.ui.tiktok.proxy_apply", GhButton.Variant.SECONDARY, proxy::apply),
                    GhButton.of("fc.ui.tiktok.proxy_clear", GhButton.Variant.GHOST, proxy::clear)), GhModuleCard.Actions.HEIGHT);
            tiktok.row(new GhModuleCard.Actions(GhButton.of("fc.ui.tiktok.move", GhButton.Variant.SECONDARY, () -> {
                if (host.client() != null) host.client().setScreen(new OverlayMoveScreen(host, OverlayMoveScreen.Target.TIKTOK));
            }).enabledWhen(() -> s().hud.tiktokEnabled, () -> Tr.t("fc.ui.tiktok.enable"))), GhModuleCard.Actions.HEIGHT);
            tiktok.row(new GhModuleCard.Actions(GhButton.of("fc.ui.tiktok.focus", GhButton.Variant.PRIMARY, TikTokOverlay::focus)
                    .enabledWhen(TikTokOverlay::canFocus, () -> s().hud.tiktokEnabled ? TikTokOverlay.status()
                            : Tr.t("fc.ui.tiktok.enable"))), GhModuleCard.Actions.HEIGHT);
            tiktok.row(new GhModuleCard.Actions(GhButton.of("fc.ui.tiktok.restart", GhButton.Variant.SECONDARY, TikTokOverlay::restart)
                    .enabledWhen(() -> s().hud.tiktokEnabled && TikTokOverlay.canReset(), () -> Tr.t("fc.ui.tiktok.enable"))),
                    GhModuleCard.Actions.HEIGHT);
            tiktok.row(new GhModuleCard.Actions(logoutButton(TikTokOverlay::logout)
                    .enabledWhen(TikTokOverlay::canReset, TikTokOverlay::status)), GhModuleCard.Actions.HEIGHT);
        }
        out.add(tiktok);

        GhModuleCard afk = new GhModuleCard(ClientModules.byId("afk"), false);
        afk.row(new GhModuleCard.Note(() -> Tr.t("fc.ui.hud.afk_note"), 3));
        afk.row(new GhModuleCard.Note(HudCards::afkStatus, 1).color(() -> Boolean.TRUE.equals(s().afk.enabled)
                ? furrynix.grenadehelper.ui.core.ThemeTokens.current().accentText
                : furrynix.grenadehelper.ui.core.ThemeTokens.current().textTertiary));
        out.add(afk);

        GhModuleCard keys = new GhModuleCard(ClientModules.byId("keys"), false);
        keys.row(new Keybinds(host), Keybinds.HEIGHT);
        keys.keyword(() -> Tr.t("fc.ui.hud.key_menu"));
        out.add(keys);
    }

    static GhButton logoutButton(Runnable action) {
        return GhButton.of("fc.ui.tiktok.logout", GhButton.Variant.DANGER, action)
                .twoStep(4000L, "fc.ui.tiktok.confirm_logout");
    }

    private static final class ProxyField extends GhTextField {
        private boolean invalid;

        ProxyField() {
            maxLength(TikTokProxy.MAX_LENGTH);
            clearButton(false);
            placeholder(() -> Tr.t("fc.ui.tiktok.proxy_placeholder"));
            setText(s().hud.tiktokProxy);
            onChange(value -> {
                invalid = TikTokProxy.normalize(value).isEmpty();
                setState(State.IDLE, null);
            });
            onEscape(() -> {
                setText(s().hud.tiktokProxy);
                invalid = false;
                setState(State.IDLE, null);
            });
            onSubmit(value -> apply());
        }

        @Override
        public void insert(String raw, boolean typing) {
            // Reject pasted controls and oversize values before the single-line field strips or truncates them.
            if (raw.length() > TikTokProxy.MAX_LENGTH - text().length() + selectedText().length()
                    || raw.chars().anyMatch(c -> c < 32 || c > 126)) {
                invalid = true;
                setState(State.ERROR, null);
                return;
            }
            super.insert(raw, typing);
        }

        String hint() {
            return Tr.t(invalid ? "fc.ui.tiktok.proxy_invalid" : "fc.ui.tiktok.proxy_hint");
        }

        void clear() {
            invalid = false;
            setText("");
            apply();
        }

        void apply() {
            if (invalid) {
                setState(State.ERROR, null);
                return;
            }
            TikTokProxy.normalize(text()).ifPresent(value -> {
                if (!value.equals(s().hud.tiktokProxy)) edit(() -> s().hud.tiktokProxy = value);
                setText(value);
                setState(State.SUCCESS, null);
            });
        }
    }

    private static UiSettings s() {
        return UiRuntime.settings();
    }

    private static void edit(Runnable change) {
        VisualsCards.edit(change);
    }

    static GhFieldRow slider(String key, double min, double max, double step, DoubleSupplier getter, DoubleConsumer setter,
                             DoubleFunction<String> format) {
        return GhFieldRow.slider(() -> Tr.t(key), new GhSlider(min, max, step, getter, value -> edit(() -> setter.accept(value)), format));
    }

    static String percent(double value) {
        return Math.round(value) + "%";
    }

    private static String keyLabel(KeyBinding binding, String fallback) {
        return binding == null ? fallback : binding.getBoundKeyLocalizedText().getString();
    }

    /** The running idle time once Anti-AFK is switched on in a world. */
    private static String afkStatus() {
        boolean on = Boolean.TRUE.equals(s().afk.enabled);
        long idle = on ? AntiAfkController.idleSeconds() : 0L;
        return on ? Tr.t("fc.ui.hud.afk_status_on", String.format(Locale.ROOT, "%d:%02d", idle / 60, idle % 60))
                : Tr.t("fc.ui.hud.afk_status_off");
    }

    private static final class Keybinds extends GhContainer {
        private static final int LINE_H = 14;
        private static final int BUTTON_H = 18;
        static final int HEIGHT = LINE_H + 5 + BUTTON_H;
        private final GhButton openControls;

        Keybinds(ClientConfigScreen host) {
            openControls = add(GhButton.of("fc.ui.hud.open_controls", GhButton.Variant.SECONDARY, () -> {
                if (host.client() != null) {
                    host.client().setScreen(new KeybindsScreen(host, host.client().options));
                }
            }));
        }

        @Override
        public void layout() {
            openControls.setBounds(x, y + LINE_H + 5, w, BUTTON_H);
        }

        @Override
        public void render(GhRender r) {
            line(r, 0, keyLabel(FurrynixClient.openMenuKey(), "G"), Tr.t("fc.ui.hud.key_menu"));
            renderChildren(r);
        }

        private void line(GhRender r, int index, String key, String label) {
            ThemeTokens t = r.theme();
            int ly = y + index * LINE_H;
            int keyW = GhKeyHint.draw(r, key, x, ly + (LINE_H - GhKeyHint.HEIGHT) / 2);
            int lx = x + Math.max(keyW, 18) + 6;
            String shown = Fonts.ellipsize(label, Fonts.Kind.BODY, x + w - lx);
            if (!shown.equals(label) && r.over(x, ly, w, LINE_H)) {
                r.screen().requestTooltip(this, label);
            }
            Fonts.drawCentered(r.ctx(), shown, Fonts.Kind.BODY, lx, ly, LINE_H, r.c(t.textSecondary));
        }
    }
}
