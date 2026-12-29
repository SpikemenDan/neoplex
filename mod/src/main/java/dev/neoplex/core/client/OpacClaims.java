package dev.neoplex.core.client;

import net.minecraft.client.Minecraft;

/** Kept apart so the game never loads Open Parties and Claims' classes when that mod isn't installed. */
final class OpacClaims {
    static boolean claimed(Minecraft mc, int cx, int cz) {
        return xaero.pac.client.api.OpenPACClientAPI.get().getClaimsManager().get(mc.level.dimension().location(), cx, cz) != null;
    }

    private OpacClaims() {}
}
