package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.auth.SupabaseAccessController;
import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.hud.MusicOverlayLayout.Bounds;
import furrynix.grenadehelper.hud.MusicOverlayLayout.Controls;
import furrynix.grenadehelper.hud.WindowsMediaBridge.Command;
import furrynix.grenadehelper.hud.WindowsMediaBridge.Track;
import furrynix.grenadehelper.ui.ClientConfigScreen;
import furrynix.grenadehelper.ui.OverlayMoveScreen;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.Surfaces;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tween;
import furrynix.grenadehelper.ui.core.UiRuntime;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import static furrynix.grenadehelper.hud.MusicOverlayLayout.HEIGHT;
import static furrynix.grenadehelper.hud.WindowsMediaBridge.COVER_SIZE;

public final class MusicOverlay {
    private static final Identifier COVER = Identifier.of("furrynixclient", "music_cover");
    private static final Track PREVIEW = new Track("Midnight", "Furrynix Client", true, 42, 100, 0, 0, null);
    private static final Tween VISIBILITY = new Tween(0);
    private static final Tween LEVEL = new Tween(0);
    private static WindowsMediaBridge bridge;
    private static Track displayed;
    private static double songStart;
    private static int[] uploaded;
    private static Track current;
    private static Controls hudControls;
    private static boolean hudPress;
    private static final Command[] BUTTONS = {Command.PREVIOUS, Command.TOGGLE_PLAY_PAUSE, Command.NEXT};
    private static int pressed = -1;
    private static long pressedAt;

    private MusicOverlay() {
    }

    public static void tick(SupabaseAccessController access) {
        UiSettings.Music music = UiRuntime.settings().hud.music;
        if (!music.enabled || access.proof().isEmpty() || !WindowsMediaBridge.supported()) {
            if (bridge != null) {
                shutdown();
            }
            return;
        }
        if (bridge == null) {
            bridge = new WindowsMediaBridge(music.showCover);
        }
        Track track = bridge.sample(music.showCover);
        current = track;
        boolean visible = track != null && (track.playing() || !music.hidePaused);
        VISIBILITY.toggle(visible, 260, 200, Easing.OUT_CUBIC);
        LEVEL.toggle(track != null && track.playing(), 220, 420, Easing.OUT_CUBIC);
        if (visible) {
            if (!track.sameSong(displayed)) {
                songStart = AnimClock.animTime();
            }
            displayed = track;
        } else if (!VISIBILITY.running()) {
            displayed = null;
        }
        updateCover(music.showCover && displayed != null ? displayed.cover() : null);
    }

    public static void shutdown() {
        if (bridge != null) {
            bridge.close();
            bridge = null;
        }
        VISIBILITY.snap(0);
        LEVEL.snap(0);
        current = null;
        displayed = null;
        hudControls = null;
        updateCover(null);
    }

    private static void updateCover(int[] pixels) {
        if (pixels == uploaded) {
            return;
        }
        var textures = MinecraftClient.getInstance().getTextureManager();
        if (pixels == null) {
            textures.destroyTexture(COVER);
        } else {
            NativeImage image = new NativeImage(COVER_SIZE, COVER_SIZE, false);
            for (int i = 0; i < pixels.length; i++) {
                image.setColorArgb(i % COVER_SIZE, i / COVER_SIZE, pixels[i]);
            }
            textures.registerTexture(COVER, new NativeImageBackedTexture(() -> "Furrynix Client Now Playing", image));
        }
        uploaded = pixels;
    }

