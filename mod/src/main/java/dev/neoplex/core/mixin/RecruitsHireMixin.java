package dev.neoplex.core.mixin;

import com.talhanation.recruits.CommandEvents;
import com.talhanation.recruits.entities.AbstractRecruitEntity;
import com.talhanation.recruits.world.RecruitsGroup;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hiring a recruit counts its exact coin in the inventory. When the player doesn't have enough of that coin but
 * has the value in their purse, that much of the purse is changed into the exact coins first, so the hire goes through.
 */
@Mixin(value = CommandEvents.class, remap = false)
public abstract class RecruitsHireMixin {
    @Inject(method = "handleRecruiting", at = @At("HEAD"), require = 0)
    private static void neoplex$change(Player player, RecruitsGroup group, AbstractRecruitEntity recruit, boolean message, CallbackInfoReturnable<Boolean> cir) {
        long unit = dev.neoplex.core.compat.RecruitsCoins.unit();
        if (unit <= 0 || !(player instanceof ServerPlayer p) || p.isCreative()) return;
        ItemStack cur = com.talhanation.recruits.FactionEvents.getCurrency();
        int cost = recruit.getCost();
        int have = p.getInventory().countItem(cur.getItem());
        int need = cost - have;
        if (need <= 0) return;
        long owed = unit * need;
        if (dev.neoplex.core.economy.Purse.value(p) < owed) return; // the purse can't cover it: let Recruits say so
        dev.neoplex.core.economy.Purse.take(p, owed); // change stays in the purse
        ItemStack coins = new ItemStack(cur.getItem(), need);
        p.getInventory().add(coins);
        if (!coins.isEmpty()) dev.neoplex.core.economy.Purse.add(p, coins); // no room: those coins go back in the purse
        dev.neoplex.core.economy.Purse.sync(p);
    }

    @Inject(method = "handleRecruiting", at = @At("RETURN"), require = 0)
    private static void neoplex$log(Player player, RecruitsGroup group, AbstractRecruitEntity recruit, boolean message, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || !(player instanceof ServerPlayer p) || p.isCreative()) return;
        dev.neoplex.core.economy.Statement.add(p.server, p.getUUID(), dev.neoplex.core.economy.Statement.Kind.RECRUITS, dev.neoplex.core.compat.RecruitsCoins.unit() * recruit.getCost());
    }
}
