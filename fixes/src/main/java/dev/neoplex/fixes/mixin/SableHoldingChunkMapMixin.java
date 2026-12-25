package dev.neoplex.fixes.mixin;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunkMap;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A physics object whose last block breaks is only marked as removed; Sable takes it out of the world on a later tick.
 * Saving or unloading it in between crashes the server with "Body has been removed", so finish the removals first.
 * Both saveAll and the per-tick chunk unloading start with processChanges.
 */
@Mixin(value = SubLevelHoldingChunkMap.class, remap = false)
public abstract class SableHoldingChunkMapMixin {
    @Shadow
    @Final
    private ServerSubLevelContainer container;

    @Inject(method = "processChanges", at = @At("HEAD"))
    private void neoplex$finishRemovals(CallbackInfo ci) {
        // Copied because removing changes the list; Sable's own loop skips the next object after each one it removes.
        for (ServerSubLevel subLevel : List.copyOf(container.getAllSubLevels())) {
            if (subLevel.isRemoved()) container.removeSubLevel(subLevel, SubLevelRemovalReason.REMOVED);
        }
    }
}
