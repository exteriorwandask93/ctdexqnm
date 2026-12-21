package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.config.UiSettings.Section;

import java.util.Arrays;

/** Navigation state shared across menu instances during a client session. */
public final class MenuSessionState {
    private final float[] offsets = new float[Section.values().length];
    Section section;
    Section beforeFavorites = Section.ALL;
    String search = "";

    Section restoreSection(Section saved) {
        if (section != null) {
            return section;
        }
        return saved == null || saved == Section.FAVORITES ? Section.ALL : saved;
    }

    public static float clamp(float offset, float max) {
        return Math.max(0, Math.min(offset, max));
    }

    public void saveOffset(Section tab, float value) {
        offsets[tab.ordinal()] = value;
    }

    public float offset(Section tab) {
        return offsets[tab.ordinal()];
    }

    void changeSearch(String next) {
        if (!search.equals(next)) {
            search = next;
            Arrays.fill(offsets, 0);
        }
    }
}
