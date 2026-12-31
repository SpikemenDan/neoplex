package dev.neoplex.core.mixin;

import dev.ithundxr.createnumismatics.content.depositor.AbstractDepositorBlockEntity;
import dev.ithundxr.createnumismatics.content.vendor.VendorBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.UUID;

/** Whose shop or depositor it is, for their money log. */
@Mixin(value = {VendorBlockEntity.class, AbstractDepositorBlockEntity.class}, remap = false)
public interface NumismaticsShopOwnerAccess {
    @Accessor("owner") UUID neoplex$owner();
}
