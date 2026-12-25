package dev.neoplex.core.mixin.recruits;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the recruit screen move its slots. Only where they're drawn changes, so the server doesn't notice. */
@Mixin(Slot.class)
public interface SlotAccessor {
    @Mutable @Final @Accessor("x") void neoplex$setX(int x);
    @Mutable @Final @Accessor("y") void neoplex$setY(int y);
}
