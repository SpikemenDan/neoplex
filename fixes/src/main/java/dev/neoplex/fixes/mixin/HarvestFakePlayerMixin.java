package dev.neoplex.fixes.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Right Click Harvest sends a "use a hoe" message to whoever right-clicks a crop without one. A Create deployer is a
 * fake player with no network connection, so that message crashed the server (and again on every start, because the
 * deployer is saved in the world). Fake players now get no message; the hoe rule itself is unchanged.
 */
@Pseudo
@Mixin(targets = "io.github.jamalam360.rightclickharvest.RightClickHarvest", remap = false)
public abstract class HarvestFakePlayerMixin {
    @Inject(method = "warnPlayerForNotUsingHoe", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$noMessageForFakePlayers(Player player, BlockState state, ItemStack stack, CallbackInfo ci) {
        if (player instanceof FakePlayer) ci.cancel();
    }
}
