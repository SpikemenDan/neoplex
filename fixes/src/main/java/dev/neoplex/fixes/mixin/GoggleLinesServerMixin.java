package dev.neoplex.fixes.mixin;

import java.util.List;

import net.createmod.catnip.lang.LangBuilder;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Goggle tooltip lines are built on the server by some blocks (Numismatics salepoints), but
 * Ponder's forGoggles measures the indent with the client font, which doesn't exist on a
 * dedicated server and stops it. On a dedicated server, build the same line with the indent the
 * default font gives (a space is 4 px wide, so 4 + indent spaces) and keep every line.
 */
@Pseudo
@Mixin(value = LangBuilder.class, remap = false)
public abstract class GoggleLinesServerMixin {
    @Shadow String namespace;

    @Inject(method = "forGoggles(Ljava/util/List;I)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$serverSafeGoggles(List<? super MutableComponent> tooltip, int indents, CallbackInfo ci) {
        if (FMLEnvironment.dist != Dist.DEDICATED_SERVER) return;
        tooltip.add(new LangBuilder(namespace).text(" ".repeat(4 + indents)).add((LangBuilder) (Object) this).component());
        ci.cancel();
    }
}
