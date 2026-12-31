package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.talhanation.recruits.entities.AbstractInventoryEntity;
import com.talhanation.recruits.entities.AbstractRecruitEntity;
import dev.neoplex.core.compat.RecruitsCoins;
import dev.neoplex.core.economy.Statement;
import net.minecraft.world.Container;
import org.spongepowered.asm.mixin.Mixin;

/** A recruit's regular pay comes out of its chest or its own pockets and is gone. */
@Mixin(value = AbstractInventoryEntity.class, remap = false)
public abstract class RecruitsUpkeepMixin {
    @WrapMethod(method = "doPayment", require = 0)
    private void neoplex$count(Container from, Operation<Void> original) {
        long unit = RecruitsCoins.unit();
        int before = unit > 0 ? neoplex$coins(from) : 0;
        original.call(from);
        if (unit <= 0 || !((Object) this instanceof AbstractRecruitEntity r) || r.getServer() == null) return;
        Statement.recruits(r.getServer(), r.getOwnerUUID(), unit * (before - neoplex$coins(from)));
    }

    private static int neoplex$coins(Container c) { return c.countItem(com.talhanation.recruits.FactionEvents.getCurrency().getItem()); }
}
