package dev.neoplex.core.opac;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import xaero.pac.common.claims.player.api.IPlayerChunkClaimAPI;
import xaero.pac.common.server.api.OpenPACServerAPI;
import xaero.pac.common.server.parties.party.api.IServerPartyAPI;

import java.util.UUID;

/** Thin wrapper around the Open Parties and Claims API. Claimed land = safe zone, everything else = plunder zone. */
public final class Opac {

    public static OpenPACServerAPI api(MinecraftServer server) {
        return OpenPACServerAPI.get(server);
    }

    /** Who owns the chunk at pos, or null for wilderness. */
    public static UUID owner(ServerLevel level, BlockPos pos) {
        IPlayerChunkClaimAPI claim = api(level.getServer()).getServerClaimsManager().get(level.dimension().location(), pos);
        return claim == null ? null : claim.getPlayerId();
    }

    public static boolean isSafeZone(ServerLevel level, BlockPos pos) {
        return owner(level, pos) != null;
    }

    /** True on government land (Open Parties and Claims server claims). */
    public static boolean isGovernmentLand(ServerLevel level, BlockPos pos) {
        return xaero.pac.common.server.player.config.PlayerConfig.SERVER_CLAIM_UUID.equals(owner(level, pos));
    }

    public static boolean sameParty(MinecraftServer server, UUID a, UUID b) {
        if (a.equals(b)) return true;
        IServerPartyAPI party = api(server).getPartyManager().getPartyByMember(a);
        return party != null && party.getMemberInfo(b) != null;
    }

    public static int otherPartyMembers(MinecraftServer server, UUID player) {
        IServerPartyAPI party = api(server).getPartyManager().getPartyByMember(player);
        return party == null ? 0 : Math.max(0, party.getMemberCount() - 1);
    }

    /** Chunks the player already owns, across all dimensions. */
    public static int ownedChunks(MinecraftServer server, UUID player) {
        var mgr = api(server).getServerClaimsManager();
        if (!mgr.hasPlayerInfo(player)) return 0;
        return mgr.getPlayerInfo(player).getClaimCount();
    }

    private Opac() {}
}
