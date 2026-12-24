package dev.neoplex.core.mixin;

import dev.neoplex.core.rules.ZoneService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Players standing in a Safe Zone are spared a Split the Atom blast and its heat flash. */
@Pseudo
@Mixin(targets = "net.multyfora.sta.nuke.NukeEffects", remap = false)
public abstract class NukeEntityMixin {
    private static boolean neoplex$spared(Entity e) {
        return e instanceof ServerPlayer p && ZoneService.inSafeZone(p);
    }

    @Redirect(method = {"strikeEntities", "thermalFlash"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"), require = 0)
    private static boolean neoplex$hurt(Entity e, DamageSource src, float amount) {
        return !neoplex$spared(e) && e.hurt(src, amount);
    }

    @Redirect(method = "thermalFlash", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;igniteForSeconds(F)V"), require = 0)
    private static void neoplex$ignite(Entity e, float seconds) {
        if (!neoplex$spared(e)) e.igniteForSeconds(seconds);
    }
}
