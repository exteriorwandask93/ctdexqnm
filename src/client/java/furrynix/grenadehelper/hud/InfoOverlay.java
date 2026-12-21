package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.auth.SupabaseAccessController;
import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.OverlayMoveScreen;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.widget.GhLogo;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.UiRuntime;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;

/**
 * Compact single-row info bar in the menu's glass style: brand chip, the player's Supabase nickname, FPS and ping.
 * Placement comes from {@link InfoOverlayLayout}; {@link OverlayMoveScreen} draws it itself while it is being dragged.
 */
public final class InfoOverlay {
    public static final int HEIGHT = 16;
    private static final int RADIUS = 8;
    private static final int PAD = 3;
    private static final int LOGO_W = 16;
    private static final int LOGO_H = 10;
    private static final int GAP = 6;
    private static final int LABEL_GAP = 3;
    private static final int MAX_NAME_W = 110;
    private static final int GOOD_PING_MS = 80;
    private static final int FAIR_PING_MS = 150;

    /** One frame of bar content with every segment already measured. */
    public record Content(String name, String fpsLabel, String fps, String pingLabel, String ping, int latencyMs,
                          int nameW, int fpsLabelW, int fpsW, int pingLabelW, int pingW) {
        public int width() {
            return PAD + LOGO_W + GAP + nameW + segmentWidth(fpsLabelW, fpsW) + segmentWidth(pingLabelW, pingW) + GAP + 1;
        }

        private static int segmentWidth(int labelW, int valueW) {
            return GAP + 1 + GAP + labelW + LABEL_GAP + valueW;
        }
    }

    private InfoOverlay() {
    }

    /** HUD-layer entry point: draws the bar at its saved place unless it is off, hidden with the HUD or being moved. */
    public static void renderHud(DrawContext context, SupabaseAccessController access) {
        MinecraftClient client = MinecraftClient.getInstance();
        UiSettings.InfoOverlay settings = UiRuntime.settings().hud.overlay;
        if (!Boolean.TRUE.equals(settings.enabled) || access.proof().isEmpty() || client.options.hudHidden
                || client.getDebugHud().shouldShowDebugHud() || client.currentScreen instanceof OverlayMoveScreen) {
            return;
        }
        Content content = content(client, access);
        InfoOverlayLayout.Position at = InfoOverlayLayout.resolve(settings, client.getWindow().getScaledWidth(),
                client.getWindow().getScaledHeight(), content.width(), HEIGHT);
        draw(context, content, at.x(), at.y(), 1F, false);
    }

    public static Content content(MinecraftClient client, SupabaseAccessController access) {
        String name = Fonts.ellipsize(displayName(client, access), Fonts.Kind.BODY, MAX_NAME_W);
        int latency = latency(client);
        String fpsLabel = Tr.t("fc.hud.overlay.fps");
        String pingLabel = Tr.t("fc.hud.overlay.ping");
        String fps = String.valueOf(Math.min(client.getCurrentFps(), 9999));
        String ping = Tr.t("fc.hud.overlay.ms", InfoOverlayLayout.pingValue(latency >= 0, latency));
        // Values reserve room for three digits so the bar does not twitch as the numbers change.
        int fpsW = Math.max(Fonts.width("000", Fonts.Kind.MONO), Fonts.width(fps, Fonts.Kind.MONO));
        int pingW = Math.max(Fonts.width(Tr.t("fc.hud.overlay.ms", "000"), Fonts.Kind.MONO), Fonts.width(ping, Fonts.Kind.MONO));
        return new Content(name, fpsLabel, fps, pingLabel, ping, latency, Fonts.width(name, Fonts.Kind.BODY),
                Fonts.width(fpsLabel, Fonts.Kind.BADGE), fpsW, Fonts.width(pingLabel, Fonts.Kind.BADGE), pingW);
    }

