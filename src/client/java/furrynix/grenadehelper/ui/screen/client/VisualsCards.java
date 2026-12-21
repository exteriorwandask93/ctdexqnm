package furrynix.grenadehelper.ui.screen.client;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.visuals.ShaderCompat;
import furrynix.grenadehelper.ui.ClientConfigScreen;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.module.ClientModules;
import furrynix.grenadehelper.ui.widget.GhAccordion;
import furrynix.grenadehelper.ui.widget.GhButton;
import furrynix.grenadehelper.ui.widget.GhColorSwatch;
import furrynix.grenadehelper.ui.widget.GhFieldRow;
import furrynix.grenadehelper.ui.widget.GhModuleCard;
import furrynix.grenadehelper.ui.widget.GhSegmented;
import furrynix.grenadehelper.ui.widget.GhSlider;
import furrynix.grenadehelper.ui.widget.GhToastHost;
import furrynix.grenadehelper.ui.widget.GhToggle;
import furrynix.grenadehelper.visuals.LightingPresets;
import furrynix.grenadehelper.visuals.SkyStyle;
import furrynix.grenadehelper.visuals.TimeOverride;
import furrynix.grenadehelper.visuals.WorldVisuals;
import net.minecraft.client.MinecraftClient;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Client-only atmosphere, lighting, world effects and weapon outline. All settings apply live.
 */
final class VisualsCards {
    /** The time slider moves in quarter hours. */
    private static final int TIME_STEP = 250;
    private static final List<UiSettings.LightingPreset> PRESETS = List.of(UiSettings.LightingPreset.DEFAULT,
            UiSettings.LightingPreset.VIBRANT, UiSettings.LightingPreset.TACTICAL, UiSettings.LightingPreset.MOODY_DUSK,
            UiSettings.LightingPreset.DEEP_SHADOW);

    private VisualsCards() {
    }

    private static final List<UiSettings.TimeMode> TIMES = List.of(UiSettings.TimeMode.SERVER, UiSettings.TimeMode.DAWN,
            UiSettings.TimeMode.NOON, UiSettings.TimeMode.SUNSET, UiSettings.TimeMode.NIGHT);

    /** The exact-time slider puts the mode on CUSTOM, which is not a list entry of its own. */
    private static String timeLabel(UiSettings.TimeMode mode) {
        return mode == UiSettings.TimeMode.CUSTOM ? Tr.t("fc.ui.visuals.time_exact")
                : Tr.t("fc.ui.visuals.time." + mode.name().toLowerCase(Locale.ROOT));
    }

