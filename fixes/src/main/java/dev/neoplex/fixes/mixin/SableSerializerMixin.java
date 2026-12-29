package dev.neoplex.fixes.mixin;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Last line of defence for "Body has been removed" while saving: if a physics object's body is already gone
 * (by any route the other fixes don't catch), save the object without its speed instead of crashing the game.
 * Its blocks, position and everything else are still saved.
 */
@Mixin(value = SubLevelSerializer.class, remap = false)
public abstract class SableSerializerMixin {
    @Redirect(method = "serialize", at = @At(value = "INVOKE",
            target = "Ldev/ryanhcode/sable/api/physics/handle/RigidBodyHandle;of(Ldev/ryanhcode/sable/sublevel/ServerSubLevel;)Ldev/ryanhcode/sable/api/physics/handle/RigidBodyHandle;"))
    private static RigidBodyHandle neoplex$onlyLiveBodies(ServerSubLevel subLevel) {
        RigidBodyHandle handle = RigidBodyHandle.of(subLevel);
        return handle != null && handle.isValid() ? handle : null;
    }
}
