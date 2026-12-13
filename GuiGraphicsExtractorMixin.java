package dev.inertialhotbar.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.inertialhotbar.FadeState;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Пока рисуется ванильный хотбар (FadeState.alpha < 1), умножает альфу спрайтов.
 * require = 0: если сигнатура в 26.3 отличается, мод не падает — просто не будет прозрачности.
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin {

    private static final String SPRITE_6 =
            "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V";
    private static final String SPRITE_7 =
            "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V";

    // Версия без цвета -> перенаправляем в версию с цветом (-1 = белый)
    @Inject(method = SPRITE_6, at = @At("HEAD"), cancellable = true, require = 0)
    private void inertialhotbar$route(RenderPipeline pipeline, Identifier sprite,
                                      int x, int y, int w, int h, CallbackInfo ci) {
        if (FadeState.alpha < 0.999f) {
            ((GuiGraphicsExtractor) (Object) this).blitSprite(pipeline, sprite, x, y, w, h, -1);
            ci.cancel();
        }
    }

    // index 7 = последний int (color): this=0, pipeline=1, sprite=2, x=3, y=4, w=5, h=6, color=7
    @ModifyVariable(method = SPRITE_7, at = @At("HEAD"), argsOnly = true, index = 7, require = 0)
    private int inertialhotbar$fade(int color) {
        float a = FadeState.alpha;
        if (a >= 0.999f) return color;
        int alpha = Math.round(((color >>> 24) & 0xFF) * a);
        return (alpha << 24) | (color & 0xFFFFFF);
    }
}
