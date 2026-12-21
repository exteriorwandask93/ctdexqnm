package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.config.UiSettings.Section;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.screen.tab.MenuTab;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MenuSessionStateTest {
    @Test
    void sharedModuleViewsKeepIndependentPositions() {
        var state = new MenuSessionState();
        for (Section tab : Section.values()) {
            state.saveOffset(tab, tab.ordinal() * 17 + 0.75F);
        }
        for (Section tab : Section.values()) {
            assertEquals(tab.ordinal() * 17 + 0.75F, state.offset(tab));
        }
    }

    @Test
    void restoringAnUnchangedQueryKeepsFiltersAndScroll() {
        var state = new MenuSessionState();
        state.changeSearch("небо");
        state.section = Section.FAVORITES;
        state.beforeFavorites = Section.HUD;
        state.saveOffset(Section.HUD, 327);
        state.changeSearch("небо");
        assertEquals("небо", state.search);
        assertEquals(327, state.offset(state.beforeFavorites));
        assertEquals(Section.FAVORITES, state.section);
        state.changeSearch("sky");
        assertEquals(0, state.offset(Section.HUD));
    }

    @Test
    void removedTabNamesFallBackToAll() {
        var state = new MenuSessionState();
        for (String id : new String[]{"LINEUPS", "CAPTURE", "LIBRARY", "SHARE", "unknown"}) {
            Section saved = new com.google.gson.Gson().fromJson('"' + id + '"', Section.class);
            assertEquals(Section.ALL, state.restoreSection(saved));
        }
        assertEquals(Section.VISUALS, state.restoreSection(Section.VISUALS));
    }

    @Test
    void layoutBeforeRestoreClampsTabImmediately() {
        var tab = new MenuTab() {
            @Override protected int layoutContent(int x, int y, int w, int h) { return 450; }
            @Override protected void renderBackdrop(GhRender r) { }
        };
        tab.setBounds(0, 0, 200, 150);
        tab.restoreScroll(235.5F);
        assertEquals(235.5F, tab.scrollOffset());
        tab.setBounds(0, 0, 600, 420);
        tab.restoreScroll(235.5F);
        assertEquals(30, tab.scrollOffset());
        tab.restoreScroll(-42);
        assertEquals(0, tab.scrollOffset());
    }
}
