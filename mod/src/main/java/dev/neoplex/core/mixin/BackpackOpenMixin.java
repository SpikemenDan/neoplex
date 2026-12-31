package dev.neoplex.core.mixin;

import dev.neoplex.core.Gate;
import dev.neoplex.core.Notify;
import dev.neoplex.core.opac.Opac;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.p3pp3rf1y.sophisticatedbackpacks.network.AnotherPlayerBackpackOpenPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only a player's team can open the backpack they're wearing. The backpack's own setting can still keep the team out. */
@Mixin(value = AnotherPlayerBackpackOpenPayload.class, remap = false)
public abstract class BackpackOpenMixin {
    @Inject(method = "handlePayload", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$teamOnly(AnotherPlayerBackpackOpenPayload payload, IPayloadContext context, CallbackInfo ci) {
        if (!Gate.on || !(context.player() instanceof ServerPlayer p) || !(p.level().getEntity(payload.anotherPlayerId()) instanceof Player other)
                || Opac.sameParty(p.server, p.getUUID(), other.getUUID())) return;
        Notify.bar(p, "Only " + other.getGameProfile().getName() + "'s team can open their backpack");
        ci.cancel();
    }
}
