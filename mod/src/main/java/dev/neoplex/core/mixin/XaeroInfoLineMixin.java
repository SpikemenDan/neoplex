package dev.neoplex.core.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.neoplex.core.client.MapBox;
import dev.neoplex.core.client.MapClaimLabel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Draws our land name line small and centered where Xaero would have drawn it full size. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.info.render.InfoDisplayRenderer", remap = false)
public abstract class XaeroInfoLineMixin {
    @Redirect(method = "render", require = 0, at = @At(value = "INVOKE",
            target = "Lxaero/common/misc/Misc;drawNormalText(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/network/chat/Component;FFIZLnet/minecraft/client/renderer/MultiBufferSource$BufferSource;)V"))
    private void neoplex$smallLine(PoseStack pose, Component s, float x, float y, int color, boolean shadow, MultiBufferSource.BufferSource buffers) {
        MapBox.line(pose, x, y, Minecraft.getInstance().font.width(s));
        if (!MapClaimLabel.ours(s)) { xaero.common.misc.Misc.drawNormalText(pose, s, x, y, color, shadow, buffers); return; }
        float scale = MapClaimLabel.scale(s);
        Component line = MapClaimLabel.fitted(s, scale);
        var font = Minecraft.getInstance().font;
        float cx = x + font.width(s) / 2f; // centre of where Xaero placed the full line
        pose.pushPose();
        pose.translate(cx, y + (9 - 9 * scale) / 2f, 0);
        pose.scale(scale, scale, 1);
        xaero.common.misc.Misc.drawNormalText(pose, line, -font.width(line) / 2f, 0, color, shadow, buffers);
        pose.popPose();
    }
}
