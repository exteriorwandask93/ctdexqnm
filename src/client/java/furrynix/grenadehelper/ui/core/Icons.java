package furrynix.grenadehelper.ui.core;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/** 12 px white icon sprites (authored at 4x) tinted at draw time. */
public enum Icons {
    APPEARANCE, HUD, VISUALS, SEARCH, CLOSE, COPY, CHEVRON_DOWN,
    CHECK, WARNING, ERROR, INFO, SPINNER, FOLDER, DOWNLOAD, UNDO,
    STAR, STAR_FILLED, SUN, MOON, EXPAND, COLLAPSE, SIDEBAR, GRID, INTERFACE, KEYBOARD, CLOUD, CLOCK,
    SPARKLE, DROP, LAYERS, PREVIOUS, PLAY, PAUSE, NEXT;

    public final Identifier id = GlassRenderer.sprite("icons/" + name().toLowerCase(java.util.Locale.ROOT));

    public void draw(DrawContext context, int x, int y, int size, int color) {
        if (Colors.alpha(color) == 0) {
            return;
        }
        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, id, x, y, size, size, color);
    }

    /** Spinner rotating 360° per 900 ms around its centre. */
    public static void spinner(DrawContext context, int x, int y, int size, int color) {
        float angle = (AnimClock.now() % 900L) / 900F * (float) (Math.PI * 2.0);
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x + size / 2F, y + size / 2F);
        matrices.rotate(angle);
        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, SPINNER.id, -size / 2, -size / 2, size, size, color);
        matrices.popMatrix();
    }
}
