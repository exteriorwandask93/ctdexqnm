package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.ui.core.Surfaces;
import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.auth.AccessRequestState;
import furrynix.grenadehelper.auth.AccessSnapshot;
import furrynix.grenadehelper.auth.AccessState;
import furrynix.grenadehelper.auth.SupabaseAccessController;
import furrynix.grenadehelper.auth.UpdateInfo;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.BorderBeam;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GhScreen;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.Tween;
import furrynix.grenadehelper.ui.widget.GhButton;
import furrynix.grenadehelper.ui.widget.GhIconButton;
import furrynix.grenadehelper.ui.widget.GhLogo;
import furrynix.grenadehelper.ui.widget.GhToastHost;
import net.minecraft.client.gui.Click;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.util.List;

/**
 * Access gate (§3.6): one visual per {@link AccessState}, keyboard handling, auto-open 600 ms after CHECKING → GRANTED.
 * A denied device gets a primary "Request access" action with its own idle, sending, error and pending visuals;
 * Copy ID next to the device code stays as the manual fallback in every state.
 */
public final class AccessGateScreen extends GhScreen {
    private static final int CARD_W = 360;
    private static final int MIN_CARD_H = 212;
    private static final int PAD = 16;
    private static final long AUTO_OPEN_MS = 600L;

    private final SupabaseAccessController access;
    private final UpdateDownload updateDownload;
    private final GhButton retry;
    private final GhButton folder;
    private final GhButton copy;
    private final GhButton primary;
    private final GhIconButton closeButton;
    private int cardX;
    private int cardY;
    private int cardH = MIN_CARD_H;
    private AccessState lastState;
    private AccessRequestState lastRequest;
    private final Tween stateAnim = new Tween(1F);
    private final BorderBeam beam = new BorderBeam();
    private UpdateInfo lastUpdate;
    private long autoOpenAt = -1L;

    public AccessGateScreen(SupabaseAccessController access) {
        super(Text.literal(Tr.t("fc.ui.gate.title")));
        this.access = access;
        this.updateDownload = new UpdateDownload(access);
        this.lastState = access.snapshot().state();
        this.lastRequest = access.snapshot().accessRequest();
        retry = root.add(GhButton.of("fc.ui.common.retry", GhButton.Variant.SECONDARY, () -> access.requestRefresh(true))
                .enabledWhen(() -> !access.snapshot().requestInFlight(), () -> null));
        folder = root.add(GhButton.of("fc.ui.gate.open_folder", GhButton.Variant.SECONDARY, this::openFolder).icon(Icons.FOLDER));
        copy = root.add(GhButton.of("fc.ui.gate.copy_id", GhButton.Variant.SECONDARY, this::copyId).icon(Icons.COPY));
        primary = root.add(new GhButton(this::primaryLabel, GhButton.Variant.PRIMARY, this::runPrimary)
                .enabledWhen(() -> !submitting(access.snapshot())
                        && (access.snapshot().state() != AccessState.ERROR || !access.snapshot().requestInFlight()), () -> null));
        closeButton = root.add(new GhIconButton(Icons.CLOSE, "fc.ui.common.close", GhButton.Variant.GHOST, this::close));
    }

    private void openFolder() {
        Util.getOperatingSystem().open(access.snapshot().configDirectory().toFile());
    }

    private void copyId() {
        if (client != null) {
            client.keyboard.setClipboard("uuid: " + FurrynixClient.playerIdentity(client)
                    + "\ndevice_hash: " + access.snapshot().deviceHash());
            toasts.show(Tr.t("fc.ui.common.copied"), GhToastHost.Kind.SUCCESS);
        }
    }

    private void openMenu() {
        if (client != null && access.proof().isPresent()) {
            client.setScreen(new ClientConfigScreen());
        }
    }

    private boolean canDownloadUpdate() {
        return access.update().map(UpdateInfo::hasDownload).orElse(false);
    }

    private static boolean submitting(AccessSnapshot snapshot) {
        return snapshot.state() == AccessState.DENIED && snapshot.accessRequest() == AccessRequestState.SUBMITTING;
    }

    private String username() {
        return client == null || client.getSession() == null ? null : client.getSession().getUsername();
    }

