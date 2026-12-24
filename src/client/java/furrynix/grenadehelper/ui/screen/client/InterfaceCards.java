package furrynix.grenadehelper.ui.screen.client;

import furrynix.grenadehelper.config.ThemeCode;
import furrynix.grenadehelper.config.ThemePresets;
import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.display.WindowsDisplay;
import furrynix.grenadehelper.ui.ClientConfigScreen;
import furrynix.grenadehelper.ui.core.GhContainer;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.module.ClientModules;
import furrynix.grenadehelper.ui.widget.GhAccordion;
import furrynix.grenadehelper.ui.widget.GhButton;
import furrynix.grenadehelper.ui.widget.GhColorSwatch;
import furrynix.grenadehelper.ui.widget.GhFieldRow;
import furrynix.grenadehelper.ui.widget.GhModuleCard;
import furrynix.grenadehelper.ui.widget.GhSegmented;
import furrynix.grenadehelper.ui.widget.GhToastHost;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class InterfaceCards {
    public static final int[] ACCENT_PRESETS = {0xFFE5484D, 0xFFF76B15, 0xFFFFC53D, 0xFF30A46C, 0xFF7CE2FE, 0xFF3358D4, 0xFF654DC4};
    /** Entry of the client colour list that keeps the neutral base with the player's own accent. */
    private static final String CUSTOM = "custom";

    private InterfaceCards() {
    }

    static void build(ClientConfigScreen host, List<GhModuleCard> out) {
        GhModuleCard theme = new GhModuleCard(ClientModules.byId("theme"), false);
        theme.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.interface.base_mode"),
                new GhSegmented<UiSettings.BaseMode>(() -> s().theme.baseMode, value -> edit(() -> s().theme.baseMode = value))
                        .option(UiSettings.BaseMode.DARK, () -> Tr.t("fc.ui.interface.base_dark"), null)
                        .option(UiSettings.BaseMode.LIGHT, () -> Tr.t("fc.ui.interface.base_light"), null), 18));
        theme.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.interface.display_mode"),
                new GhSegmented<UiSettings.DisplayMode>(() -> s().theme.displayMode, value -> edit(() -> s().theme.displayMode = value))
                        .option(UiSettings.DisplayMode.SOLID, () -> Tr.t("fc.ui.interface.display_solid"), null)
                        .option(UiSettings.DisplayMode.TRANSLUCENT, () -> Tr.t("fc.ui.interface.display_translucent"), null), 18));
        List<UiSettings.FontFace> fonts = List.of(UiSettings.FontFace.values());
        theme.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.appearance.custom_font"),
                new GhAccordion<>(() -> fonts, () -> s().theme.font, value -> edit(() -> s().theme.font = value),
                        InterfaceCards::fontLabel), GhAccordion.HEAD_H));
        fonts.forEach(face -> theme.keyword(() -> fontLabel(face)));
        theme.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.interface.client_color"),
                new GhAccordion<String>(InterfaceCards::looks, InterfaceCards::currentLook, InterfaceCards::applyLook, InterfaceCards::lookLabel)
                        .dot(InterfaceCards::lookDot), GhAccordion.HEAD_H));
        theme.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.interface.accent_scope"),
                GhAccordion.multi(() -> Arrays.asList(UiSettings.AccentScope.values()), group -> s().theme.accentScope.contains(group),
                        group -> edit(() -> {
                            if (!s().theme.accentScope.remove(group)) {
                                s().theme.accentScope.add(group);
                            }
                        }), InterfaceCards::scopeLabel, InterfaceCards::scopeSummary), GhAccordion.HEAD_H)
                .value(() -> s().theme.accentScope.size() + "/" + UiSettings.AccentScope.values().length));
        theme.row(new GhModuleCard.Actions(
                GhButton.of("fc.ui.appearance.reset_default", GhButton.Variant.SECONDARY, () -> edit(() -> {
                    ThemePresets.resetToDefault(s());
                    s().theme.baseMode = UiSettings.BaseMode.DARK;
                    s().theme.displayMode = UiSettings.DisplayMode.SOLID;
                    s().theme.accentScope = new ArrayList<>(List.of(UiSettings.AccentScope.values()));
                })).icon(Icons.UNDO)), GhModuleCard.Actions.HEIGHT);
        theme.row(new GhModuleCard.Actions(
                GhButton.of("fc.ui.appearance.copy_code", GhButton.Variant.SECONDARY, () -> copyThemeCode(host)).icon(Icons.COPY),
                GhButton.of("fc.ui.appearance.paste_code", GhButton.Variant.SECONDARY, () -> pasteThemeCode(host)).icon(Icons.DOWNLOAD)),
                GhModuleCard.Actions.HEIGHT);
        theme.keyword(() -> Tr.t("fc.ui.appearance.copy_code")).keyword(() -> Tr.t("fc.ui.appearance.paste_code"));
        theme.row(VisualsCards.toggle(() -> Tr.t("fc.ui.interface.custom_main_menu"), () -> s().theme.customMainMenu,
                value -> s().theme.customMainMenu = value));
        out.add(theme);

        GhModuleCard display = new GhModuleCard(ClientModules.byId("display"), false);
        if (WindowsDisplay.supported()) {
            display.row(VisualsCards.toggle(() -> Tr.t("fc.ui.display.borderless"),
                    () -> s().display.borderlessFullscreen, value -> s().display.borderlessFullscreen = value));
            display.row(VisualsCards.toggle(() -> Tr.t("fc.ui.display.switch"),
                    () -> s().display.autoSwitchDisplayMode, value -> s().display.autoSwitchDisplayMode = value));
            display.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.display.mode"), new DisplayModePicker(), 20));
        }
        display.row(new GhModuleCard.Note(DisplayModePicker::status, 5));
        out.add(display);

        GhModuleCard accent = new GhModuleCard(ClientModules.byId("accent"), false);
        accent.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.appearance.accent"), new AccentRow(), 16)
                .value(() -> UiSettings.toHex(UiSettings.parseColor(s().theme.accent, 0xFF4168FF))));
        accent.row(VisualsCards.toggle(() -> Tr.t("fc.ui.appearance.gradient"), () -> s().style.gradient, value -> s().style.gradient = value));
        GhSegmented<UiSettings.GradientDirection> direction = new GhSegmented<>(() -> s().style.gradientDirection,
                value -> edit(() -> s().style.gradientDirection = value));
        for (UiSettings.GradientDirection value : UiSettings.GradientDirection.values()) {
            direction.option(value, () -> Tr.t("fc.ui.appearance.direction." + value.name().toLowerCase(Locale.ROOT)), null);
        }
        accent.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.appearance.gradient_direction"), direction, 18));
        accent.row(VisualsCards.toggle(() -> Tr.t("fc.ui.appearance.gradient_animate"), () -> s().style.gradientAnimate,
                value -> s().style.gradientAnimate = value));
        accent.row(VisualsCards.toggle(() -> Tr.t("fc.ui.appearance.gradient_border"), () -> s().style.gradientBorder,
                value -> s().style.gradientBorder = value));
        out.add(accent);

        GhModuleCard particles = new GhModuleCard(ClientModules.byId("particles"), false);
        // Reduced motion hides the particles; the label says so instead of leaving a control that seems to do nothing.
        particles.row(GhFieldRow.stacked(() -> Tr.t(Boolean.TRUE.equals(s().theme.reduceMotion)
                        ? "fc.ui.appearance.particles_paused" : "fc.ui.appearance.particles"),
                new GhAccordion<UiSettings.ParticleStyle>(() -> Arrays.asList(UiSettings.ParticleStyle.values()), () -> s().theme.particles,
                        value -> edit(() -> s().theme.particles = value), InterfaceCards::particleLabel), GhAccordion.HEAD_H));
        out.add(particles);

        GhModuleCard motion = new GhModuleCard(ClientModules.byId("motion"), false);
        motion.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.appearance.density"),
                new GhSegmented<UiSettings.Density>(() -> s().theme.density, value -> edit(() -> s().theme.density = value))
                        .option(UiSettings.Density.COMFORTABLE, () -> Tr.t("fc.ui.appearance.comfortable"), null)
                        .option(UiSettings.Density.COMPACT, () -> Tr.t("fc.ui.appearance.compact"), null), 18));
        motion.row(new GhModuleCard.Note(() -> Tr.t("fc.ui.interface.motion_note"), 3));
        motion.keyword(() -> Tr.t("fc.ui.appearance.reduce_motion"));
        out.add(motion);

        GhModuleCard glass = new GhModuleCard(ClientModules.byId("glass"), true);
        glass.row(HudCards.slider("fc.ui.appearance.opacity", 30, 100, 1, () -> s().glass.panelOpacity,
                value -> s().glass.panelOpacity = (int) Math.round(value), HudCards::percent));
        glass.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.appearance.blur"),
                new GhSegmented<UiSettings.BlurMode>(() -> s().glass.blurMode, value -> edit(() -> s().glass.blurMode = value))
                        .option(UiSettings.BlurMode.MINECRAFT, () -> Tr.t("fc.ui.appearance.blur_minecraft"), null)
                        .option(UiSettings.BlurMode.OFF, () -> Tr.t("fc.ui.appearance.blur_off"), null), 18));
        glass.row(HudCards.slider("fc.ui.appearance.blur_strength", 0, 10, 1, () -> s().glass.blurStrength,
                value -> s().glass.blurStrength = (int) Math.round(value),
                value -> Math.round(value) == 0 ? Tr.t("fc.ui.appearance.blur_strength_default") : String.valueOf(Math.round(value))));
        glass.row(new GhModuleCard.Note(() -> Tr.t("fc.ui.appearance.blur_note"), 3));
        glass.row(HudCards.slider("fc.ui.appearance.scrim", 0, 90, 1, () -> s().glass.scrimOpacity,
                value -> s().glass.scrimOpacity = (int) Math.round(value), HudCards::percent));
        glass.row(HudCards.slider("fc.ui.appearance.corner_radius", 0, 10, 1, () -> s().glass.cornerRadius,
                value -> s().glass.cornerRadius = (int) Math.round(value), value -> Tr.t("fc.ui.hud.pixels", Math.round(value))));
        glass.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.appearance.texture"),
                new GhAccordion<UiSettings.BackgroundTexture>(() -> Arrays.asList(UiSettings.BackgroundTexture.values()), () -> s().style.texture,
                        value -> edit(() -> s().style.texture = value), InterfaceCards::textureLabel), GhAccordion.HEAD_H));
        glass.row(HudCards.slider("fc.ui.appearance.texture_opacity", 0, 100, 1, () -> s().style.textureOpacity,
                value -> s().style.textureOpacity = (int) Math.round(value), HudCards::percent));
        out.add(glass);
    }

    private static UiSettings s() {
        return UiRuntime.settings();
    }

    private static void edit(Runnable change) {
        VisualsCards.edit(change);
    }

    private static String fontLabel(UiSettings.FontFace face) {
        return switch (face) {
            case INTER -> "Inter";
            case ONEST -> "Onest";
            case MANROPE -> "Manrope";
            case RUBIK -> "Rubik";
            case JETBRAINS -> "JetBrains Mono";
            case VANILLA -> Tr.t("fc.ui.appearance.vanilla");
        };
    }

    // ---- client colour ----------------------------------------------------------------------------------

    private static List<String> looks() {
        List<String> ids = new ArrayList<>();
        ids.add(ThemePresets.MONO.id());
        ids.add(CUSTOM);
        for (ThemePresets.Preset preset : ThemePresets.ALL) {
            if (preset != ThemePresets.MONO) {
                ids.add(preset.id());
            }
        }
        return ids;
    }

    private static String currentLook() {
        ThemePresets.Preset preset = ThemePresets.matching(s());
        return preset == null ? CUSTOM : preset.id();
    }

    private static ThemePresets.Preset preset(String id) {
        for (ThemePresets.Preset preset : ThemePresets.ALL) {
            if (preset.id().equals(id)) {
                return preset;
            }
        }
        return null;
    }

    /** "Custom accent" keeps the neutral base and hands the client colour to the player's own accent. */
    private static void applyLook(String id) {
        edit(() -> {
            ThemePresets.Preset preset = preset(id);
            if (preset != null) {
                ThemePresets.apply(preset, s());
                return;
            }
            String accent = s().theme.accent;
            ThemePresets.apply(ThemePresets.MONO, s());
            s().theme.accent = accent;
            s().style.monochrome = false;
        });
    }

    private static String lookLabel(String id) {
        return Tr.t(CUSTOM.equals(id) ? "fc.ui.interface.look_custom" : "fc.ui.appearance.preset." + id);
    }

    private static Integer lookDot(String id) {
        ThemePresets.Preset preset = preset(id);
        if (preset == null) {
            return UiSettings.parseColor(s().theme.accent, 0xFF4168FF) | 0xFF000000;
        }
        if (preset == ThemePresets.MONO) {
            return ThemeTokens.current().textPrimary;
        }
        return UiSettings.parseColor(preset.build().theme.accent, 0xFF4168FF) | 0xFF000000;
    }

    private static String scopeLabel(UiSettings.AccentScope group) {
        return Tr.t("fc.ui.interface.scope." + group.name().toLowerCase(Locale.ROOT));
    }

    private static String scopeSummary() {
        List<UiSettings.AccentScope> active = s().theme.accentScope;
        if (active.isEmpty()) {
            return Tr.t("fc.ui.interface.scope_none");
        }
        StringBuilder text = new StringBuilder();
        for (UiSettings.AccentScope group : UiSettings.AccentScope.values()) {
            if (active.contains(group)) {
                text.append(text.isEmpty() ? "" : ", ").append(scopeLabel(group));
            }
        }
        return text.toString();
    }

    private static String textureLabel(UiSettings.BackgroundTexture texture) {
        return Tr.t("fc.ui.appearance.texture." + texture.name().toLowerCase(Locale.ROOT));
    }

    /** AUTO also names the look it currently resolves to. */
    private static String particleLabel(UiSettings.ParticleStyle style) {
        String name = Tr.t("fc.ui.appearance.particles." + style.name().toLowerCase(Locale.ROOT));
        if (style == UiSettings.ParticleStyle.AUTO) {
            UiSettings.ParticleStyle resolved = ThemeTokens.current().particles;
            name = Tr.t("fc.ui.appearance.particles.auto_named",
                    Tr.t("fc.ui.appearance.particles." + resolved.name().toLowerCase(Locale.ROOT)));
        }
        return name;
    }

    private static void copyThemeCode(ClientConfigScreen host) {
        MinecraftClient.getInstance().keyboard.setClipboard(ThemeCode.encode(s()));
        host.toast(Tr.t("fc.ui.appearance.code_copied"), GhToastHost.Kind.SUCCESS);
    }

    private static void pasteThemeCode(ClientConfigScreen host) {
        String clipboard = MinecraftClient.getInstance().keyboard.getClipboard();
        try {
            UiSettings decoded = ThemeCode.decode(clipboard);
            edit(() -> ThemeCode.apply(decoded, s()));
            host.toast(Tr.t("fc.ui.appearance.code_applied"), GhToastHost.Kind.SUCCESS);
        } catch (ThemeCode.InvalidCodeException exception) {
            host.toast(Tr.t("fc.ui.appearance.code_error." + exception.error().name().toLowerCase(Locale.ROOT)), GhToastHost.Kind.ERROR);
        }
    }

    /** Swatch row: seven accent presets as circles, then the picker for any other colour. Picking switches to the custom accent. */
    private static final class AccentRow extends GhContainer {
        private static final int DOT = 10;
        private final GhColorSwatch custom;

        AccentRow() {
            custom = add(new GhColorSwatch(() -> UiSettings.parseColor(s().theme.accent, 0xFF4168FF), AccentRow::pick, 0xFF4168FF));
            custom.setTooltip(Tr.t("fc.ui.appearance.custom_accent"));
        }

        private static void pick(int color) {
            edit(() -> {
                s().theme.accent = UiSettings.toHex(color);
                s().style.monochrome = false;
            });
        }

        private int step() {
            return Math.max(DOT + 2, Math.min(20, (w - 16 - 6) / ACCENT_PRESETS.length));
        }

        @Override
        public void layout() {
            custom.setBounds(x + w - 16, y + (h - 16) / 2, 16, 16);
        }

        @Override
        public boolean mouseClicked(GhMouse mouse) {
            if (super.mouseClicked(mouse)) {
                return true;
            }
            int index = (int) ((mouse.x() - x) / step());
            if (mouse.left() && mouse.x() >= x && index >= 0 && index < ACCENT_PRESETS.length) {
                pick(ACCENT_PRESETS[index]);
                return true;
            }
            return false;
        }

        @Override
        public void render(GhRender r) {
            ThemeTokens t = r.theme();
            int current = UiSettings.parseColor(s().theme.accent, 0xFF4168FF) | 0xFF000000;
            int step = step();
            for (int i = 0; i < ACCENT_PRESETS.length; i++) {
                int cx = x + i * step + (step - DOT) / 2;
                int cy = y + (h - DOT) / 2;
                boolean active = !t.monochrome && ACCENT_PRESETS[i] == current;
                boolean hovered = r.over(x + i * step, y, step, h);
                if (hovered) {
                    r.screen().requestPointer();
                }
                if (active || hovered) {
                    GlassRenderer.ring(r.ctx(), cx - 3, cy - 3, DOT + 6, DOT + 6, 5, r.c(active ? ACCENT_PRESETS[i] : t.strokeHover));
                }
                GlassRenderer.panel(r.ctx(), cx, cy, DOT, DOT, 5, r.c(ACCENT_PRESETS[i]));
            }
            renderChildren(r);
        }
    }
}
