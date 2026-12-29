package dev.neoplex.core.client;

import net.minecraft.client.Minecraft;

/** Kept apart so the game never loads Open Parties and Claims' classes when that mod isn't installed. */
final class OpacClaims {
    /** 0 for land nobody claimed, 1 for a player's Safe Zone, 2 for government land. */
    static int kind(Minecraft mc, int cx, int cz) {
        var c = xaero.pac.client.api.OpenPACClientAPI.get().getClaimsManager().get(mc.level.dimension().location(), cx, cz);
        if (c == null) return 0;
        return xaero.pac.common.server.player.config.PlayerConfig.SERVER_CLAIM_UUID.equals(c.getPlayerId()) ? 2 : 1;
    }

    private OpacClaims() {}
}