    private void requestAccess() {
        access.requestAccess(username());
    }

    private static String stateKey(AccessSnapshot snapshot) {
        return "fc.ui.gate." + snapshot.state().name().toLowerCase(java.util.Locale.ROOT);
    }

    private static String title(AccessSnapshot snapshot) {
        return Tr.t(stateKey(snapshot) + "_title");
    }

    private static String message(AccessSnapshot snapshot) {
        return switch (snapshot.state()) {
            case DENIED -> Tr.t(switch (snapshot.accessRequest()) {
                case IDLE -> "fc.ui.gate.denied_message";
                case SUBMITTING -> "fc.ui.gate.request_sending_message";
                case NETWORK_ERROR -> "fc.ui.gate.request_network_error";
                case RATE_LIMITED -> "fc.ui.gate.request_rate_limited";
                case UNAVAILABLE -> "fc.ui.gate.request_unavailable";
            });
            default -> Tr.t(stateKey(snapshot) + "_message");
        };
    }

    private String primaryLabel() {
        AccessSnapshot snapshot = access.snapshot();
        return switch (snapshot.state()) {
            case GRANTED, GRACE -> Tr.t("fc.ui.gate.open_menu");
            case DENIED -> Tr.t(switch (snapshot.accessRequest()) {
                case IDLE, RATE_LIMITED -> "fc.ui.gate.request_access";
                case SUBMITTING -> "fc.ui.gate.request_sending";
                case NETWORK_ERROR -> "fc.ui.gate.request_retry";
                case UNAVAILABLE -> "fc.ui.gate.copy_id";
            });
            case PENDING -> Tr.t("fc.ui.gate.check_status");
            case REVOKED -> Tr.t("fc.ui.gate.copy_id");
            case UPDATE_REQUIRED -> Tr.t(canDownloadUpdate() ? "fc.ui.gate.download_update" : "fc.ui.gate.copy_id");
            case ERROR -> Tr.t("fc.ui.common.retry");
            case UNCONFIGURED -> Tr.t("fc.ui.gate.open_folder");
            case CHECKING -> Tr.t("fc.ui.common.close").replace(" (Esc)", "");
        };
    }

    private void runPrimary() {
        AccessSnapshot snapshot = access.snapshot();
        switch (snapshot.state()) {
            case GRANTED, GRACE -> openMenu();
            case DENIED -> {
                if (snapshot.accessRequest() == AccessRequestState.UNAVAILABLE) {
                    copyId();
                } else {
                    requestAccess();
                }
            }
            case PENDING -> access.requestRefresh(true);
            case REVOKED -> copyId();
            case UPDATE_REQUIRED -> {
                if (canDownloadUpdate()) {
                    updateDownload.open(toasts);
                } else {
                    copyId();
                }
            }
            case ERROR -> access.requestRefresh(true);
            case UNCONFIGURED -> openFolder();
            case CHECKING -> close();
        }
    }

    /** Wrapped changelog shown under the update banner, capped at two lines. */
    private List<String> changelogLines(int width) {
        String changelog = access.update().map(UpdateInfo::changelog).orElse(null);
        if (access.snapshot().state() != AccessState.UPDATE_REQUIRED || changelog == null) {
            return List.of();
        }
        List<String> lines = wrap(changelog, Fonts.Kind.CAPTION, width);
        if (lines.size() <= 2) {
            return lines;
        }
        return List.of(lines.get(0), Fonts.ellipsize(lines.get(1) + " " + lines.get(2), Fonts.Kind.CAPTION, width));
    }