    static void build(ClientConfigScreen host, List<GhModuleCard> out) {
        GhModuleCard sky = new GhModuleCard(ClientModules.byId("sky"), false);
        sky.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.visuals.sky"),
                new GhAccordion<UiSettings.SkyPreset>(() -> Arrays.asList(UiSettings.SkyPreset.values()), () -> v().sky,
                        value -> edit(() -> v().sky = value), VisualsCards::skyLabel).dot(VisualsCards::skyDot), GhAccordion.HEAD_H));
        for (UiSettings.SkyPreset preset : UiSettings.SkyPreset.values()) {
            sky.keyword(() -> skyLabel(preset));
        }
        sky.row(slider("sky_speed", 20, 250, 10, () -> v().skySpeed, x -> v().skySpeed = x, VisualsCards::speed));
        sky.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.visuals.time"),
                new GhAccordion<UiSettings.TimeMode>(() -> TIMES, () -> v().timeMode,
                        value -> edit(() -> v().timeMode = value), VisualsCards::timeLabel), GhAccordion.HEAD_H));
        // Dragging the slider switches to an exact time; until then it shows the time the chips or the server give.
        sky.row(GhFieldRow.slider(() -> Tr.t("fc.ui.visuals.time_exact"),
                new GhSlider(0, TimeOverride.DAY_TICKS - TIME_STEP, TIME_STEP, VisualsCards::shownTime, value -> edit(() -> {
                    v().timeMode = UiSettings.TimeMode.CUSTOM;
                    v().timeTicks = (int) Math.round(value);
                }), value -> TimeOverride.clock((int) Math.round(value)))));
        sky.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.visuals.weather"),
                new GhSegmented<UiSettings.WeatherMode>(() -> v().weather, value -> edit(() -> v().weather = value))
                        .option(UiSettings.WeatherMode.SERVER, () -> Tr.t("fc.ui.visuals.weather.server"), null)
                        .option(UiSettings.WeatherMode.CLEAR, () -> Tr.t("fc.ui.visuals.weather.clear"), null), 18));
        sky.row(toggle(() -> Tr.t("fc.ui.visuals.fog_sync"), () -> v().fogSync, value -> v().fogSync = value));
        sky.row(new GhModuleCard.Note(VisualsCards::skyNote, 4));
        out.add(sky);

        GhModuleCard lighting = new GhModuleCard(ClientModules.byId("lighting"), false);
        lighting.row(GhFieldRow.stacked(() -> Tr.t("fc.ui.visuals.lighting_preset"),
                new GhAccordion<UiSettings.LightingPreset>(() -> PRESETS, () -> l().preset,
                        value -> edit(() -> LightingPresets.apply(l(), value)), VisualsCards::presetLabel), GhAccordion.HEAD_H));
        lighting.row(percent("fc.ui.visuals.saturation", 0, 200, () -> l().saturation, value -> l().saturation = value));
        lighting.row(percent("fc.ui.visuals.contrast", 0, 100, () -> l().contrast, value -> l().contrast = value));
        lighting.row(percent("fc.ui.visuals.shadow_depth", 0, 100, () -> l().shadowDepth, value -> l().shadowDepth = value));
        lighting.row(percent("fc.ui.visuals.model_shading", 0, 100, () -> l().modelShading, value -> l().modelShading = value));
        lighting.row(new GhModuleCard.Actions(GhButton.of("fc.ui.visuals.lighting_reset", GhButton.Variant.SECONDARY, () -> {
            edit(() -> LightingPresets.apply(l(), UiSettings.LightingPreset.DEFAULT));
            host.toast(Tr.t("fc.ui.toast.lighting_reset"), GhToastHost.Kind.SUCCESS);
        }).icon(Icons.UNDO)), GhModuleCard.Actions.HEIGHT);
        lighting.row(new GhModuleCard.Note(VisualsCards::lightingNote, 6));
        out.add(lighting);
        effects(out);
    }

    private static void effects(List<GhModuleCard> out) {
        GhModuleCard jump = new GhModuleCard(ClientModules.byId("jump"), false);
        choice(jump, "jump_style", List.of(UiSettings.JumpStyle.values()), () -> v().jump.style, x -> v().jump.style = x);
        jump.row(slider("radius", 80, 250, 5, () -> v().jump.radius, x -> v().jump.radius = x,
                x -> String.format(Locale.ROOT, "%.2f", x / 100)));
        jump.row(slider("duration", 300, 1200, 50, () -> v().jump.duration, x -> v().jump.duration = x,
                x -> String.format(Locale.ROOT, "%.2f %s", x / 1000, Tr.t("fc.ui.visuals.seconds"))));
        colors(jump, () -> v().jump, List.of(UiSettings.EffectColor.ACCENT, UiSettings.EffectColor.CUSTOM));
        out.add(jump);

        GhModuleCard particles = new GhModuleCard(ClientModules.byId("world_particles"), false);
        choice(particles, "shape", List.of(UiSettings.Shape.values()), () -> v().particles.shape, x -> v().particles.shape = x);
        particles.row(slider("count", 20, 250, 1, () -> v().particles.count, x -> v().particles.count = x,
                x -> Long.toString(Math.round(x))));
        particles.row(slider("speed", 20, 300, 10, () -> v().particles.speed, x -> v().particles.speed = x, VisualsCards::speed));
        particles.row(slider("size", 5, 60, 1, () -> v().particles.size, x -> v().particles.size = x,
                x -> String.format(Locale.ROOT, "%.2f", x / 100)));
        choice(particles, "drift", List.of(UiSettings.Drift.values()), () -> v().particles.drift, x -> v().particles.drift = x);
        colors(particles, () -> v().particles, List.of(UiSettings.EffectColor.ACCENT, UiSettings.EffectColor.CUSTOM,
                UiSettings.EffectColor.RAINBOW));
        out.add(particles);

        GhModuleCard outline = new GhModuleCard(ClientModules.byId("outline"), false);
        choice(outline, "outline_style", List.of(UiSettings.OutlineStyle.values()), () -> v().outline.style, x -> v().outline.style = x);
        outline.row(slider("thickness", 1, 4, 1, () -> v().outline.thickness, x -> v().outline.thickness = x,
                x -> Math.round(x) + " px"));
        outline.row(slider("glow", 0, 100, 5, () -> v().outline.glow, x -> v().outline.glow = x, x -> Math.round(x) + "%"));
        colors(outline, () -> v().outline, List.of(UiSettings.EffectColor.ACCENT, UiSettings.EffectColor.CUSTOM,
                UiSettings.EffectColor.GRADIENT));
        outline.row(new GhModuleCard.Note(() -> Tr.t(ShaderCompat.shaderPackActive()
                ? "fc.ui.visuals.outline_shaders" : "fc.ui.visuals.target"), 3));
        outline.keyword(() -> Tr.t("fc.ui.visuals.target"));
        out.add(outline);
    }

    private static void colors(GhModuleCard card, Supplier<UiSettings.Effect> effect, List<UiSettings.EffectColor> modes) {
        card.row(slider("opacity", 0, 100, 5, () -> effect.get().opacity, x -> effect.get().opacity = x, x -> Math.round(x) + "%"));
        choice(card, "color_mode", modes, () -> effect.get().colorMode, x -> effect.get().colorMode = x);
        int fallback = 0xFF66DDFF;
        card.row(GhFieldRow.inline(() -> Tr.t("fc.ui.visuals.custom") + "  " + effect.get().color,
                new GhColorSwatch(() -> UiSettings.parseColor(effect.get().color, fallback), argb -> edit(() -> {
                    effect.get().color = UiSettings.toHex(argb | 0xFF000000);
                    effect.get().colorMode = UiSettings.EffectColor.CUSTOM;
                }), fallback), 16, 16));
    }

    private static String speed(double percent) {
        return String.format(Locale.ROOT, "%.1f×", percent / 100);
    }

    private static GhFieldRow slider(String key, int min, int max, int step, IntSupplier read,
                                     IntConsumer write, DoubleFunction<String> format) {
        return GhFieldRow.slider(() -> Tr.t("fc.ui.visuals." + key),
                new GhSlider(min, max, step, read::getAsInt, x -> edit(() -> write.accept((int) Math.round(x))), format));
    }

    private static <E extends Enum<E>> void choice(GhModuleCard card, String key, List<E> options,
                                                    Supplier<E> read, Consumer<E> write) {
        String label = "fc.ui.visuals." + key;
        Function<E, String> name = option -> Tr.t(label + "." + option.name().toLowerCase(Locale.ROOT));
        options.forEach(option -> card.keyword(() -> name.apply(option)));
        card.row(GhFieldRow.stacked(() -> Tr.t(label),
                new GhAccordion<>(() -> options, read, x -> edit(() -> write.accept(x)), name), GhAccordion.HEAD_H));
    }

    private static UiSettings.Visuals v() {
        return UiRuntime.settings().visuals;
    }

    private static UiSettings.Lighting l() {
        return v().lighting;
    }

    static void edit(Runnable change) {
        change.run();
        if (UiRuntime.store() != null) {
            UiRuntime.store().markDirty();
        }
    }

    static GhFieldRow toggle(Supplier<String> label, Supplier<Boolean> getter, Consumer<Boolean> setter) {
        return GhFieldRow.inline(label, new GhToggle(() -> Boolean.TRUE.equals(getter.get()), value -> edit(() -> setter.accept(value))),
                GhToggle.TRACK_W, GhToggle.TRACK_H);
    }

    /** Percent slider in steps of 5; moving one re-labels the preset to whatever the values now match. */
    private static GhFieldRow percent(String key, int min, int max, Supplier<Integer> getter, Consumer<Integer> setter) {
        return GhFieldRow.slider(() -> Tr.t(key), new GhSlider(min, max, 5, () -> getter.get() == null ? 0 : getter.get(),
                value -> edit(() -> {
                    setter.accept((int) Math.round(value));
                    l().preset = LightingPresets.match(l());
                }), value -> Math.round(value) + "%"));
    }

    private static String skyLabel(UiSettings.SkyPreset preset) {
        return Tr.t("fc.ui.visuals.sky." + preset.name().toLowerCase(Locale.ROOT));
    }

    private static Integer skyDot(UiSettings.SkyPreset preset) {
        SkyStyle style = SkyStyle.of(preset);
        return style == null ? null : 0xFF000000 | style.ambientRgb();
    }

    private static String presetLabel(UiSettings.LightingPreset preset) {
        return Tr.t("fc.ui.visuals.preset." + preset.name().toLowerCase(Locale.ROOT));
    }

    /** Ticks into the day the world currently shows, snapped to the slider's steps. */
    private static double shownTime() {
        int ticks = TimeOverride.ticks(v().timeMode, v().timeTicks);
        if (ticks < 0) {
            MinecraftClient client = MinecraftClient.getInstance();
            ticks = client.world == null ? TimeOverride.NOON : (int) Math.floorMod(client.world.getTimeOfDay(), (long) TimeOverride.DAY_TICKS);
        }
        return Math.min(TimeOverride.DAY_TICKS - TIME_STEP, Math.round(ticks / (double) TIME_STEP) * TIME_STEP);
    }

    private static String skyNote() {
        if (ShaderCompat.shaderPackActive()) {
            return Tr.t("fc.ui.visuals.note_shaders");
        }
        if (AnimClock.reduceMotion() && v().sky != UiSettings.SkyPreset.SERVER) {
            return Tr.t("fc.ui.visuals.note_reduced");
        }
        return Tr.t("fc.ui.visuals.sky_note");
    }

    private static String lightingNote() {
        if (ShaderCompat.shaderPackActive()) {
            return Tr.t("fc.ui.visuals.note_shaders");
        }
        if (WorldVisuals.gradeUnavailable()) {
            return Tr.t("fc.ui.visuals.note_unavailable");
        }
        return Tr.t("fc.ui.visuals.lighting_note");
    }
}