    /** Supabase nickname when the server sent one, otherwise the Minecraft username. */
    static String displayName(MinecraftClient client, SupabaseAccessController access) {
        String fallback = client.getSession() == null ? "" : client.getSession().getUsername();
        return access.nickname().orElse(fallback == null ? "" : fallback);
    }

    /** Tab-list latency of the local player on a remote server; -1 in singleplayer or when unknown. */
    private static int latency(MinecraftClient client) {
        if (client.player == null || client.getNetworkHandler() == null || client.isInSingleplayer()) {
            return -1;
        }
        PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
        return entry == null ? -1 : entry.getLatency();
    }

    public static void draw(DrawContext context, Content content, int x, int y, float alpha, boolean highlighted) {
        ThemeTokens t = ThemeTokens.current();
        int w = content.width();
        int radius = Math.min(RADIUS, Math.max(2, t.cardRadius));
        furrynix.grenadehelper.ui.core.Surfaces.elevation(context, t, GlassRenderer.Shadow.POPOVER, x, y, w, HEIGHT, 0.24F, 0.6F, alpha);
        GlassRenderer.panel(context, x, y, w, HEIGHT, radius, Colors.mulAlpha(Colors.withAlpha(t.shell, 214), alpha));
        GlassRenderer.ring(context, x, y, w, HEIGHT, radius, Colors.mulAlpha(t.strokeDefault, alpha));
        furrynix.grenadehelper.ui.core.Surfaces.topSheen(context, t, x + radius + 1, x + w - radius - 1, y, alpha);
        if (highlighted) {
            GlassRenderer.ring(context, x, y, w, HEIGHT, radius, Colors.mulAlpha(t.focus, alpha));
        }

        int cx = x + PAD;
        int logoY = y + (HEIGHT - LOGO_H) / 2;
        if (t.gradient) {
            furrynix.grenadehelper.ui.core.Gradients.panel(context, cx, logoY, LOGO_W, LOGO_H, 5, t.accentGradient().mulAlpha(alpha));
        } else {
            GlassRenderer.panel(context, cx, logoY, LOGO_W, LOGO_H, 5, Colors.mulAlpha(t.accent, alpha));
        }
        GhLogo.monogram(context, cx, logoY, LOGO_W, LOGO_H, Colors.mulAlpha(t.onAccent, alpha));
        cx += LOGO_W + GAP;

        Fonts.drawCentered(context, content.name(), Fonts.Kind.BODY, cx, y, HEIGHT, Colors.mulAlpha(t.textPrimary, alpha));
        cx += content.nameW();

        cx = segment(context, t, cx, y, content.fpsLabel(), content.fpsLabelW(), content.fps(), content.fpsW(), t.textPrimary, alpha);
        segment(context, t, cx, y, content.pingLabel(), content.pingLabelW(), content.ping(), content.pingW(),
                pingColor(t, content.latencyMs()), alpha);
    }

    private static int segment(DrawContext context, ThemeTokens t, int cx, int y, String label, int labelW, String value,
                               int valueW, int valueColor, float alpha) {
        cx += GAP;
        GlassRenderer.vDivider(context, cx, y + 4, y + HEIGHT - 4, Colors.mulAlpha(Colors.withAlpha(t.divider, 41), alpha));
        cx += 1 + GAP;
        Fonts.drawCentered(context, label, Fonts.Kind.BADGE, cx, y, HEIGHT, Colors.mulAlpha(t.accentText, alpha));
        cx += labelW + LABEL_GAP;
        // Right-aligned inside the reserved slot so digits stay put.
        Fonts.drawCentered(context, value, Fonts.Kind.MONO, cx + valueW - Fonts.width(value, Fonts.Kind.MONO), y, HEIGHT,
                Colors.mulAlpha(valueColor, alpha));
        return cx + valueW;
    }

    private static int pingColor(ThemeTokens t, int latencyMs) {
        if (latencyMs <= 0) {
            return t.textTertiary;
        }
        return latencyMs < GOOD_PING_MS ? t.success : latencyMs < FAIR_PING_MS ? t.warning : t.danger;
    }
}
