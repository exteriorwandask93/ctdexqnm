package furrynix.grenadehelper.ui.screen.client;

import furrynix.grenadehelper.display.DisplayMode;
import furrynix.grenadehelper.display.WindowsDisplay;
import furrynix.grenadehelper.ui.core.GhContainer;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.widget.GhButton;
import furrynix.grenadehelper.ui.widget.GhSized;
import net.minecraft.client.MinecraftClient;

import java.util.List;

final class DisplayModePicker extends GhContainer implements GhSized {
    private static final int PAGE = 5;
    private static final int ROW = 20;
    private final GhButton header;
    private final GhButton previous;
    private final GhButton next;
    private final GhButton[] options = new GhButton[PAGE];
    private int page;
    private boolean open;

    DisplayModePicker() {
        header = add(new GhButton(() -> label(selected()), GhButton.Variant.SECONDARY, () -> {
            open = !open;
            page = Math.max(0, modes().indexOf(selected())) / PAGE;
            layout();
        }).icon(Icons.CHEVRON_DOWN));
        previous = add(new GhButton(() -> "‹", GhButton.Variant.SECONDARY, () -> turn(-1)));
        next = add(new GhButton(() -> "›", GhButton.Variant.SECONDARY, () -> turn(1)));
        for (int i = 0; i < PAGE; i++) {
            int row = i;
            options[i] = add(new GhButton(() -> label(option(row)), GhButton.Variant.GHOST, () -> {
                var mode = option(row);
                VisualsCards.edit(() -> mode.save(UiRuntime.settings().display));
                open = false;
                layout();
            }));
        }
    }

    private static List<DisplayMode> modes() {
        return WindowsDisplay.choices(MinecraftClient.getInstance().getWindow());
    }

    private static DisplayMode selected() {
        return DisplayMode.saved(UiRuntime.settings().display);
    }

    static String status() {
        if (!WindowsDisplay.supported()) return Tr.t("fc.ui.display.windows");
        if (WindowsDisplay.failed()) return Tr.t("fc.ui.display.failed");
        if (!modes().contains(selected())) return Tr.t("fc.ui.display.unavailable");
        return Tr.t("fc.ui.display.note");
    }

    private static String label(DisplayMode mode) {
        return mode.label(Tr.t("fc.ui.display.desktop"));
    }

    private DisplayMode option(int row) {
        int index = page * PAGE + row;
        var modes = modes();
        return index < modes.size() ? modes.get(index) : DisplayMode.DESKTOP;
    }

    private void turn(int delta) {
        page = Math.floorMod(page + delta, Math.ceilDiv(modes().size(), PAGE));
        layout();
    }

    @Override
    public int heightFor(int width) {
        return open ? ROW * (PAGE + 2) : ROW;
    }

    @Override
    public void layout() {
        header.setBounds(x, y, w, ROW - 2);
        var modes = modes();
        if (page * PAGE >= modes.size()) page = 0;
        for (int i = 0; i < PAGE; i++) {
            options[i].variant(option(i).equals(selected()) ? GhButton.Variant.PRIMARY : GhButton.Variant.GHOST);
            options[i].setVisible(open && page * PAGE + i < modes.size()).setBounds(x, y + (i + 1) * ROW, w, ROW - 2);
        }
        int bottom = y + (PAGE + 1) * ROW;
        previous.setVisible(open && modes.size() > PAGE).setBounds(x, bottom, w / 2 - 2, ROW - 2);
        next.setVisible(open && modes.size() > PAGE).setBounds(x + w / 2 + 2, bottom, w / 2 - 2, ROW - 2);
    }
}
