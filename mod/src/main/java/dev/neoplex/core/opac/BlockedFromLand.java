package dev.neoplex.core.opac;

import dev.neoplex.core.Gate;
import dev.neoplex.core.land.LandAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import xaero.pac.common.server.claims.protection.override.api.ChunkAccessOverride;
import xaero.pac.common.server.claims.protection.override.api.ChunkAccessOverrideType;
import xaero.pac.common.server.claims.protection.override.api.IChunkAccessOverriderAPI;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigAPI;

import java.util.UUID;

/** Players an owner blocked never have full access to that land, not even on the owner's team or when it's open to everyone. Some government land is for its staff alone. */
public final class BlockedFromLand implements IChunkAccessOverriderAPI {
    private static final ChunkAccessOverride PASS = new ChunkAccessOverride(ChunkAccessOverrideType.PASS), PROTECT = new ChunkAccessOverride(ChunkAccessOverrideType.PROTECT);

    @Override
    public String getName() { return "neoplexcore:blocked"; }

    @Override
    public ChunkAccessOverride overrideChunkAccess(ResourceLocation dim, int x, int z, IPlayerConfigAPI claim, Entity accessor, UUID accessorId, MinecraftServer server, ChunkAccessOverride current) {
        return Gate.on && (LandAccess.isBlocked(claim, accessor, accessorId) || LandAccess.noBuilding(server, claim, dim, x, z, accessor, accessorId)) ? PROTECT : PASS;
    }
}
