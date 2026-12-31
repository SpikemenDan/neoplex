package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.neoplex.core.Gate;
import dev.neoplex.core.opac.Opac;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.p3pp3rf1y.sophisticatedbackpacks.common.gui.BackpackContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Another player's open backpack, or one inside it, closes when they stop being on the same team. */
@Mixin(value = BackpackContext.AnotherPlayer.class, remap = false)
public abstract class BackpackStaysOpenMixin {
    @Shadow @Final protected Player otherPlayer;

    @ModifyReturnValue(method = "canInteractWith", at = @At("RETURN"), require = 0)
    private boolean neoplex$teamOnly(boolean can, Player player) {
        return can && (!Gate.on || !(player instanceof ServerPlayer p) || Opac.sameParty(p.server, p.getUUID(), otherPlayer.getUUID()));
    }
}
