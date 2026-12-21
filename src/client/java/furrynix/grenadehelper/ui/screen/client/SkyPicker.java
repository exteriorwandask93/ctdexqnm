package furrynix.grenadehelper.ui.screen.client;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.config.UiSettings.SkyPreset;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhContainer;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Gradients;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.widget.GhAccordion;
import furrynix.grenadehelper.ui.widget.GhButton;
import furrynix.grenadehelper.ui.widget.GhColorSwatch;
import furrynix.grenadehelper.ui.widget.GhFieldRow;
import furrynix.grenadehelper.ui.widget.GhModuleCard;
import furrynix.grenadehelper.ui.widget.GhSegmented;
import furrynix.grenadehelper.ui.widget.GhSized;
import furrynix.grenadehelper.visuals.SkyImages;
import furrynix.grenadehelper.visuals.SkyStyle;
import net.minecraft.util.Util;

import java.util.Arrays;
import java.util.List;

import static furrynix.grenadehelper.ui.screen.client.VisualsCards.*;

final class SkyPicker extends GhContainer implements GhSized {
    private static final int PAGE = 6;
    private static final int GAP = 4;
    private static final int TILE = 34;
    private static final List<SkyPreset> ALL = List.of(SkyPreset.values());
    private static final List<SkyPreset> CUSTOM = List.of(SkyPreset.IMAGE, SkyPreset.SOLID);
    private static final List<SkyPreset> ANIMATED = ALL.stream().filter(p -> p != SkyPreset.SERVER && !CUSTOM.contains(p)).toList();

    private List<SkyPreset> items = ALL;
    private int page = Math.max(0, items.indexOf(v().sky)) / PAGE;
    private final GhSegmented<List<SkyPreset>> tabs = add(new GhSegmented<List<SkyPreset>>(() -> items, this::category)
            .option(ALL, () -> Tr.t("fc.ui.sky.all"), null)
            .option(ANIMATED, () -> Tr.t("fc.ui.sky.animated"), null)
            .option(CUSTOM, () -> Tr.t("fc.ui.sky.custom"), null));
    private final Tile[] tiles = new Tile[PAGE];
    private final GhButton previous = add(new GhButton(() -> "‹", GhButton.Variant.SECONDARY, () -> turn(-1)));
    private final GhButton next = add(new GhButton(() -> "›", GhButton.Variant.SECONDARY, () -> turn(1)));
    private final GhFieldRow speed = add(slider("sky_speed", 20, 250, 10, () -> v().skySpeed,
            x -> v().skySpeed = x, VisualsCards::speed));
    private final GhFieldRow color = add(GhFieldRow.inline(() -> Tr.t("fc.ui.sky.color") + "  " + v().skyColor,
            new GhColorSwatch(() -> UiSettings.parseColor(v().skyColor, 0xFF7799DD),
                    c -> edit(() -> v().skyColor = UiSettings.toHex(c | 0xFF000000)), 0xFF7799DD), 16, 16));
    private final GhFieldRow files = add(GhFieldRow.stacked(() -> Tr.t(SkyImages.failed() ? "fc.ui.sky.error" : "fc.ui.sky.file"),
            new GhAccordion<>(SkyImages::names, () -> v().skyImage, name -> edit(() -> v().skyImage = name),
                    name -> name.isEmpty() ? Tr.t("fc.ui.sky.choose") : name), GhAccordion.HEAD_H));
    private final GhModuleCard.Actions actions = add(new GhModuleCard.Actions(
            GhButton.of("fc.ui.sky.open", GhButton.Variant.SECONDARY,
                    () -> Util.getOperatingSystem().open(SkyImages.folder().toFile())),
            GhButton.of("fc.ui.sky.refresh", GhButton.Variant.SECONDARY, () -> {
                SkyImages.refresh();
                selectOnlyPhoto();
            })));
    private final GhFieldRow panorama = add(toggle(() -> Tr.t("fc.ui.sky.panorama"), () -> v().panoramic, b -> v().panoramic = b));
    private final GhFieldRow brightness = add(slider("sky_brightness", 0, 150, 5, () -> v().skyBrightness,
            x -> v().skyBrightness = x, HudCards::percent));
    private final GhFieldRow rotation = add(slider("sky_rotation", 0, 360, 5, () -> v().skyRotation,
            x -> v().skyRotation = x, x -> Math.round(x) + "°"));

    SkyPicker() {
        Arrays.setAll(tiles, i -> add(new Tile()));
    }

    private void category(List<SkyPreset> list) {
        items = list;
        page = Math.max(0, list.indexOf(v().sky)) / PAGE;
        layout();
    }

    private void turn(int delta) {
        page = Math.floorMod(page + delta, Math.ceilDiv(items.size(), PAGE));
        layout();
    }

    private int columns(int width) {
        return width >= 264 ? 3 : 2;
    }

