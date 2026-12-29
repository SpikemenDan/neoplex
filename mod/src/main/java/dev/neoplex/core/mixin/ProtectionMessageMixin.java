package dev.neoplex.core.mixin;

import dev.neoplex.core.rules.QuietLines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Open Parties and Claims writes a chat line every time someone hits, places or opens something on land that isn't
 * theirs, which floods chat while mining. Those lines become one short line above the hotbar instead, at most once
 * every few seconds.
 */
@Mixin(ServerPlayer.class)
public abstract class ProtectionMessageMixin {
    @Inject(method = "sendSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("HEAD"), cancellable = true)
    private void neoplex$quietProtection(Component message, boolean overlay, CallbackInfo ci) {
        if (overlay || !(message.getContents() instanceof TranslatableContents t)) return;
        if (!t.getKey().startsWith("gui.xaero_claims_protection_")) return;
        ci.cancel();
        QuietLines.landBlocked((ServerPlayer) (Object) this);
    }
}
