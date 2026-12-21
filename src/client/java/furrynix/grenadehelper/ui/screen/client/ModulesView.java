package furrynix.grenadehelper.ui.screen.client;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.ClientConfigScreen;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.module.ClientModules;
import furrynix.grenadehelper.ui.screen.tab.MenuTab;
import furrynix.grenadehelper.ui.widget.GhModuleCard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The client views (All, Visuals, HUD, Interface, Favourites): every module card lives here once and the sidebar only
 * changes which of them are shown. Cards flow into two or three columns, each card going to the shortest one, and the
 * grid is laid out again whenever a card's height animates, so an unfolding accordion pushes the cards below it
 * smoothly.
 */
public final class ModulesView extends MenuTab {
    private static final int GAP = 6;
    private static final int MIN_COLUMN = 196;
    private final List<GhModuleCard> cards = new ArrayList<>();
    private final int[] heights;
    private UiSettings.Section section = UiSettings.Section.ALL;
    private String query = "";
    private int shown;

    public ModulesView(ClientConfigScreen host) {
        VisualsCards.build(host, cards);
        HudCards.build(host, cards);
        InterfaceCards.build(host, cards);
        for (GhModuleCard card : cards) {
            add(card);
        }
        heights = new int[cards.size()];
    }

    public void show(UiSettings.Section value) {
        if (section != value) {
            section = value;
        }
    }

    /** Filters the cards by a search text matched against module titles and setting labels. */
    public void setQuery(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (!normalized.equals(query)) {
            query = normalized;
            if (w > 0) {
                resetScroll();
            }
        }
    }

    /** Cards matching a search text, in card order, whatever the current section. */
    public List<GhModuleCard> search(String text) {
        String normalized = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        List<GhModuleCard> found = new ArrayList<>();
        if (!normalized.isEmpty()) {
            for (GhModuleCard card : cards) {
                if (card.matches(normalized)) {
                    found.add(card);
                }
            }
        }
        return found;
    }

    /** How many cards the last layout showed. */
    public int shownCount() {
        return shown;
    }

    /** Number of cards matching a search text, without building the list. */
    public int matchCount(String text) {
        String normalized = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        int count = 0;
        for (GhModuleCard card : cards) {
            if (card.matches(normalized)) {
                count++;
            }
        }
        return count;
    }

    public static int columns(int width) {
        return Math.max(1, Math.min(3, (width + GAP) / (MIN_COLUMN + GAP)));
    }

    @Override
    protected int layoutContent(int x, int y, int w, int h) {
        int columns = columns(w);
        int columnW = (w - GAP * (columns - 1)) / columns;
        int[] bottoms = new int[columns];
        shown = 0;
        for (int i = 0; i < cards.size(); i++) {
            GhModuleCard card = cards.get(i);
            boolean visible = ClientModules.shownIn(card.module(), section) && card.matches(query);
            card.setVisible(visible);
            if (!visible) {
                heights[i] = -1;
                continue;
            }
            shown++;
            int column = 0;
            for (int c = 1; c < columns; c++) {
                if (bottoms[c] < bottoms[column]) {
                    column = c;
                }
            }
            int cardH = card.heightFor(columnW);
            heights[i] = cardH;
            int cardX = column == columns - 1 ? x + w - columnW : x + column * (columnW + GAP);
            card.setBounds(cardX, y + bottoms[column], columnW, cardH);
            bottoms[column] += cardH + GAP;
        }
        int tallest = 0;
        for (int bottom : bottoms) {
            tallest = Math.max(tallest, bottom);
        }
        return Math.max(0, tallest - GAP);
    }

    @Override
    public void render(GhRender r) {
        int columns = columns(w);
        int columnW = (w - GAP * (columns - 1)) / columns;
        boolean stale = false;
        for (int i = 0; i < cards.size() && !stale; i++) {
            GhModuleCard card = cards.get(i);
            boolean visible = ClientModules.shownIn(card.module(), section) && card.matches(query);
            stale = visible ? heights[i] != card.heightFor(columnW) : heights[i] != -1;
        }
        if (stale) {
            layout();
        }
        super.render(r);
    }

    @Override
    protected void renderBackdrop(GhRender r) {
        if (shown > 0) {
            return;
        }
        ThemeTokens t = r.theme();
        boolean favorites = section == UiSettings.Section.FAVORITES && query.isEmpty();
        String title = Tr.t(favorites ? "fc.ui.modules.no_favorites" : "fc.ui.modules.no_match");
        String hint = Tr.t(favorites ? "fc.ui.modules.no_favorites_hint" : "fc.ui.modules.no_match_hint");
        int cy = y + h / 2 - 22;
        (favorites ? Icons.STAR : Icons.SEARCH).draw(r.ctx(), x + (w - 16) / 2, cy, 16, r.c(t.textTertiary));
        Fonts.drawCenteredBoth(r.ctx(), Fonts.ellipsize(title, Fonts.Kind.TITLE, w - 16), Fonts.Kind.TITLE, x, cy + 20, w, 16, r.c(t.textPrimary));
        Fonts.drawCenteredBoth(r.ctx(), Fonts.ellipsize(hint, Fonts.Kind.BODY, w - 16), Fonts.Kind.BODY, x, cy + 36, w, 13, r.c(t.textSecondary));
    }
}
