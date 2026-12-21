package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhContainer;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GhScreen;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.Surfaces;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.Tween;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.module.ClientModule;
import furrynix.grenadehelper.ui.module.ClientModules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * A client module as a card: the header row {@code [icon] Title … [bind] [star] [switch]} over its settings.
 * Clicking the header folds the card to that single row and back, with the body sliding open like an accordion; the
 * command bar's compact mode folds every card at once, and a click still unfolds one in place.
 */
public final class GhModuleCard extends GhContainer implements GhSized {
    public static final int HEADER_H = 26;
    private static final int PAD = 10;
    private static final int ROW_GAP = 5;
    /** Per-module fold state for the session, so cards stay as the player left them when the menu is reopened. */
    private static final Map<String, Boolean> FOLDED = new HashMap<>();
    private static final Map<String, Boolean> UNFOLDED_IN_COMPACT = new HashMap<>();

    private record Row(GhComponent component, int height) {
    }

    private final ClientModule module;
    private final List<Row> rows = new ArrayList<>();
    private final List<Supplier<String>> keywords = new ArrayList<>();
    private final GhToggle toggle;
    private final GhIconToggle star;
    private final GhBindChip chip;
    private final Tween openAnim;
    private final Tween hoverHead = new Tween(0F);
    private int bodyHeight;
    private int laidOutWidth = -1;
    private int laidOutBody = -1;

    public GhModuleCard(ClientModule module, boolean foldedByDefault) {
        this.module = module;
        FOLDED.putIfAbsent(module.id, foldedByDefault);
        star = add(new GhIconToggle(() -> ClientModules.favorite(module.id) ? Icons.STAR_FILLED : Icons.STAR,
                () -> ClientModules.favorite(module.id),
                () -> Tr.t(ClientModules.favorite(module.id) ? "fc.ui.module.unstar" : "fc.ui.module.star"),
                () -> ClientModules.toggleFavorite(module.id)).bare(10));
        toggle = module.toggleable() ? add(new GhToggle(module::enabled, module::setEnabled)) : null;
        if (module.bindable()) {
            chip = add(new GhBindChip(() -> ClientModules.keyName(ClientModules.bind(module.id)), key -> ClientModules.setBind(module.id, key)));
        } else {
            chip = null;
        }
        openAnim = new Tween(open() ? 1F : 0F);
    }

    public ClientModule module() {
        return module;
    }

    // ---- content -------------------------------------------------------------------------------------

    /** Adds a row of fixed height; rows implementing {@link GhSized} are measured instead. */
    public <T extends GhComponent> T row(T component, int height) {
        rows.add(new Row(add(component), height));
        if (component instanceof GhFieldRow field) {
            keywords.add(field::labelText);
        }
        return component;
    }

    public <T extends GhComponent & GhSized> T row(T component) {
        return row(component, 0);
    }

    /** Extra search text for rows that have no label of their own. */
    public GhModuleCard keyword(Supplier<String> text) {
        keywords.add(text);
        return this;
    }