    private int gridHeight(int width) {
        return 18 + Math.ceilDiv(Math.min(PAGE, items.size()), columns(width)) * (TILE + GAP)
                + (items.size() > PAGE ? 20 : 0);
    }

    private int controls(int width, boolean position) {
        int height = gridHeight(width);
        for (GhComponent row : List.of(speed, color, files, actions, panorama, brightness, rotation)) {
            boolean show = row == speed ? ANIMATED.contains(v().sky) : row == color ? v().sky == SkyPreset.SOLID
                    : v().sky == SkyPreset.IMAGE;
            if (position) row.setVisible(show);
            if (!show) continue;
            int rh = row instanceof GhSized sized ? sized.heightFor(width) : GhModuleCard.Actions.HEIGHT;
            if (position) row.setBounds(x, y + height + GAP, width, rh);
            height += rh + GAP;
        }
        return height;
    }

    @Override
    public int heightFor(int width) {
        return controls(width, false);
    }

    @Override
    public void layout() {
        tabs.setBounds(x, y, w, 18);
        int columns = columns(w);
        for (int i = 0; i < PAGE; i++) {
            int index = page * PAGE + i;
            Tile tile = tiles[i];
            tile.setVisible(index < items.size());
            if (!tile.visible()) continue;
            tile.preset = items.get(index);
            int col = i % columns;
            int left = col * (w + GAP) / columns;
            int right = (col + 1) * (w + GAP) / columns - GAP;
            tile.setBounds(x + left, y + 18 + GAP + i / columns * (TILE + GAP), right - left, TILE);
        }
        int py = y + gridHeight(w) - 16;
        previous.setVisible(items.size() > PAGE).setBounds(x, py, 26, 16);
        next.setVisible(items.size() > PAGE).setBounds(x + w - 26, py, 26, 16);
        controls(w, true);
    }

    @Override
    public void render(GhRender r) {
        super.render(r);
        if (items.size() > PAGE) {
            Fonts.drawCenteredBoth(r.ctx(), (page + 1) + " / " + Math.ceilDiv(items.size(), PAGE), Fonts.Kind.BADGE,
                    x, y + gridHeight(w) - 16, w, 16, r.c(r.theme().textSecondary));
        }
    }

    private static void selectOnlyPhoto() {
        if (v().skyImage.isEmpty() && SkyImages.names().size() == 1) {
            edit(() -> v().skyImage = SkyImages.names().getFirst());
        }
    }

    private static final class Tile extends GhComponent {
        private SkyPreset preset;

        @Override
        public boolean mouseClicked(GhMouse mouse) {
            if (!mouse.left()) return false;
            edit(() -> v().sky = preset);
            if (preset == SkyPreset.IMAGE) selectOnlyPhoto();
            return true;
        }

        @Override
        public void render(GhRender r) {
            var t = r.theme();
            boolean active = preset == v().sky;
            boolean hover = isHovered(r);
            if (hover) r.screen().requestPointer();
            GlassRenderer.panel(r.ctx(), x, y, w, h, 5, r.c(active ? t.accentSoft : hover ? t.cardHover : t.fieldBg));
            GlassRenderer.ring(r.ctx(), x, y, w, h, 5, r.c(active ? t.accent : hover ? t.strokeHover : t.strokeDefault));
            SkyStyle style = SkyStyle.of(preset);
            int low = style == null ? 0xCFE9FF : style.horizonRgb();
            int high = style == null ? 0x4688DE : style == SkyStyle.SOLID ? low : style.zenithRgb();
            Gradients.panel(r.ctx(), x + 3, y + 3, w - 6, 10, 3,
                    new Gradients.Spec(r.c(0xFF000000 | high), r.c(0xFF000000 | low), UiSettings.GradientDirection.DIAGONAL, 0));
            if (active) {
                GlassRenderer.panel(r.ctx(), x + w - 14, y + 3, 11, 10, 3, r.c(t.shell));
                Icons.CHECK.draw(r.ctx(), x + w - 13, y + 4, 8, r.c(t.accentText));
            }
            String name = skyLabel(preset);
            int split = name.indexOf(' ');
            int ink = r.c(active ? t.accentText : t.textPrimary);
            if (split > 0 && Fonts.width(name, Fonts.Kind.BADGE) > w - 6) {
                line(r, name.substring(0, split), y + 14, ink);
                line(r, name.substring(split + 1), y + 23, ink);
            } else {
                line(r, name, y + 18, ink);
            }
        }

        private void line(GhRender r, String name, int top, int ink) {
            int width = Fonts.width(name, Fonts.Kind.BADGE);
            float fit = Math.min(1F, (w - 6F) / Math.max(1, width));
            var pose = r.ctx().getMatrices();
            pose.pushMatrix();
            pose.translate(x + (w - width * fit) / 2F, top);
            pose.scale(fit, fit);
            Fonts.drawCentered(r.ctx(), name, Fonts.Kind.BADGE, 0, 0, 9, ink);
            pose.popMatrix();
        }
    }
}
