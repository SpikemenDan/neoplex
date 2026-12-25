package dev.neoplex.core.land;

import dev.neoplex.core.Config;
import dev.neoplex.core.opac.Opac;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.claims.player.api.IPlayerChunkClaimAPI;
import xaero.pac.common.server.player.config.api.IPlayerConfigAPI;
import xaero.pac.common.server.player.config.api.PlayerConfigOptions;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Names of lands and one quiet line when a player walks into a different one. A "land" is one owner's claims that share a
 * name (an Open Parties and Claims sub-config). Wilderness is always just "Rogue Lands", so strongholds, buffers and
 * decoy chunks look exactly like any other wild chunk.
 */
public final class LandNames {
    private static final Map<UUID, String> LAST = new HashMap<>();

    /** Called every 10 ticks per player. */
    public static void tick(ServerPlayer p) {
        if (!Config.LAND_TITLES.get()) return;
        IPlayerChunkClaimAPI claim = Opac.api(p.getServer()).getServerClaimsManager().get(p.serverLevel().dimension().location(), p.blockPosition());
        String key = claim == null ? "wild" : claim.getPlayerId() + "#" + claim.getSubConfigIndex();
        String was = LAST.put(p.getUUID(), key);
        if (key.equals(was)) return;
        if (dev.neoplex.core.net.Network.hasDisplay(p)) return; // their corner display shows the change itself
        // Players without Core: one quiet line above the hotbar, no title over the screen
        Component line;
        if (claim == null) {
            line = Component.literal("Rogue Lands").withStyle(ChatFormatting.RED)
                    .append(Component.literal("  ·  " + Config.GRACE_SECONDS.get() + "s grace").withStyle(ChatFormatting.GRAY));
        } else {
            line = Component.literal(name(p.getServer(), claim)).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal("  ·  Safe Zone").withStyle(ChatFormatting.GREEN));
        }
        p.displayClientMessage(line, true);
    }

    public static void forget(UUID id) {
        LAST.remove(id);
    }

    static IPlayerConfigAPI config(MinecraftServer server, IPlayerChunkClaimAPI claim) {
        var configs = Opac.api(server).getPlayerConfigs();
        IPlayerConfigAPI main = isServerClaim(server, claim.getPlayerId()) ? configs.getServerClaimConfig() : configs.getLoadedConfig(claim.getPlayerId());
        if (main == null) return null;
        IPlayerConfigAPI sub = main.getEffectiveSubConfig(claim.getSubConfigIndex());
        return sub == null ? main : sub;
    }

    /** Server (government) claims belong to Open Parties and Claims' fixed server id. */
    static boolean isServerClaim(MinecraftServer server, UUID id) {
        return id.equals(xaero.pac.common.server.player.config.PlayerConfig.SERVER_CLAIM_UUID);
    }

    /** The land's name: its sub-config's claims name, else the owner's claims name, else "<owner>'s land". */
    public static String name(MinecraftServer server, IPlayerChunkClaimAPI claim) {
        IPlayerConfigAPI cfg = config(server, claim);
        String n = cfg == null ? null : cfg.getEffective(PlayerConfigOptions.CLAIMS_NAME);
        if (n != null && !n.isBlank()) return n;
        if (isServerClaim(server, claim.getPlayerId())) return "Government land";
        return ownerName(server, claim.getPlayerId()) + "'s land";
    }

    /** "Name" or "Name of Party" (a party with allies is shown as a nation). */
    public static String owner(MinecraftServer server, UUID id) {
        if (isServerClaim(server, id)) return "the government";
        String who = ownerName(server, id);
        var party = Opac.api(server).getPartyManager().getPartyByMember(id);
        if (party == null) return who;
        String pn = party.getEffectiveName();
        if (pn == null || pn.isBlank()) return who;
        return who + (party.getAllyCount() > 0 ? ", nation of " : ", ") + pn;
    }

    public static String ownerName(MinecraftServer server, UUID id) {
        var info = Opac.api(server).getServerClaimsManager().getPlayerInfo(id);
        String n = info == null ? null : info.getPlayerUsername();
        if (n == null || n.isBlank()) {
            var prof = server.getProfileCache() == null ? null : server.getProfileCache().get(id).orElse(null);
            n = prof == null ? "Someone" : prof.getName();
        }
        return n;
    }

    /** /land name: renames the land you stand in (every chunk of yours that shares its name). */
    public static Component rename(ServerPlayer p, String name) {
        IPlayerChunkClaimAPI claim = Opac.api(p.getServer()).getServerClaimsManager().get(p.serverLevel().dimension().location(), p.blockPosition());
        if (claim == null || !claim.getPlayerId().equals(p.getUUID())) return Component.literal("Stand in your own land to name it.");
        IPlayerConfigAPI cfg = config(p.getServer(), claim);
        if (cfg == null) return Component.literal("Couldn't load your claim settings.");
        var r = cfg.tryToSet(PlayerConfigOptions.CLAIMS_NAME, name);
        if (r != IPlayerConfigAPI.SetResult.SUCCESS) return Component.literal("That name wasn't accepted (" + r.name().toLowerCase(Locale.ROOT) + ").");
        LAST.remove(p.getUUID());
        return Component.literal("This land is now called " + name + ".");
    }

    private LandNames() {}

    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() {
        LAST.clear();
    }
}