    /** Whether the module's title or one of its settings contains the (lower-case) query. */
    public boolean matches(String query) {
        if (query == null || query.isEmpty()) {
            return true;
        }
        if (Tr.t(module.titleKey).toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        for (Supplier<String> keyword : keywords) {
            String text = keyword.get();
            if (text != null && text.toLowerCase(Locale.ROOT).contains(query)) {
                return true;
            }
        }
        return false;
    }

    // ---- fold state ----------------------------------------------------------------------------------

    private static boolean compactMode() {
        return Boolean.TRUE.equals(UiRuntime.settings().theme.compactCards);
    }

    private boolean open() {
        return compactMode() ? Boolean.TRUE.equals(UNFOLDED_IN_COMPACT.get(module.id)) : !Boolean.TRUE.equals(FOLDED.get(module.id));
    }

    private void toggleFold() {
        if (compactMode()) {
            UNFOLDED_IN_COMPACT.put(module.id, !open());
        } else {
            FOLDED.put(module.id, open());
        }
    }

    /** Unfolds the card, e.g. when a search result jumps to it. */
    public void reveal() {
        if (!open()) {
            toggleFold();
        }
    }

    /** Called when the command bar switches compact mode: every card starts folded there. */
    public static void resetCompactUnfolds() {
        UNFOLDED_IN_COMPACT.clear();
    }

    // ---- layout --------------------------------------------------------------------------------------

    private int rowHeight(Row row, int width) {
        return row.component() instanceof GhSized sized ? sized.heightFor(width) : row.height();
    }

    private int measureBody(int width) {
        int inner = width - PAD * 2;
        int total = 0;
        for (Row row : rows) {
            total += rowHeight(row, inner) + ROW_GAP;
        }
        return rows.isEmpty() ? 0 : total - ROW_GAP + PAD;
    }

    @Override
    public int heightFor(int width) {
        bodyHeight = measureBody(width);
        boolean open = open();
        float reveal = openAnim.animateTo(open ? 1F : 0F, open ? 260F : 180F, open ? Easing.OUT_QUINT : Easing.OUT_CUBIC).value();
        return HEADER_H + Math.round(bodyHeight * reveal);
    }

    @Override
    public void layout() {
        int right = x + w - PAD;
        int cy = y + (HEADER_H - GhToggle.TRACK_H) / 2;
        if (toggle != null) {
            toggle.setBounds(right - GhToggle.TRACK_W, cy, GhToggle.TRACK_W, GhToggle.TRACK_H);
            right -= GhToggle.TRACK_W + 5;
        }
        star.setBounds(right - 14, y + (HEADER_H - 14) / 2, 14, 14);
        right -= 14 + 4;
        if (chip != null) {
            int cw = chip.preferredWidth();
            chip.setBounds(right - cw, y + (HEADER_H - GhBindChip.HEIGHT) / 2, cw, GhBindChip.HEIGHT);
        }
        int inner = w - PAD * 2;
        int ry = y + HEADER_H;
        boolean interactive = openAnim.value() > 0.5F && open();
        for (Row row : rows) {
            int rh = rowHeight(row, inner);
            row.component().setBounds(x + PAD, ry, inner, rh);
            row.component().setVisible(interactive);
            ry += rh + ROW_GAP;
        }
        laidOutWidth = w;
        laidOutBody = bodyHeight;
    }

    @Override
    public boolean mouseClicked(GhMouse mouse) {
        if (super.mouseClicked(mouse)) {
            return true;
        }
        if (mouse.left() && mouse.y() < y + HEADER_H && !rows.isEmpty()) {
            toggleFold();
            return true;
        }
        return false;
    }

    @Override
    public void render(GhRender r) {
        ThemeTokens t = r.theme();
        if (measureBody(w) != laidOutBody || w != laidOutWidth || rowsVisible() != (openAnim.value() > 0.5F && open())) {
            bodyHeight = measureBody(w);
            layout();
        }
        if (chip != null && chip.w() != chip.preferredWidth()) {
            layout();
        }
        float reveal = openAnim.value();
        boolean overHead = r.over(x, y, w, HEADER_H) && !overControl(r);
        float hover = hoverHead.toggle(overHead, 120F, 160F, Easing.OUT_QUAD);
        if (overHead && !rows.isEmpty()) {
            r.screen().requestPointer();
        }
        Surfaces.panel(r.ctx(), t, x, y, w, h, t.cardRadius, Colors.mix(t.card, t.cardHover, hover * (1F - reveal * 0.6F)), r.alpha());

        boolean on = module.enabled();
        int ink = on ? t.textPrimary : t.textSecondary;
        module.icon.draw(r.ctx(), x + PAD, y + (HEADER_H - 12) / 2, 12, r.c(on ? t.accentText : t.textTertiary));
        int titleRight = (chip != null ? chip.x() : star.x()) - 6;
        String title = Tr.t(module.titleKey);
        int titleRoom = titleRight - (x + PAD + 17);
        Fonts.Kind kind = Fonts.width(title, Fonts.Kind.TITLE) <= titleRoom ? Fonts.Kind.TITLE : Fonts.Kind.BODY;
        String shown = Fonts.ellipsize(title, kind, titleRoom);
        if (!shown.equals(title) && overHead) {
            r.screen().requestTooltip(this, title);
        }
        Fonts.drawCentered(r.ctx(), shown, kind, x + PAD + 17, y, HEADER_H, r.c(ink));
        star.render(r);
        if (toggle != null) {
            toggle.render(r);
        }
        if (chip != null) {
            chip.render(r);
        }

        if (reveal > 0.01F && h > HEADER_H + 2) {
            GlassRenderer.hDivider(r.ctx(), x + PAD, x + w - PAD, y + HEADER_H - 1, r.c(Colors.mulAlpha(t.divider, reveal)));
            boolean clip = reveal < 0.999F;
            if (clip) {
                r.ctx().enableScissor(x, y + HEADER_H, x + w, y + h - 1);
            }
            // A switched-off module keeps its settings readable but visibly at rest.
            GhRender body = r.withAlpha(reveal * (on ? 1F : 0.55F));
            for (Row row : rows) {
                GhComponent component = row.component();
                if (component.visible()) {
                    component.render(body);
                } else if (!AnimClock.reduceMotion()) {
                    component.render(body.withoutMouse());
                }
            }
            if (clip) {
                r.ctx().disableScissor();
            }
        }
        GlassRenderer.focusRing(r.ctx(), x, y, w, h, t.cardRadius, t, focusAnim.value() * r.alpha());
    }

    private boolean rowsVisible() {
        return !rows.isEmpty() && rows.get(0).component().visible();
    }

    private boolean overControl(GhRender r) {
        return star.contains(r.mouseX(), r.mouseY()) || toggle != null && toggle.contains(r.mouseX(), r.mouseY())
                || chip != null && chip.contains(r.mouseX(), r.mouseY());
    }

    /** Caption text wrapped to at most {@code maxLines} lines inside a card. */
    public static final class Note extends GhComponent implements GhSized {
        private final Supplier<String> text;
        private final int maxLines;
        private Supplier<Integer> color;

        public Note(Supplier<String> text, int maxLines) {
            this.text = text;
            this.maxLines = maxLines;
        }

        public Note color(Supplier<Integer> value) {
            color = value;
            return this;
        }

        @Override
        public int heightFor(int width) {
            String value = text.get();
            if (value == null || value.isEmpty()) {
                return 0;
            }
            return Math.min(maxLines, Math.max(1, GhScreen.wrap(value, Fonts.Kind.CAPTION, width).size())) * 10;
        }

        @Override
        public void render(GhRender r) {
            String value = text.get();
            if (value == null || value.isEmpty()) {
                return;
            }
            List<String> lines = GhScreen.wrap(value, Fonts.Kind.CAPTION, w);
            int ly = y;
            int ink = color == null ? r.theme().textTertiary : color.get();
            for (int i = 0; i < Math.min(maxLines, lines.size()); i++) {
                String line = i == maxLines - 1 && lines.size() > maxLines ? Fonts.ellipsize(lines.get(i) + Fonts.ELLIPSIS, Fonts.Kind.CAPTION, w)
                        : lines.get(i);
                Fonts.drawCentered(r.ctx(), line, Fonts.Kind.CAPTION, x, ly, 10, r.c(ink));
                ly += 10;
            }
            if (lines.size() > maxLines && r.over(x, y, w, h)) {
                r.screen().requestTooltip(this, value);
            }
        }
    }

    /** Buttons sharing one row equally, so no label is clipped. */
    public static final class Actions extends GhContainer {
        public static final int HEIGHT = 18;
        private final List<GhButton> buttons;

        public Actions(GhButton... buttons) {
            this.buttons = List.of(buttons);
            for (GhButton button : buttons) {
                add(button);
            }
        }

        @Override
        public void layout() {
            int gap = 5;
            int each = (w - gap * (buttons.size() - 1)) / buttons.size();
            int bx = x;
            for (int i = 0; i < buttons.size(); i++) {
                int bw = i == buttons.size() - 1 ? x + w - bx : each;
                buttons.get(i).setBounds(bx, y, bw, h);
                bx += bw + gap;
            }
        }
    }

    /** The section a module's sidebar entry belongs to, for the "All" view's caption under search results. */
    public UiSettings.Section section() {
        return module.section;
    }
}
