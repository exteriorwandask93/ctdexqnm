package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.auth.AccessState;
import furrynix.grenadehelper.auth.SupabaseAccessController;
import furrynix.grenadehelper.auth.UpdateInfo;
import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.hud.MusicOverlay;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.BorderBeam;
import furrynix.grenadehelper.ui.core.Breakpoints;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GhScreen;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Gradients;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.MenuParticles;
import furrynix.grenadehelper.ui.core.PanelBackdrop;
import furrynix.grenadehelper.ui.core.Surfaces;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.Tween;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.module.ClientModules;
import furrynix.grenadehelper.ui.screen.client.ModulesView;
import furrynix.grenadehelper.ui.screen.tab.MenuTab;
import furrynix.grenadehelper.ui.widget.GhButton;
import furrynix.grenadehelper.ui.widget.GhIconButton;
import furrynix.grenadehelper.ui.widget.GhIconToggle;
import furrynix.grenadehelper.ui.widget.GhKeyHint;
import furrynix.grenadehelper.ui.widget.GhLogo;
import furrynix.grenadehelper.ui.widget.GhModuleCard;
import furrynix.grenadehelper.ui.widget.GhTextField;
import furrynix.grenadehelper.ui.widget.GhToastHost;
import furrynix.grenadehelper.ui.widget.GhUpdateButton;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ClientConfigScreen extends GhScreen {
    /** Sidebar and Ctrl+digit order; the views slide in the direction of travel through it. */
    private static final UiSettings.Section[] ORDER = {
            UiSettings.Section.ALL, UiSettings.Section.VISUALS, UiSettings.Section.HUD, UiSettings.Section.INTERFACE,
            UiSettings.Section.FAVORITES};
    private static final MenuSessionState SESSION = new MenuSessionState();
    private static final int NAV_COUNT = 4;
    private static final int GAP = 6;
    private static final int RAIL_W = 34;
    private static final int STRIP_H = 20;
    private static final int BANNER_H = 24;

    private final SupabaseAccessController access;
    private final String version;
    private final ModulesView modules;
    private final List<NavItem> navItems = new ArrayList<>();
    private final ProfileCard profile;
    private final GhIconToggle collapseButton;
    private final GhTextField searchField;
    private final GhIconToggle favoritesButton;
    private final LanguageSwitch languageSwitch;
    private final ModeSwitch modeSwitch;
    private final GhIconToggle compactButton;
    private final GhIconButton closeButton;
    private final GhButton editHud;
    private final UpdateBanner updateBanner;
    private final GhUpdateButton updateButton;
    private final UpdateDownload updateDownload;
    private final BorderBeam beam = new BorderBeam();
    private UpdateInfo layoutUpdate;

    private UiSettings.Section section;
    private UiSettings.Section beforeFavorites = UiSettings.Section.ALL;
    private boolean switched;
    private final Tween switchAnim = new Tween(1F);
    private final Tween sidebarAnim;
    private final Tween navIndicator = new Tween(-1F);
    /** +1 when the new view sits below the previous one in the sidebar, -1 above; content slides the same way. */
    private int direction = 1;

    // Geometry of the current layout, in GUI px.
    private int inset;
    private int sideX;
    private int sideY;
    private int sideW;
    private int sideH;
    private int colX;
    private int colW;
    private int barH;
    private int stripY;
    private int contentY;
    private int contentBottom;
    private int titleX;
    private int titleW;
    private int groupLabelY;
    private String search = "";

    public ClientConfigScreen() {
        this(null);
    }

    /**
     * {@code carried} is the menu this one replaces in place (the language switch rebuilds every widget so each text
     * is read again): its selection, filters and search carry over and the open animation is skipped.
     */
    private ClientConfigScreen(ClientConfigScreen carried) {
        super(Text.literal("Furrynix Client"));
        this.access = FurrynixClient.access();
        this.version = FabricLoader.getInstance().getModContainer(FurrynixClient.MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("");
        if (carried != null) {
            carried.saveSession();
            skipOpenAnimation();
        }
        search = SESSION.search;
        beforeFavorites = SESSION.beforeFavorites;
        UiSettings.Theme theme = UiRuntime.settings().theme;
        sidebarAnim = new Tween(Boolean.TRUE.equals(theme.sidebarCollapsed) ? 0F : 1F);

        collapseButton = root.add(new GhIconToggle(() -> Icons.SIDEBAR, () -> false,
                () -> Tr.t(sidebarCollapsed() ? "fc.ui.bar.sidebar_expand" : "fc.ui.bar.sidebar_collapse"), this::toggleSidebar));
        searchField = root.add(new GhTextField()
                .maxLength(48)
                .leadingIcon(Icons.SEARCH)
                .placeholder(() -> Tr.t("fc.ui.bar.search"))
                .onChange(this::setSearch)
                .onSubmit(value -> jumpToMatches()));
        searchField.setText(search);
        favoritesButton = root.add(new GhIconToggle(() -> favoritesActive() ? Icons.STAR_FILLED : Icons.STAR, this::favoritesActive,
                () -> Tr.t(favoritesActive() ? "fc.ui.bar.favorites_off" : "fc.ui.bar.favorites"), this::toggleFavorites));
        languageSwitch = root.add(new LanguageSwitch());
        modeSwitch = root.add(new ModeSwitch());
        compactButton = root.add(new GhIconToggle(() -> compactCards() ? Icons.EXPAND : Icons.COLLAPSE, this::compactCards,
                () -> Tr.t(compactCards() ? "fc.ui.bar.expand" : "fc.ui.bar.compact"), this::toggleCompactCards));
        closeButton = root.add(new GhIconButton(Icons.CLOSE, "fc.ui.common.close", GhButton.Variant.GHOST, this::close));

        editHud = root.add(GhButton.of("fc.ui.hud.editor", GhButton.Variant.GHOST, () -> {
            if (client != null) {
                client.setScreen(new OverlayMoveScreen(this));
            }
        }).icon(Icons.HUD));
        updateDownload = new UpdateDownload(access);
        updateButton = root.add(new GhUpdateButton(() -> Tr.t("fc.ui.update.badge", softUpdate().map(UpdateInfo::targetVersion).orElse("")),
                () -> updateDownload.open(toasts)));
        updateButton.setVisible(false);

        modules = new ModulesView(this);
        modules.setQuery(search);
        updateBanner = root.add(new UpdateBanner());
        updateBanner.setVisible(false);

        for (int i = 0; i < NAV_COUNT; i++) {
            navItems.add(root.add(new NavItem(ORDER[i], i)));
        }
        profile = root.add(new ProfileCard());

        section = SESSION.restoreSection(theme.lastSection);
        modules.show(section);
        root.add(modules);
    }

    // ---- state shared with views ---------------------------------------------------------------------

    @Override
    protected void init() {
        if (shell != null) {
            saveSession();
        }
        super.init();
        modules.restoreScroll(SESSION.offset(section));
    }

    private void saveSession() {
        if (shell == null) {
            return;
        }
        SESSION.section = section;
        SESSION.beforeFavorites = beforeFavorites;
        SESSION.saveOffset(section, modules.scrollOffset());
        SESSION.search = search;
    }

    @Override
    public void close() {
        saveSession();
        super.close();
    }

    @Override
    public void removed() {
        saveSession();
        super.removed();
    }

    public boolean outsideMenu(double x, double y) {
        return shell != null && !root.contains(x, y) && !topBlocks((int) x, (int) y, -1);
    }

    public net.minecraft.client.MinecraftClient client() {
        return client;
    }

    private void setSearch(String value) {
        String next = value == null ? "" : value;
        if (!next.equals(search)) {
            SESSION.changeSearch(next);
            search = next;
        }
        if (!searchField.text().equals(search)) {
            searchField.setText(search);
        }
        modules.setQuery(search);
    }

    public void toast(String message, GhToastHost.Kind kind) {
        toasts.show(message, kind);
    }

    private static int orderOf(UiSettings.Section target) {
        for (int i = 0; i < ORDER.length; i++) {
            if (ORDER[i] == target) {
                return i;
            }
        }
        return 0;
    }

    private void open(UiSettings.Section next) {
        if (!acceptsInput() || next == null || next == section) {
            return;
        }
        saveSession();
        direction = orderOf(next) > orderOf(section) ? 1 : -1;
        if (next == UiSettings.Section.FAVORITES) {
            beforeFavorites = section;
        }
        section = next;
        switched = true;
        modules.show(next);
        layoutViews();
        modules.restoreScroll(SESSION.offset(next));
        switchAnim.restart(0F, 1F, 280F, Easing.LINEAR);
        if (next != UiSettings.Section.FAVORITES) {
            UiRuntime.settings().theme.lastSection = next;
            markDirty();
        }
    }

    private static void markDirty() {
        if (UiRuntime.store() != null) {
            UiRuntime.store().markDirty();
        }
    }

    // ---- command bar actions -------------------------------------------------------------------------

    private boolean sidebarForced() {
        return shell != null && shell.iconRail();
    }

    private boolean sidebarCollapsed() {
        return sidebarForced() || Boolean.TRUE.equals(UiRuntime.settings().theme.sidebarCollapsed);
    }

    private void toggleSidebar() {
        UiSettings.Theme theme = UiRuntime.settings().theme;
        theme.sidebarCollapsed = !Boolean.TRUE.equals(theme.sidebarCollapsed);
        markDirty();
    }

    private boolean compactCards() {
        return Boolean.TRUE.equals(UiRuntime.settings().theme.compactCards);
    }

    private void toggleCompactCards() {
        UiSettings.Theme theme = UiRuntime.settings().theme;
        theme.compactCards = !compactCards();
        GhModuleCard.resetCompactUnfolds();
        markDirty();
    }

    private boolean favoritesActive() {
        return section == UiSettings.Section.FAVORITES;
    }

    private void toggleFavorites() {
        if (favoritesActive()) {
            open(beforeFavorites == UiSettings.Section.FAVORITES ? UiSettings.Section.ALL : beforeFavorites);
        } else {
            open(UiSettings.Section.FAVORITES);
        }
    }

    private void switchLanguage() {
        UiSettings.Theme theme = UiRuntime.settings().theme;
        theme.language = Tr.language() == UiSettings.Language.RU ? UiSettings.Language.EN : UiSettings.Language.RU;
        markDirty();
        Fonts.clearCache();
        if (client != null) {
            client.setScreen(new ClientConfigScreen(this));
        }
    }

    private void switchBaseMode(UiSettings.BaseMode mode) {
        UiSettings.Theme theme = UiRuntime.settings().theme;
        if (theme.baseMode != mode) {
            theme.baseMode = mode;
            markDirty();
        }
    }

    private void jumpToMatches() {
        if (search.isBlank()) {
            return;
        }
        if (modules.shownCount() == 0 && !modules.search(search).isEmpty()) {
            open(UiSettings.Section.ALL);
        }
    }

    private void focusSearch() {
        searchField.requestFocus();
        searchField.selectAll();
    }

    // ---- layout ------------------------------------------------------------------------------------

    @Override
    protected void layoutScreen() {
        Breakpoints.ShellLayout s = shell;
        root.setBounds(s.x(), s.y(), s.w(), s.h());
        inset = s.radius() == 0 || s.dense() ? 4 : GAP;
        boolean forced = sidebarForced();
        float open = forced ? 0F : sidebarAnim.value();
        int fullW = s.size() == Breakpoints.Size.L ? 148 : 132;
        sideW = Math.round(RAIL_W + (fullW - RAIL_W) * open);
        sideX = s.x() + inset;
        sideY = s.y() + inset;
        sideH = s.h() - inset * 2;
        colX = sideX + sideW + inset;
        colW = s.x() + s.w() - inset - colX;
        barH = s.dense() ? 24 : 26;
        stripY = sideY + barH + 4;
        contentY = stripY + STRIP_H + 4;
        contentBottom = s.y() + s.h() - inset;
        layoutCommandBar(forced);
        layoutStrip();
        layoutSidebar();
        toasts.setAnchor(colX + colW - 6, contentY + 8);
        layoutViews();
    }

    private void layoutCommandBar(boolean forced) {
        int ih = barH - 8;
        int iy = sideY + 4;
        int right = colX + colW - 4;
        closeButton.setBounds(right - ih, iy, ih, ih);
        right -= ih + 3;
        compactButton.setBounds(right - ih, iy, ih, ih);
        right -= ih + 3;
        int modeW = ih * 2 - 2;
        modeSwitch.setBounds(right - modeW, iy, modeW, ih);
        right -= modeW + 3;
        int languageW = Math.max(ih, Fonts.width("RU", Fonts.Kind.CAPTION) + 12);
        languageSwitch.setBounds(right - languageW, iy, languageW, ih);
        right -= languageW + 3;
        favoritesButton.setBounds(right - ih, iy, ih, ih);
        right -= ih + 8;

        int left = colX + 4;
        collapseButton.setVisible(!forced);
        if (!forced) {
            collapseButton.setBounds(left, iy, ih, ih);
            left += ih + 6;
        } else {
            left += 4;
        }
        // The search field keeps to the middle of the bar while the title has room; a narrow bar gives the title up.
        int room = right - left;
        int wantTitle = Fonts.width(Tr.t(sectionKey(section)), Fonts.Kind.TITLE);
        for (UiSettings.Section each : ORDER) {
            wantTitle = Math.max(wantTitle, Fonts.width(Tr.t(sectionKey(each)), Fonts.Kind.TITLE));
        }
        titleW = room - 90 - 8 >= 40 ? Math.min(wantTitle, room - 90 - 8) : 0;
        titleX = left;
        int searchLeft = titleW > 0 ? left + titleW + 8 : left;
        int searchW = Math.min(220, right - searchLeft);
        int centered = colX + (colW - searchW) / 2;
        int searchX = Math.max(searchLeft, Math.min(centered, right - searchW));
        searchField.setBounds(searchX, iy, searchW, ih);
    }

    private void layoutStrip() {
        int ch = 18;
        int cy = stripY + (STRIP_H - ch) / 2;
        int right = colX + colW;
        editHud.setBounds(colX, cy, Math.min(colW / 2, 116), ch);
        layoutUpdate = softUpdate().orElse(null);
        boolean showUpdate = layoutUpdate != null && colW >= 360;
        updateButton.setVisible(showUpdate);
        if (showUpdate) {
            int uw = Math.min(updateButton.preferredWidth(), 112);
            updateButton.setBounds(right - uw, cy, uw, ch);
            updateButton.setTooltip(layoutUpdate.changelog() == null
                    ? Tr.t("fc.ui.update.tooltip", layoutUpdate.targetVersion())
                    : Tr.t("fc.ui.update.tooltip_changelog", layoutUpdate.targetVersion(), layoutUpdate.changelog()));
        }
    }

    private void layoutSidebar() {
        int brandH = barH + 4;
        int profileH = sideH < 280 ? 26 : 32;
        int top = sideY + brandH;
        int bottom = sideY + sideH - 4 - profileH - 4;
        int labelH = sideH < 280 ? 7 : 16;
        int itemH = Math.max(18, Math.min(24, (bottom - top - labelH) / NAV_COUNT - 2));
        int y = top;
        groupLabelY = y;
        y += labelH;
        for (int i = 0; i < NAV_COUNT; i++) {
            navItems.get(i).setBounds(sideX + 4, y, sideW - 8, itemH);
            y += itemH + 2;
        }
        profile.setBounds(sideX + 4, sideY + sideH - 4 - profileH, sideW - 8, profileH);
        navIndicator.snap(-1F);
    }

    private void layoutViews() {
        boolean showUpdateBanner = updateBannerInfo() != null;
        updateBanner.setVisible(showUpdateBanner);
        int bannerY = contentY;
        if (showUpdateBanner) {
            updateBanner.setBounds(colX, bannerY, colW, BANNER_H);
        }
        int top = contentY + bannerOffset();
        modules.setBounds(colX, top, colW, contentBottom - top);
    }

    private static String sectionKey(UiSettings.Section target) {
        return "fc.ui.section." + target.name().toLowerCase(Locale.ROOT);
    }

    /** Optional update offered while this build still works; mandatory updates are handled by the access gate. */
    private java.util.Optional<UpdateInfo> softUpdate() {
        return access.update().filter(info -> info.updateAvailable() && !info.updateRequired()
                && info.hasDownload() && info.targetVersion() != null);
    }

    @Override
    protected boolean acceptsInput() {
        return access.proof().isPresent();
    }

    @Override
    protected boolean backgroundParticles() {
        // Drawn inside the window instead, between its fill and the panels.
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (client != null && !acceptsInput()) {
            client.setScreen(new AccessGateScreen(access));
            return;
        }
        if (softUpdate().orElse(null) != layoutUpdate || (updateBannerInfo() != null) != updateBanner.visible()) {
            layoutScreen();
        }
        updateDownload.tick(toasts);
    }

    @Override
    public boolean shouldPause() {
        return true;
    }

    // ---- rendering ---------------------------------------------------------------------------------

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        MusicOverlay.renderHud(context, access);
    }

    @Override
    protected void renderScreen(GhRender r) {
        ThemeTokens t = r.theme();
        Breakpoints.ShellLayout expected = Breakpoints.compute(width, height, t.compact);
        boolean stale = expected.dense() != shell.dense();
        if (stale) {
            shell = expected;
        }
        float open = sidebarAnim.animateTo(sidebarCollapsed() ? 0F : 1F, 260F, Easing.OUT_QUINT).value();
        int fullW = shell.size() == Breakpoints.Size.L ? 148 : 132;
        if (stale || (!sidebarForced() && Math.round(RAIL_W + (fullW - RAIL_W) * open) != sideW)) {
            layoutScreen();
        }
        Breakpoints.ShellLayout s = shell;
        var ctx = r.ctx();

        // Window: fill, texture and frost, then the drifting particles so every panel sits in front of them.
        int radius = s.radius() == 0 ? 0 : t.shellRadius + 4;
        Surfaces.elevation(ctx, t, GlassRenderer.Shadow.MODAL, s.x(), s.y(), s.w(), s.h(), 0.45F, 1F, r.alpha());
        GlassRenderer.panel(ctx, s.x(), s.y(), s.w(), s.h(), radius, r.c(t.shell));
        PanelBackdrop.draw(ctx, s.x(), s.y(), s.w(), s.h(), radius, t, r.alpha());
        GlassRenderer.noise(ctx, s.x(), s.y(), s.w(), s.h(), Math.round(t.frostAlpha * r.alpha()));
        MenuParticles.render(ctx, t, width, height, r.dtMs(), r.alpha(), r.mouseX(), r.mouseY());
        if (t.gradientBorder) {
            Gradients.Spec edge = t.accentGradient().mulAlpha(0.85F * r.alpha());
            for (int i = 0; i < Math.max(1, t.borderWidth); i++) {
                Gradients.ring(ctx, s.x() + i, s.y() + i, s.w() - i * 2, s.h() - i * 2, Math.max(0, radius - i), edge);
            }
        } else {
            GlassRenderer.border(ctx, s.x(), s.y(), s.w(), s.h(), radius, Math.max(1, t.borderWidth), r.c(t.strokeHover));
        }
        if (radius > 0) {
            beam.advance(r.dtMs());
            beam.render(ctx, s.x(), s.y(), s.w(), s.h(), radius, t.beam, r.alpha());
        }

        renderSidebar(r, t, open);
        renderCommandBar(r, t);
        for (GhComponent child : root.children()) {
            if (!(child instanceof MenuTab) && child.visible()) {
                child.render(r);
            }
        }
        renderView(r);
        saveSession();
    }

    private void renderSidebar(GhRender r, ThemeTokens t, float open) {
        var ctx = r.ctx();
        Surfaces.panel(ctx, t, sideX, sideY, sideW, sideH, t.cardRadius, t.rail, r.alpha());
        int brandH = barH + 4;
        int logoX = sideX + (RAIL_W - 16) / 2;
        GhLogo.draw(r, logoX, sideY + (brandH - 16) / 2, 16);
        float labels = sidebarForced() ? 0F : Math.max(0F, (open - 0.45F) / 0.55F);
        if (labels > 0.01F) {
            GhRender faded = r.withAlpha(labels);
            int textX = logoX + 16 + 7;
            ctx.enableScissor(sideX, sideY, sideX + sideW - 4, sideY + sideH);
            String brand = Tr.t("fc.ui.app.name");
            Fonts.Kind size = Fonts.width(brand, Fonts.Kind.TITLE) <= sideW - RAIL_W - 4 ? Fonts.Kind.TITLE : Fonts.Kind.BODY;
            Fonts.drawCentered(ctx, brand, size, textX, sideY, brandH, faded.c(t.textPrimary));
            if (navItems.get(0).y() - groupLabelY >= 12) {
                Fonts.drawCentered(ctx, Tr.t("fc.ui.nav.group_client"), Fonts.Kind.CAPTION, sideX + 12, groupLabelY, 14, faded.c(t.textTertiary));
            }
            ctx.disableScissor();
        }
        // The active pill glides to the chosen item.
        NavItem active = navItems.get(Math.min(NAV_COUNT - 1, orderOf(section == UiSettings.Section.FAVORITES ? beforeFavorites : section)));
        if (navIndicator.target() < 0F) {
            navIndicator.snap(active.y());
        }
        int pillY = Math.round(navIndicator.animateTo(active.y(), 240F, Easing.OUT_EXPO).value());
        float lit = section == UiSettings.Section.FAVORITES ? 0.45F : 1F;
        GlassRenderer.panel(ctx, active.x(), pillY, active.w(), active.h(), 6, r.c(Colors.mulAlpha(t.accentSoft, lit)));
        GlassRenderer.ring(ctx, active.x(), pillY, active.w(), active.h(), 6, r.c(Colors.mulAlpha(t.accentStroke, 0.45F * lit)));
    }

    private void renderCommandBar(GhRender r, ThemeTokens t) {
        var ctx = r.ctx();
        Surfaces.panel(ctx, t, colX, sideY, colW, barH, t.cardRadius, t.rail, r.alpha());
        if (titleW > 0) {
            String title = Tr.t(sectionKey(section));
            Fonts.drawCentered(ctx, Fonts.ellipsize(title, Fonts.Kind.TITLE, titleW), Fonts.Kind.TITLE, titleX, sideY, barH, r.c(t.textPrimary));
        }
    }

    private void renderSearchHint(GhRender r) {
        String hint = "Ctrl K";
        int hintW = GhKeyHint.width(hint);
        int room = searchField.w() - 30 - Fonts.width(Tr.t("fc.ui.bar.search"), Fonts.Kind.BODY) - hintW;
        if (searchField.text().isEmpty() && !searchField.isFocused() && room >= 4) {
            GhKeyHint.draw(r, hint, searchField.x() + searchField.w() - 4 - hintW, searchField.y() + (searchField.h() - GhKeyHint.HEIGHT) / 2);
        }
    }

    private void renderView(GhRender r) {
        renderSearchHint(r);
        float elapsed = switchAnim.value() * 280F;
        var matrices = r.ctx().getMatrices();
        boolean animate = switched && !AnimClock.reduceMotion();
        float inT = animate ? Easing.OUT_QUINT.clampedApply((elapsed - 70F) / 210F) : 1F;
        if (inT > 0F) {
            matrices.pushMatrix();
            matrices.translate(0F, 10F * direction * (1F - inT));
            modules.render(inT < 0.999F ? r.withAlpha(inT) : r);
            matrices.popMatrix();
        }
    }

    // ---- keyboard ----------------------------------------------------------------------------------

    @Override
    protected boolean handleShortcut(KeyInput input) {
        boolean ctrl = input.hasCtrlOrCmd();
        boolean typing = typingFocused();
        int key = input.key();
        // Ctrl+1..4 follow the sidebar order.
        if (ctrl && key >= GLFW.GLFW_KEY_1 && key < GLFW.GLFW_KEY_1 + NAV_COUNT) {
            open(ORDER[key - GLFW.GLFW_KEY_1]);
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_K) {
            focusSearch();
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_B && !sidebarForced()) {
            toggleSidebar();
            return true;
        }
        if ((ctrl && key == GLFW.GLFW_KEY_F) || (!typing && key == GLFW.GLFW_KEY_SLASH)) {
            focusSearch();
            return true;
        }
        if (!typing && !ctrl && FurrynixClient.openMenuKey() != null && FurrynixClient.openMenuKey().matchesKey(input)) {
            close();
            return true;
        }
        return false;
    }

    private int bannerOffset() {
        return updateBanner.visible() ? BANNER_H + 6 : 0;
    }

    // ---- optional update banner ---------------------------------------------------------------------

    /** Soft update whose banner has not been dismissed for this target version, or null. */
    private UpdateInfo updateBannerInfo() {
        UpdateInfo info = softUpdate().orElse(null);
        if (info == null) {
            return null;
        }
        String dismissed = UiRuntime.settings().updates.dismissedBannerVersion;
        return info.targetVersion().equals(dismissed) ? null : info;
    }

    private void dismissUpdateBanner() {
        UpdateInfo info = softUpdate().orElse(null);
        if (info != null) {
            UiRuntime.settings().updates.dismissedBannerVersion = info.targetVersion();
            if (UiRuntime.store() != null) {
                UiRuntime.store().markDirty();
            }
        }
        layoutScreen();
    }

    /** Compact optional-update strip: version, one-line changelog (full text on hover), Download and dismiss. */
    private final class UpdateBanner extends furrynix.grenadehelper.ui.core.GhContainer {
        private final GhButton downloadButton;
        private final GhIconButton dismissButton;

        UpdateBanner() {
            downloadButton = add(new GhButton(() -> Tr.t("fc.ui.update.download"), GhButton.Variant.PRIMARY,
                    () -> updateDownload.open(toasts)).icon(Icons.DOWNLOAD));
            dismissButton = add(new GhIconButton(Icons.CLOSE, "fc.ui.update.dismiss", GhButton.Variant.GHOST,
                    ClientConfigScreen.this::dismissUpdateBanner));
        }

        @Override
        public void layout() {
            int bh = 18;
            int by = y + (h - bh) / 2;
            int right = x + w - 4;
            dismissButton.setBounds(right - bh, by, bh, bh);
            right -= bh + 6;
            int dw = Math.min(downloadButton.preferredWidth(), 120);
            downloadButton.setBounds(right - dw, by, dw, bh);
        }

        @Override
        public void render(GhRender r) {
            ThemeTokens t = r.theme();
            UpdateInfo info = updateBannerInfo();
            if (info == null) {
                return;
            }
            Gradients.Spec edge = new Gradients.Spec(t.accent, t.accent2, UiSettings.GradientDirection.HORIZONTAL, 0F);
            GlassRenderer.panel(r.ctx(), x, y, w, h, 6, r.c(t.accentSoft));
            Gradients.ring(r.ctx(), x, y, w, h, 6, edge.mulAlpha(0.9F * r.alpha()));
            Icons.DOWNLOAD.draw(r.ctx(), x + 8, y + (h - 10) / 2, 10, r.c(t.accentText));
            int textX = x + 24;
            int textRight = downloadButton.x() - 8;
            String title = Tr.t("fc.ui.update.banner", info.targetVersion());
            int titleW = Math.min(Fonts.width(title, Fonts.Kind.BODY), Math.max(0, textRight - textX));
            String shownTitle = Fonts.ellipsize(title, Fonts.Kind.BODY, titleW);
            Fonts.drawCentered(r.ctx(), shownTitle, Fonts.Kind.BODY, textX, y, h, r.c(t.textPrimary));
            String changelog = info.changelog() == null ? "" : info.changelog().replace('\n', ' ').strip();
            int logX = textX + titleW + 8;
            if (!changelog.isEmpty() && textRight - logX > 24) {
                String shownLog = Fonts.ellipsize(changelog, Fonts.Kind.BODY, textRight - logX);
                Fonts.drawCentered(r.ctx(), shownLog, Fonts.Kind.BODY, logX, y, h, r.c(t.textSecondary));
            }
            if (r.over(x, y, textRight - x, h)) {
                r.screen().requestTooltip(this, changelog.isEmpty()
                        ? Tr.t("fc.ui.update.tooltip", info.targetVersion())
                        : Tr.t("fc.ui.update.tooltip_changelog", info.targetVersion(), info.changelog()));
            }
            renderChildren(r);
        }
    }

    // ---- sidebar -----------------------------------------------------------------------------------

    /** How far the sidebar labels are in view: 0 on the icon rail, 1 fully expanded. */
    private float sidebarLabels() {
        int fullW = shell.size() == Breakpoints.Size.L ? 148 : 132;
        float open = sidebarForced() ? 0F : (sideW - RAIL_W) / (float) (fullW - RAIL_W);
        return Math.max(0F, Math.min(1F, (open - 0.45F) / 0.55F));
    }

    private final class NavItem extends GhComponent {
        private final UiSettings.Section target;
        private final int index;

        NavItem(UiSettings.Section target, int index) {
            this.target = target;
            this.index = index;
        }

        private String label() {
            return Tr.t(sectionKey(target));
        }

        private Icons icon() {
            return switch (target) {
                case ALL -> Icons.GRID;
                case VISUALS -> Icons.VISUALS;
                case HUD -> Icons.HUD;
                case INTERFACE -> Icons.INTERFACE;
                case FAVORITES -> Icons.STAR;
            };
        }

        private int badge() {
            boolean searching = !search.isBlank();
            return switch (target) {
                case ALL -> searching ? modules.matchCount(search) : target == section ? ClientModules.count(target) : -1;
                case VISUALS, HUD, INTERFACE -> target == section ? ClientModules.count(target) : -1;
                default -> -1;
            };
        }

        @Override
        public boolean isFocusable() {
            return true;
        }

        @Override
        public boolean mouseClicked(GhMouse mouse) {
            if (!mouse.left()) {
                return false;
            }
            open(target);
            return true;
        }

        @Override
        public boolean keyPressed(KeyInput input) {
            if (input.isEnterOrSpace()) {
                open(target);
                return true;
            }
            if (input.isDown() || input.isUp()) {
                navItems.get(Math.floorMod(index + (input.isDown() ? 1 : -1), navItems.size())).requestFocus();
                return true;
            }
            return false;
        }

        @Override
        public void render(GhRender r) {
            ThemeTokens t = r.theme();
            float labels = sidebarLabels();
            tooltip = labels < 0.5F ? label() : null;
            float hover = trackHover(r);
            boolean active = target == section;
            if (isHovered(r)) {
                r.screen().requestPointer();
            }
            if (!active && hover > 0.01F) {
                GlassRenderer.panel(r.ctx(), x, y, w, h, 6, r.c(Colors.mulAlpha(t.ghostHover, hover)));
            }
            int iconColor = active ? t.accentText : Colors.mix(t.textTertiary, t.textPrimary, hover);
            icon().draw(r.ctx(), x + (RAIL_W - 8 - 12) / 2, y + (h - 12) / 2, 12, r.c(iconColor));
            if (labels > 0.01F) {
                GhRender faded = r.withAlpha(labels);
                int count = badge();
                String text = count < 0 ? null : String.valueOf(count);
                int badgeW = text == null ? 0 : Math.max(14, Fonts.width(text, Fonts.Kind.BADGE) + 8);
                int textColor = active ? t.textPrimary : Colors.mix(t.textSecondary, t.textPrimary, hover);
                r.ctx().enableScissor(x, y, x + w, y + h);
                Fonts.drawCentered(r.ctx(), Fonts.ellipsize(label(), Fonts.Kind.BODY, w - 26 - badgeW - 8), Fonts.Kind.BODY, x + 26, y, h,
                        faded.c(textColor));
                if (text != null) {
                    int bx = x + w - 6 - badgeW;
                    int by = y + (h - 10) / 2;
                    int fill = active ? t.textPrimary : Colors.mix(t.fieldBg, t.cardHover, hover);
                    GlassRenderer.panel(r.ctx(), bx, by, badgeW, 10, 5, faded.c(fill));
                    Fonts.drawCenteredBoth(r.ctx(), text, Fonts.Kind.BADGE, bx, by, badgeW, 10,
                            faded.c(active ? Colors.withAlpha(t.shell, 255) : t.textSecondary));
                }
                r.ctx().disableScissor();
            }
            GlassRenderer.focusRing(r.ctx(), x, y, w, h, 6, t, focusAnim.value() * r.alpha());
        }
    }

    /** Pinned at the bottom of the sidebar: initial badge, the Supabase nickname (or the Minecraft name) and status. */
    private final class ProfileCard extends GhComponent {
        private String name() {
            String fallback = client == null ? "Player" : client.getSession().getUsername();
            return access.nickname().filter(value -> !value.isBlank()).orElse(fallback);
        }

        private String status(AccessState state) {
            String accessText = Tr.t(state == AccessState.GRACE ? "fc.ui.rail.access_grace" : "fc.ui.rail.access_ok");
            return version.isEmpty() ? accessText : Tr.t("fc.ui.rail.version", version) + " · " + accessText;
        }

        @Override
        public void render(GhRender r) {
            ThemeTokens t = r.theme();
            AccessState state = access.snapshot().state();
            String name = name();
            float labels = sidebarLabels();
            tooltip = labels < 0.5F ? name + "\n" + status(state) : null;
            trackHover(r);
            GlassRenderer.panel(r.ctx(), x, y, w, h, 6, r.c(t.fieldBg));
            GlassRenderer.ring(r.ctx(), x, y, w, h, 6, r.c(t.strokeDefault));
            int size = Math.min(20, h - 8);
            int bx = x + (RAIL_W - 8 - size) / 2;
            int by = y + (h - size) / 2;
            GlassRenderer.panel(r.ctx(), bx, by, size, size, size / 2, r.c(t.accentSoft));
            GlassRenderer.ring(r.ctx(), bx, by, size, size, size / 2, r.c(t.accentStroke));
            String initial = name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
            Fonts.drawCenteredBoth(r.ctx(), initial, Fonts.Kind.BODY, bx, by, size, size, r.c(t.textPrimary));
            int dot = state == AccessState.GRACE ? t.warning : t.success;
            GlassRenderer.panel(r.ctx(), bx + size - 5, by + size - 5, 6, 6, 3, r.c(Colors.withAlpha(t.rail, 255)));
            GlassRenderer.panel(r.ctx(), bx + size - 4, by + size - 4, 4, 4, 2, r.c(dot));
            if (labels > 0.01F) {
                GhRender faded = r.withAlpha(labels);
                int textX = bx + size + 6;
                int room = x + w - 6 - textX;
                r.ctx().enableScissor(x, y, x + w, y + h);
                if (h >= 30) {
                    Fonts.drawCentered(r.ctx(), Fonts.ellipsize(name, Fonts.Kind.BODY, room), Fonts.Kind.BODY, textX, y + 3, 13, faded.c(t.textPrimary));
                    Fonts.drawCentered(r.ctx(), Fonts.ellipsize(status(state), Fonts.Kind.CAPTION, room), Fonts.Kind.CAPTION, textX, y + h - 14, 11,
                            faded.c(t.textTertiary));
                } else {
                    Fonts.drawCentered(r.ctx(), Fonts.ellipsize(name, Fonts.Kind.BODY, room), Fonts.Kind.BODY, textX, y, h, faded.c(t.textPrimary));
                    if (isHovered(r)) {
                        r.screen().requestTooltip(this, status(state));
                    }
                }
                r.ctx().disableScissor();
            }
        }
    }

    // ---- command bar controls ----------------------------------------------------------------------

    /** Shows the menu language and flips RU / EN on click. */
    private final class LanguageSwitch extends GhComponent {
        @Override
        public boolean isFocusable() {
            return true;
        }

        @Override
        public boolean mouseClicked(GhMouse mouse) {
            if (!mouse.left()) {
                return false;
            }
            switchLanguage();
            return true;
        }

        @Override
        public boolean keyPressed(KeyInput input) {
            if (input.isEnterOrSpace()) {
                switchLanguage();
                return true;
            }
            return false;
        }

        @Override
        public void render(GhRender r) {
            ThemeTokens t = r.theme();
            tooltip = Tr.t("fc.ui.bar.language");
            float hover = trackHover(r);
            if (isHovered(r)) {
                r.screen().requestPointer();
            }
            GlassRenderer.panel(r.ctx(), x, y, w, h, 6, r.c(Colors.mix(t.fieldBg, t.cardHover, hover)));
            GlassRenderer.ring(r.ctx(), x, y, w, h, 6, r.c(Colors.mix(t.strokeDefault, t.strokeHover, hover)));
            Fonts.drawCenteredBoth(r.ctx(), Tr.language().name(), Fonts.Kind.CAPTION, x, y, w, h,
                    r.c(Colors.mix(t.textSecondary, t.textPrimary, hover)));
            GlassRenderer.focusRing(r.ctx(), x, y, w, h, 6, t, focusAnim.value() * r.alpha());
        }
    }

    /** Sun / moon pair: the thumb glides to the chosen base mode. */
    private final class ModeSwitch extends GhComponent {
        private final Tween thumb = new Tween(ThemeTokens.current().light ? 0F : 1F);

        @Override
        public boolean isFocusable() {
            return true;
        }

        @Override
        public boolean mouseClicked(GhMouse mouse) {
            if (!mouse.left()) {
                return false;
            }
            switchBaseMode(mouse.x() < x + w / 2.0 ? UiSettings.BaseMode.LIGHT : UiSettings.BaseMode.DARK);
            return true;
        }

        @Override
        public boolean keyPressed(KeyInput input) {
            if (input.isEnterOrSpace()) {
                switchBaseMode(ThemeTokens.current().light ? UiSettings.BaseMode.DARK : UiSettings.BaseMode.LIGHT);
                return true;
            }
            return false;
        }

        @Override
        public void render(GhRender r) {
            ThemeTokens t = r.theme();
            boolean overLight = r.over(x, y, w / 2, h);
            tooltip = Tr.t(overLight ? "fc.ui.bar.theme_light" : "fc.ui.bar.theme_dark");
            float hover = trackHover(r);
            if (isHovered(r)) {
                r.screen().requestPointer();
            }
            GlassRenderer.panel(r.ctx(), x, y, w, h, 6, r.c(t.fieldBg));
            GlassRenderer.ring(r.ctx(), x, y, w, h, 6, r.c(Colors.mix(t.strokeDefault, t.strokeHover, hover)));
            int half = w / 2;
            float pos = thumb.animateTo(t.light ? 0F : 1F, 220F, Easing.OUT_QUINT).value();
            int tx = x + 1 + Math.round((w - half - 2) * pos);
            GlassRenderer.panel(r.ctx(), tx, y + 1, half, h - 2, 5, r.c(t.cardHover));
            GlassRenderer.ring(r.ctx(), tx, y + 1, half, h - 2, 5, r.c(t.strokeHover));
            Icons.SUN.draw(r.ctx(), x + (half - 10) / 2 + 1, y + (h - 10) / 2, 10, r.c(t.light ? t.textPrimary : t.textTertiary));
            Icons.MOON.draw(r.ctx(), x + w - half + (half - 10) / 2 - 1, y + (h - 10) / 2, 10, r.c(t.light ? t.textTertiary : t.textPrimary));
            GlassRenderer.focusRing(r.ctx(), x, y, w, h, 6, t, focusAnim.value() * r.alpha());
        }
    }
}