    public static void registerInput() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            hudControls = null;
            hudPress = false;
            if (screen instanceof ChatScreen || screen instanceof ClientConfigScreen) {
                ScreenMouseEvents.allowMouseClick(screen).register((owner, click) -> {
                    if (click.button() != 0 || hudControls == null || !interactive(owner, click.x(), click.y())) {
                        return true;
                    }
                    int button = hudControls.hit(click.x(), click.y());
                    if (button < 0) {
                        return true;
                    }
                    hudPress = true;
                    press(button);
                    return false;
                });
                ScreenMouseEvents.allowMouseDrag(screen).register((owner, click, dx, dy) -> click.button() != 0 || !hudPress);
                ScreenMouseEvents.allowMouseRelease(screen).register((owner, click) -> {
                    if (click.button() != 0 || !hudPress) {
                        return true;
                    }
                    hudPress = false;
                    return false;
                });
            }
        });
    }

    private static boolean interactive(Screen screen, double x, double y) {
        return !MinecraftClient.getInstance().mouse.isCursorLocked() && (screen instanceof ChatScreen
                || screen instanceof ClientConfigScreen menu && menu.outsideMenu(x, y));
    }

    private static void press(int button) {
        if (bridge != null && UiRuntime.settings().hud.music.enabled && bridge.send(BUTTONS[button])) {
            pressed = button;
            pressedAt = AnimClock.now();
        }
    }

    public static GhComponent controlsRow() {
        return new GhComponent() {
            private Controls bounds() {
                return new Controls(x + (w - 60) / 2, y, 20);
            }

            @Override
            public boolean mouseClicked(GhMouse mouse) {
                int button = bounds().hit(mouse.x(), mouse.y());
                if (!mouse.left() || button < 0) {
                    return false;
                }
                press(button);
                return true;
            }

            @Override
            public void render(GhRender r) {
                Controls buttons = bounds();
                int hover = buttons.hit(r.mouseX(), r.mouseY());
                if (hover >= 0 && current != null) {
                    r.screen().requestPointer();
                }
                drawButtons(r.ctx(), buttons, current, hover, r.alpha());
            }
        };
    }

    private static void drawButtons(DrawContext context, Controls buttons, Track track, int hover, float alpha) {
        ThemeTokens theme = ThemeTokens.current();
        for (int i = 0; i < BUTTONS.length; i++) {
            int size = buttons.size();
            int x = buttons.x() + size * i;
            boolean down = pressed == i && AnimClock.now() - pressedAt < 135;
            boolean highlight = track != null && (hover == i || down);
            if (highlight) {
                int color = Colors.pct(theme.accent, down ? 44 : 22);
                GlassRenderer.panel(context, x, buttons.y(), size, size, size / 2, Colors.mulAlpha(color, alpha));
            }
            Icons icon = switch (BUTTONS[i]) {
                case PREVIOUS -> Icons.PREVIOUS;
                case TOGGLE_PLAY_PAUSE -> track != null && track.playing() ? Icons.PAUSE : Icons.PLAY;
                case NEXT -> Icons.NEXT;
            };
            int iconSize = size == 20 ? 14 : 12;
            int inset = (size - iconSize) / 2;
            int ink = track == null ? theme.textDisabled : highlight ? theme.accentText : theme.textPrimary;
            icon.draw(context, x + inset, buttons.y() + inset, iconSize, Colors.mulAlpha(ink, alpha));
        }
    }

    public static void renderHud(DrawContext context, SupabaseAccessController access) {
        hudControls = null;
        MinecraftClient client = MinecraftClient.getInstance();
        float alpha = VISIBILITY.value();
        if (displayed == null || alpha < 0.01F || !UiRuntime.settings().hud.music.enabled || access.proof().isEmpty()
                || client.options.hudHidden || client.getDebugHud().shouldShowDebugHud()
                || client.currentScreen instanceof OverlayMoveScreen) {
            return;
        }
        var window = client.getWindow();
        var bounds = bounds(client, access, window.getScaledWidth(), window.getScaledHeight());
        Bounds pill = new Bounds(bounds.x(), bounds.y() - Math.round((1 - alpha) * 7), bounds.width());
        Controls controls = MusicOverlayLayout.controls(pill, UiRuntime.settings().hud.music, !client.mouse.isCursorLocked());
        double mx = client.mouse.getScaledX(window);
        double my = client.mouse.getScaledY(window);
        if (current != null && alpha > 0.1F) {
            hudControls = controls;
        }
        int hover = hudControls != null && interactive(client.currentScreen, mx, my) ? hudControls.hit(mx, my) : -1;
        draw(context, displayed, pill, alpha, false, controls, hover);
    }

    public static MusicOverlayLayout.Bounds bounds(MinecraftClient client, SupabaseAccessController access,
                                                   int screenW, int screenH) {
        UiSettings.Hud hud = UiRuntime.settings().hud;
        int infoWidth = hud.music.centered && Boolean.TRUE.equals(hud.overlay.enabled)
                ? InfoOverlay.content(client, access).width() : 0;
        var info = infoWidth == 0 ? null : InfoOverlayLayout.resolve(hud.overlay, screenW, screenH, infoWidth, InfoOverlay.HEIGHT);
        return MusicOverlayLayout.resolve(hud.music, screenW, screenH, info, infoWidth);
    }

    public static void preview(DrawContext context, MusicOverlayLayout.Bounds bounds, float alpha, boolean selected) {
        draw(context, displayed == null ? PREVIEW : displayed, bounds, alpha, selected,
                MusicOverlayLayout.controls(bounds, UiRuntime.settings().hud.music, true), -1);
    }

    private static void draw(DrawContext context, Track song, Bounds pill, float alpha, boolean selected,
                             Controls controls, int hover) {
        int x = pill.x(), y = pill.y(), w = pill.width();
        UiSettings.Music music = UiRuntime.settings().hud.music;
        ThemeTokens t = ThemeTokens.current();
        int accent = Colors.mulAlpha(t.accent, alpha);
        int radius = HEIGHT / 2;
        Surfaces.elevation(context, t, GlassRenderer.Shadow.POPOVER, x, y, w, HEIGHT, 0.24F, 0.6F, alpha);
        GlassRenderer.panel(context, x, y, w, HEIGHT, radius, Colors.mulAlpha(Colors.withAlpha(t.shell, t.solid ? 255 : 214), alpha));
        GlassRenderer.ring(context, x, y, w, HEIGHT, radius, Colors.mulAlpha(selected ? t.focus : t.strokeDefault, alpha));
        Surfaces.topSheen(context, t, x + radius + 1, x + w - radius - 1, y, alpha);

        int left = x + 7;
        if (music.showCover) {
            if (uploaded != null && uploaded == song.cover()) {
                context.drawTexture(RenderPipelines.GUI_TEXTURED, COVER, x + 3, y + 3, 0, 0, 14, 14,
                        COVER_SIZE, COVER_SIZE, COVER_SIZE, COVER_SIZE, Colors.mulAlpha(0xFFFFFFFF, alpha));
            } else {
                GlassRenderer.panel(context, x + 3, y + 3, 14, 14, 7, Colors.mulAlpha(t.accent, alpha * 0.4F));
                GlassRenderer.ring(context, x + 6, y + 6, 8, 8, 4, accent);
                GlassRenderer.panel(context, x + 9, y + 9, 2, 2, 1, accent);
            }
            left = x + 21;
        }
        boolean progress = music.showProgress && song.duration() > 0;
        int center = y + HEIGHT / 2 - (progress ? 1 : 0);
        int right = x + w - 8;
        if (controls != null) {
            drawButtons(context, controls, song, hover, alpha);
            right = controls.x() - 3;
        }
        boolean equalizer = right - left >= 50;
        int eqX = equalizer ? right - 11 : right;
        float level = song == PREVIEW ? 1 : LEVEL.value();
        for (int i = 0; equalizer && i < 4; i++) {
            double phase = AnimClock.reduceMotion() ? 0 : AnimClock.animTime() * (0.007 + 0.001 * i);
            int h = 2 + Math.round(level * (float) (5 + 3 * Math.sin(phase + i * 2)));
            GlassRenderer.panel(context, eqX + 3 * i, center - h / 2, 2, h, 1, accent);
        }
        int room = eqX - (equalizer ? 6 : 0) - left;
        if (room > 0) {
            drawLabel(context, song, left, center, room, alpha, t, music.showArtist);
        }
        if (progress && w > 32) {
            int start = Math.max(x + 13, left);
            int end = x + w - 13;
            context.fill(start, y + 16, end, y + 17, Colors.mulAlpha(t.divider, alpha));
            int fill = (int) Math.round((end - start) * song.progress(WindowsMediaBridge.now()));
            if (fill > 0) {
                context.fill(start, y + 16, start + fill, y + 17, accent);
            }
        }
    }

    private static void drawLabel(DrawContext context, Track song, int x, int center, int room, float alpha,
                                  ThemeTokens t, boolean showArtist) {
        String artist = showArtist && !song.artist().isBlank() ? "  ·  " + song.artist() : "";
        Fonts.Kind font = Fonts.Kind.BODY;
        int titleW = Fonts.width(song.title(), font);
        int length = titleW + Fonts.width(artist, font);
        int primary = Colors.mulAlpha(t.textPrimary, alpha);
        int secondary = Colors.mulAlpha(t.textSecondary, alpha);
        if (length > room && AnimClock.reduceMotion()) {
            Fonts.drawCentered(context, Fonts.ellipsize(song.title() + artist, font, room), font, x, center - 6, 12, primary);
            return;
        }
        int span = length + 22;
        int offset = 0;
        if (length > room) {
            double elapsed = (AnimClock.animTime() - songStart) % (1400 + span * 45);
            offset = (int) Math.max(0, (elapsed - 1400) / 45);
        }
        context.enableScissor(x, center - 8, x + room, center + 8);
        try {
            for (int dx = -offset; dx < room; dx += span) {
                Fonts.drawCentered(context, song.title(), font, x + dx, center - 6, 12, primary);
                if (!artist.isEmpty()) {
                    Fonts.drawCentered(context, artist, font, x + dx + titleW, center - 6, 12, secondary);
                }
                if (length <= room) {
                    break;
                }
            }
        } finally {
            context.disableScissor();
        }
    }
}
