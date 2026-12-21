package furrynix.grenadehelper.display;

import furrynix.grenadehelper.config.UiSettings;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public record DisplayMode(int width, int height, int hz) {
    public static final DisplayMode DESKTOP = new DisplayMode(0, 0, 0);

    public static DisplayMode saved(UiSettings.Display settings) {
        return new DisplayMode(settings.displayModeWidth, settings.displayModeHeight, settings.displayModeRefreshHz);
    }

    static DisplayMode target(UiSettings.Display settings, boolean active, List<DisplayMode> modes) {
        return active && settings.borderlessFullscreen && settings.autoSwitchDisplayMode
                ? saved(settings).resolve(modes) : DESKTOP;
    }

    public void save(UiSettings.Display settings) {
        settings.displayModeWidth = width;
        settings.displayModeHeight = height;
        settings.displayModeRefreshHz = hz;
    }

    public String label(String desktop) {
        return equals(DESKTOP) ? desktop : width + "x" + height + " @ " + hz + " Hz";
    }

    public static List<DisplayMode> choices(Collection<DisplayMode> modes) {
        var order = Comparator.comparingInt(DisplayMode::width).thenComparingInt(DisplayMode::height)
                .thenComparingInt(DisplayMode::hz).reversed();
        return Stream.concat(Stream.of(DESKTOP), modes.stream()
                .filter(m -> m.width > 0 && m.height > 0 && m.hz > 0).distinct().sorted(order)).toList();
    }

    public DisplayMode resolve(List<DisplayMode> modes) {
        return modes.contains(this) ? this : DESKTOP;
    }
}
