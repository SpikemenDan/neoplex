package dev.neoplex.core.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CryingObsidianBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

/** Crying obsidian works in a Nether portal's frame, alone or mixed with obsidian. In every world: a lit portal must never lose its frame. */
@Mixin(CryingObsidianBlock.class)
public abstract class CryingPortalFrameMixin extends Block {
    private CryingPortalFrameMixin(Properties properties) { super(properties); }

    /** NeoForge's own question to a block, asked both when a portal is lit and whenever something next to it changes. */
    @Override
    public boolean isPortalFrame(BlockState state, BlockGetter level, BlockPos pos) { return true; }
}
