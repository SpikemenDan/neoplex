package dev.neoplex.core.land;

import dev.neoplex.core.Config;
import dev.neoplex.core.opac.Opac;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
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
 * Names of lands and a title when a player walks into a different one. A "land" is one owner's claims that share a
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
        Component title, subtitle;
        if (claim == null) {
            title = Component.literal("Rogue Lands").withStyle(ChatFormatting.RED);
            subtitle = Component.literal("Unclaimed").withStyle(ChatFormatting.GRAY).append(Component.literal(" · ").withStyle(dev.neoplex.core.Theme.ACCENT)).append(Component.literal("anything goes").withStyle(ChatFormatting.GRAY));
        } else {
            title = Component.literal(name(p.getServer(), claim)).withStyle(ChatFormatting.WHITE);
            subtitle = Component.literal("Safe zone").withStyle(ChatFormatting.GREEN).append(Component.literal(" · ").withStyle(dev.neoplex.core.Theme.ACCENT)).append(Component.literal(owner(p.getServer(), claim.getPlayerId())).withStyle(ChatFormatting.GRAY));
        }
        p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 40, 10));
        p.connection.send(new ClientboundSetTitleTextPacket(title));
        p.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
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
    static String owner(MinecraftServer server, UUID id) {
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

    /** /land section: moves the chunk you stand in into a separately named section (created if new). */
    public static Component section(ServerPlayer p, String name) {
        var server = p.getServer();
        var mgr = Opac.api(server).getServerClaimsManager();
        var dim = p.serverLevel().dimension().location();
        var pos = p.chunkPosition();
        IPlayerChunkClaimAPI claim = mgr.get(dim, pos);
        if (claim == null || !claim.getPlayerId().equals(p.getUUID())) return Component.literal("Stand in your own land to make a section.");
        IPlayerConfigAPI main = Opac.api(server).getPlayerConfigs().getLoadedConfig(p.getUUID());
        String id = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        if (id.length() > 16) id = id.substring(0, 16);
        if (id.isEmpty()) return Component.literal("Pick a name with letters or numbers.");
        IPlayerConfigAPI sub = main.getSubConfig(id);
        if (sub == null) {
            if (main.getSubCount() >= main.getSubConfigLimit()) return Component.literal("You have the most named sections allowed.");
            sub = main.createSubConfig(id);
            if (sub == null) return Component.literal("Couldn't create that section.");
        }
        sub.tryToSet(PlayerConfigOptions.CLAIMS_NAME, name);
        mgr.claim(dim, p.getUUID(), sub.getSubIndex(), pos.x, pos.z, claim.isForceloadable());
        LAST.remove(p.getUUID());
        return Component.literal("This chunk is now part of " + name + ". Run it in other chunks to add them.");
    }

    private LandNames() {}
}