    @Override
    protected void layoutScreen() {
        AccessSnapshot snapshot = access.snapshot();
        int w = Math.min(CARD_W, width - 16);
        List<String> lines = wrap(message(snapshot), Fonts.Kind.CAPTION, w - PAD * 2);
        int messageLines = Math.min(3, Math.max(1, lines.size()));
        int extra = (messageLines - 1) * Fonts.Kind.CAPTION.lineHeight
                + (snapshot.state() == AccessState.UNCONFIGURED ? 12 : 0)
                + (snapshot.state() == AccessState.GRACE || snapshot.state() == AccessState.PENDING ? 22 : 0)
                + (snapshot.state() == AccessState.UPDATE_REQUIRED ? 22 : 0)
                + changelogLines(w - PAD * 2).size() * Fonts.Kind.CAPTION.lineHeight;
        cardH = Math.min(height - 8, MIN_CARD_H + extra);
        cardX = (width - w) / 2;
        cardY = (height - cardH) / 2;
        root.setBounds(cardX, cardY, w, cardH);
        closeButton.setBounds(cardX + w - 8 - 20, cardY + 6, 20, 20);
        int codeY = cardY + 32 + 12 + 16 + 8 + 12;
        copy.setBounds(cardX + w - PAD - copy.preferredWidth(), codeY, copy.preferredWidth(), 20);
        int by = cardY + cardH - PAD - 20;
        retry.setVisible(snapshot.state() != AccessState.ERROR && snapshot.state() != AccessState.PENDING);
        folder.setVisible(snapshot.state() != AccessState.UNCONFIGURED);
        retry.setBounds(cardX + PAD, by, retry.preferredWidth(), 20);
        int folderX = cardX + PAD + (retry.visible() ? retry.preferredWidth() + 6 : 0);
        int pw = Math.max(96, primary.preferredWidth());
        int primaryX = cardX + w - PAD - pw;
        folder.setBounds(folderX, by, Math.min(folder.preferredWidth(), primaryX - folderX - 6), 20);
        primary.setBounds(primaryX, by, pw, 20);
    }

