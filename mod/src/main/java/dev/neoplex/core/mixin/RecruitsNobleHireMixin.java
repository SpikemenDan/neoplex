package dev.neoplex.core.mixin;

import com.talhanation.recruits.network.MessageHireFromNobleVillager;
import dev.neoplex.core.economy.Economies;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hiring from a noble villager: Recruits only checks the price on the player's own screen. With the rules on, the
 * server charges it in cash (purse first), right before the hire, and refuses the hire if the player can't pay.
 */
@Mixin(value = MessageHireFromNobleVillager.class, remap = false)
public abstract class RecruitsNobleHireMixin {
    @Shadow private int cost;

    @Inject(method = "executeServerSide", require = 0, cancellable = true, at = @At(value = "INVOKE",
            target = "Lcom/talhanation/recruits/entities/VillagerNobleEntity;doTrade(Lnet/minecraft/resources/ResourceLocation;)V"))
    private void neoplex$charge(IPayloadContext ctx, CallbackInfo ci) {
        long unit = dev.neoplex.core.compat.RecruitsCoins.unit();
        if (unit <= 0 || !(ctx.player() instanceof ServerPlayer p) || p.isCreative() || cost <= 0) return;
        long price = unit * cost;
        var eco = Economies.get();
        if (eco.carried(p) < price) {
            p.sendSystemMessage(Component.literal("You need " + Economies.fmt(price) + " in cash to hire this recruit."));
            ci.cancel();
            return;
        }
        eco.takeCarried(p, price);
    }
}
