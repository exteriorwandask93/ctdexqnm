package furrynix.grenadehelper.mixin;

import furrynix.grenadehelper.ui.core.GlyphCoverage;
import net.minecraft.client.texture.NativeImage;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Face;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NativeImage.class)
abstract class NativeImageMixin {
    @Shadow
    private long pointer;

    @Inject(method = "makeGlyphBitmapSubpixel", at = @At("RETURN"))
    private void gh$filterUiGlyph(FT_Face face, int glyphIndex, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() || pointer == 0L) {
            return;
        }
        String family = face.family_nameString();
        if (family == null || !family.startsWith("Furrynix Client ")) {
            return;
        }
        NativeImage image = (NativeImage) (Object) this;
        int width = image.getWidth();
        int height = image.getHeight();
        if (image.getFormat() == NativeImage.Format.LUMINANCE && width > 0 && height > 0) {
            GlyphCoverage.filter(MemoryUtil.memByteBuffer(pointer, width * height), width, height);
        }
    }
}