    @Override
    public void tick() {
        AccessState state = access.snapshot().state();
        AccessRequestState request = access.snapshot().accessRequest();
        UpdateInfo update = access.update().orElse(null);
        if (state != lastState || update != lastUpdate || request != lastRequest) {
            if (lastState == AccessState.CHECKING && state == AccessState.GRANTED) {
                autoOpenAt = AnimClock.now() + AUTO_OPEN_MS;
            }
            if (state != lastState) {
                stateAnim.restart(0F, 1F, 240F, Easing.OUT_CUBIC);
            }
            primary.setBusy(submitting(access.snapshot()));
            lastRequest = request;
            lastState = state;
            lastUpdate = update;
            layoutScreen();
        }
        updateDownload.tick(toasts);
        if (autoOpenAt >= 0 && AnimClock.now() >= autoOpenAt) {
            autoOpenAt = -1L;
            openMenu();
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        autoOpenAt = -1L;
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        autoOpenAt = -1L;
        if (input.isEnter() && (focused() == null || focused() == primary)) {
            if (access.snapshot().state() != AccessState.CHECKING && !submitting(access.snapshot())) {
                runPrimary();
            }
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    protected void renderScreen(GhRender r) {
        ThemeTokens t = r.theme();
        AccessSnapshot snapshot = access.snapshot();
        AccessState state = snapshot.state();
        int w = root.w();
        int x = cardX;
        int y = cardY;
        toasts.setAnchor(x + w - 8, y + cardH + 8);
        primary.variant(state == AccessState.CHECKING ? GhButton.Variant.SECONDARY : GhButton.Variant.PRIMARY);

        Surfaces.elevation(r.ctx(), t, GlassRenderer.Shadow.MODAL, x, y, w, cardH, 0.45F, 1F, r.alpha());
        // The same frame as the menu window: flat fill, hairline border and the beam travelling around it.
        int radius = t.shellRadius + 4;
        GlassRenderer.panel(r.ctx(), x, y, w, cardH, radius, r.c(t.shell));
        GlassRenderer.noise(r.ctx(), x, y, w, cardH, Math.round(t.frostAlpha * r.alpha()));
        GlassRenderer.border(r.ctx(), x, y, w, cardH, radius, Math.max(1, t.borderWidth), r.c(t.strokeHover));
        beam.advance(r.dtMs());
        beam.render(r.ctx(), x, y, w, cardH, radius, t.beam, r.alpha());

        GhLogo.draw(r, x + 12, y + 8, 16);
        Fonts.drawCentered(r.ctx(), Tr.t("fc.ui.gate.title"), Fonts.Kind.BODY, x + 34, y, 32, r.c(t.textSecondary));
        GlassRenderer.hDivider(r.ctx(), x + 1, x + w - 1, y + 32, r.c(t.divider));
        Surfaces.dropShade(r.ctx(), x + 1, x + w - 1, y + 33, 5, r.alpha());

        AccessRequestState request = snapshot.accessRequest();
        boolean sending = submitting(snapshot);
        boolean requestFailed = state == AccessState.DENIED
                && (request == AccessRequestState.NETWORK_ERROR || request == AccessRequestState.UNAVAILABLE);
        int stateColor = switch (state) {
            case GRANTED -> t.success;
            case GRACE, UNCONFIGURED, UPDATE_REQUIRED -> t.warning;
            case DENIED -> requestFailed ? t.danger : request == AccessRequestState.RATE_LIMITED ? t.warning : t.accentText;
            case REVOKED, ERROR -> t.danger;
            case CHECKING, PENDING -> t.accentText;
        };
        // Headline and icon ease in whenever the state changes.
        float reveal = stateAnim.value();
        int slide = Math.round(4F * (1F - reveal));
        int ty = y + 32 + 12;
        int iconY = ty + 2;
        if (state == AccessState.CHECKING || sending) {
            Icons.spinner(r.ctx(), x + PAD, iconY, 12, r.c(t.accent));
        } else {
            Icons icon = switch (state) {
                case GRANTED -> Icons.CHECK;
                case GRACE, UNCONFIGURED -> Icons.WARNING;
                case UPDATE_REQUIRED -> Icons.DOWNLOAD;
                case PENDING -> Icons.INFO;
                case DENIED -> requestFailed ? Icons.ERROR : request == AccessRequestState.RATE_LIMITED ? Icons.WARNING : Icons.INFO;
                default -> Icons.ERROR;
            };
            if (state == AccessState.PENDING && !AnimClock.reduceMotion()) {
                // Slow breathing halo: the request is alive and being re-checked.
                float pulse = 0.5F + 0.5F * (float) Math.sin(AnimClock.now() / 520.0);
                GlassRenderer.glow(r.ctx(), x + PAD, iconY, 12, 12, r.c(Colors.mulAlpha(t.accentGlow, 0.35F + 0.65F * pulse)));
            }
            icon.draw(r.ctx(), x + PAD - slide, iconY, 12, Colors.mulAlpha(r.c(stateColor), reveal));
        }
        Fonts.drawCentered(r.ctx(), Fonts.ellipsize(title(snapshot), Fonts.Kind.TITLE, w - PAD * 2 - 18), Fonts.Kind.TITLE,
                x + PAD + 18 + slide, ty, 16, Colors.mulAlpha(r.c(t.textPrimary), reveal));

        int labelY = ty + 16 + 8;
        Fonts.drawCentered(r.ctx(), Tr.t("fc.ui.gate.device_code"), Fonts.Kind.HEADER, x + PAD, labelY, 12, r.c(t.textTertiary));
        int codeY = labelY + 12;
        int codeW = copy.x() - 6 - (x + PAD);
        GlassRenderer.panel(r.ctx(), x + PAD, codeY, codeW, 20, 6, r.c(t.fieldBg));
        GlassRenderer.ring(r.ctx(), x + PAD, codeY, codeW, 20, 6, r.c(t.strokeDefault));
        Fonts.drawCentered(r.ctx(), Fonts.ellipsize(snapshot.deviceCode(), Fonts.Kind.MONO, codeW - 12), Fonts.Kind.MONO,
                x + PAD + 6, codeY, 20, r.c(t.textPrimary));

        int my = codeY + 20 + 8;
        if (state == AccessState.GRACE) {
            GlassRenderer.panel(r.ctx(), x + PAD, my, w - PAD * 2, 18, 6, r.c(Colors.pct(t.warning, 14)));
            Fonts.drawCentered(r.ctx(), Fonts.ellipsize(Tr.t("fc.ui.gate.grace_banner"), Fonts.Kind.CAPTION, w - PAD * 2 - 12),
                    Fonts.Kind.CAPTION, x + PAD + 6, my, 18, r.c(t.warning));
            my += 22;
        }
        if (state == AccessState.PENDING) {
            GlassRenderer.panel(r.ctx(), x + PAD, my, w - PAD * 2, 18, 6, r.c(t.accentSoft));
            GlassRenderer.ring(r.ctx(), x + PAD, my, w - PAD * 2, 18, 6, r.c(Colors.mulAlpha(t.accentStroke, 0.5F)));
            Fonts.drawCentered(r.ctx(), Fonts.ellipsize(Tr.t("fc.ui.gate.pending_banner"), Fonts.Kind.CAPTION, w - PAD * 2 - 12),
                    Fonts.Kind.CAPTION, x + PAD + 6, my, 18, r.c(t.accentText));
            my += 22;
        }
        if (state == AccessState.UPDATE_REQUIRED) {
            UpdateInfo update = access.update().orElse(null);
            String required = update == null || update.minSupportedVersion() == null
                    ? Tr.t("fc.ui.common.none") : update.minSupportedVersion();
            String versions = Tr.t("fc.ui.gate.update_versions", access.clientVersion(), required);
            GlassRenderer.panel(r.ctx(), x + PAD, my, w - PAD * 2, 18, 6, r.c(Colors.pct(t.warning, 14)));
            Fonts.drawCentered(r.ctx(), Fonts.ellipsize(versions, Fonts.Kind.CAPTION, w - PAD * 2 - 12),
                    Fonts.Kind.CAPTION, x + PAD + 6, my, 18, r.c(t.warning));
            my += 22;
        }
        List<String> lines = wrap(message(snapshot), Fonts.Kind.CAPTION, w - PAD * 2);
        int messageColor = switch (state) {
            case GRANTED -> t.success;
            case GRACE, UPDATE_REQUIRED -> t.warning;
            case DENIED -> requestFailed ? t.dangerText : request == AccessRequestState.RATE_LIMITED ? t.warning : t.textSecondary;
            case REVOKED, ERROR -> t.dangerText;
            default -> t.textSecondary;
        };
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            String line = i == 2 && lines.size() > 3 ? Fonts.ellipsize(lines.get(i) + " " + lines.get(3), Fonts.Kind.CAPTION, w - PAD * 2) : lines.get(i);
            Fonts.drawCentered(r.ctx(), line, Fonts.Kind.CAPTION, x + PAD, my, Fonts.Kind.CAPTION.lineHeight, r.c(messageColor));
            my += Fonts.Kind.CAPTION.lineHeight;
        }
        for (String line : changelogLines(w - PAD * 2)) {
            Fonts.drawCentered(r.ctx(), line, Fonts.Kind.CAPTION, x + PAD, my, Fonts.Kind.CAPTION.lineHeight, r.c(t.textTertiary));
            my += Fonts.Kind.CAPTION.lineHeight;
        }
        if (state == AccessState.UNCONFIGURED) {
            String path = snapshot.settingsPath().toString();
            String shown = Fonts.middleEllipsize(path, Fonts.Kind.MONO, w - PAD * 2);
            if (!shown.equals(path) && r.over(x + PAD, my + 1, w - PAD * 2, 11)) {
                r.screen().requestTooltip(this, path);
            }
            Fonts.drawCentered(r.ctx(), shown, Fonts.Kind.MONO, x + PAD, my + 1, 11, r.c(t.textTertiary));
        }
        if (state == AccessState.CHECKING || sending) {
            int barY = primary.y() - 8;
            int barW = w - PAD * 2;
            r.ctx().fill(x + PAD, barY, x + PAD + barW, barY + 2, r.c(t.ghostHover));
            float phase = (AnimClock.now() % 1200L) / 1200F;
            int segW = Math.round(barW * 0.4F);
            int sx = x + PAD + Math.round((barW + segW) * phase) - segW;
            int s0 = Math.max(x + PAD, sx);
            int s1 = Math.min(x + PAD + barW, sx + segW);
            if (s1 > s0) {
                r.ctx().fill(s0, barY, s1, barY + 2, r.c(t.accent));
            }
        }
        root.render(r);
    }

    @Override
    protected boolean handleShortcut(KeyInput input) {
        return false;
    }

}
