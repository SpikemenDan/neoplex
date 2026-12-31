package dev.neoplex.core.mixin;

import com.talhanation.recruits.FactionEvents;
import dev.neoplex.core.Gate;
import net.neoforged.neoforge.event.CommandEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Villager Recruits takes over every command with "team" and "add" or "remove" anywhere in it, to keep its factions in step with
 * /team. That stopped /land team remove, and names like Paddlers. It only gets /team itself now.
 */
@Mixin(value = FactionEvents.class, remap = false)
public abstract class RecruitsCommandMixin {
    @Inject(method = "onTypeCommandEvent", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$onlyTeam(CommandEvent e, CallbackInfo ci) {
        if (Gate.on && e.getParseResults() != null && !e.getParseResults().getReader().getString().matches("/?team\\b.*")) ci.cancel();
    }
}
