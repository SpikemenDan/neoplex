package dev.neoplex.core.mixin;

import dev.neoplex.core.rules.ZoneService;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A detonation's instant radiation skips players standing in a Safe Zone. */
@Pseudo
@Mixin(targets = "net.multyfora.sta.radiation.Fallout", remap = false)
public abstract class NukePromptMixin {
    @Redirect(method = "prompt", at = @At(value = "INVOKE", target = "Lnet/multyfora/sta/radiation/RadiationProcessor;exempt(Lnet/minecraft/server/level/ServerPlayer;)Z"), require = 0)
    private static boolean neoplex$exempt(ServerPlayer p) {
        if (ZoneService.inSafeZone(p)) return true;
        try {
            return (boolean) Class.forName("net.multyfora.sta.radiation.RadiationProcessor").getMethod("exempt", ServerPlayer.class).invoke(null, p);
        } catch (Throwable t) { return false; }
    }
}
