package dev.neoplex.core.land;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.neoplex.core.Theme;
import dev.neoplex.core.opac.Opac;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.claims.result.api.ClaimResult;
import xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** Chunks of a player's land that stay loaded: Open Parties and Claims keeps the list and the limit, this makes it easy to change from the menu. */
public final class KeepLoaded {
    public record Spot(ResourceLocation dim, int x, int z) {}

    /** What the player has marked to stay loaded. */
    public static List<Spot> of(MinecraftServer server, UUID owner) {
        List<Spot> out = new ArrayList<>();
        var mgr = Opac.api(server).getServerClaimsManager();
        if (mgr.hasPlayerInfo(owner)) mgr.getPlayerInfo(owner).getStream().forEach(dim -> dim.getValue().getStream().forEach(list -> {
            if (list.getClaimState().isForceloadable()) list.getStream().forEach(c -> out.add(new Spot(dim.getKey(), c.x, c.z)));
        }));
        return out;
    }

    public static int limit(ServerPlayer p) { return Opac.api(p.server).getServerClaimsManager().getPlayerFullForceloadLimit(p); }

    /** Do they stay loaded while the owner is away too? */
    public static boolean whileAway(ServerPlayer p) {
        return Opac.api(p.server).getPlayerConfigManager().getLoadedConfig(p.getUUID()).getEffective(PlayerConfigOptions.OFFLINE_FORCELOAD);
    }

    private static boolean marked(ServerPlayer p, Spot s) {
        var c = Opac.api(p.server).getServerClaimsManager().get(s.dim, s.x, s.z);
        return c != null && c.getPlayerId().equals(p.getUUID()) && c.isForceloadable();
    }

    private static String load(ServerPlayer p, List<Spot> spots) {
        var mgr = Opac.api(p.server).getServerClaimsManager();
        List<Spot> add = spots.stream().filter(s -> !marked(p, s)).toList();
        if (add.isEmpty()) return spots.isEmpty() ? "You don't own any of those chunks." : "Those already stay loaded.";
        if (!Opac.api(p.server).getPlayerConfigManager().getLoadedConfig(p.getUUID()).getEffective(PlayerConfigOptions.ALLOWED_TO_ADD_FORCELOADS)) return "You can't keep chunks loaded on this server.";
        int max = limit(p);
        if (max <= 0) return "Free chunk loading is disabled on this server. Use a Create: Power Loader instead.";
        int room = max - of(p.server, p.getUUID()).size();
        if (add.size() > room) return room <= 0 ? "You already keep " + count(max) + " loaded, the most you can." : "You can keep only " + count(room) + " more loaded.";
        int done = 0;
        ClaimResult.Type why = null;
        for (Spot s : add) {
            var r = mgr.tryToForceload(s.dim, p.getUUID(), p.chunkPosition().x, p.chunkPosition().z, s.x, s.z, true, false).getResultType();
            if (r.success) done++; else why = r;
        }
        if (done == add.size()) return count(done) + (done == 1 ? " stays" : " stay") + " loaded now.";
        return (done == 0 ? "Nothing changed. " : "Only " + count(done) + " stayed. ") + (why == ClaimResult.Type.TOO_FAR ? "Stand closer to the rest." : "Try again in a moment.");
    }

    private static String unload(ServerPlayer p, List<Spot> spots) {
        var mgr = Opac.api(p.server).getServerClaimsManager();
        int done = 0;
        for (Spot s : spots) if (marked(p, s) && mgr.tryToForceload(s.dim, p.getUUID(), s.x, s.z, s.x, s.z, false, false).getResultType().success) done++;
        return done == 0 ? "None of those stay loaded." : count(done) + (done == 1 ? " doesn't" : " don't") + " stay loaded any more.";
    }

    private static String count(int n) { return n + (n == 1 ? " chunk" : " chunks"); }

    /** "menu" (picked on the Land map), "here", "all" (what's marked now), or "x,z x,z ...", after a dimension when it's another one. */
    private static List<Spot> spots(ServerPlayer p, String what) {
        what = what.trim();
        if (what.equals("all")) return of(p.server, p.getUUID());
        ResourceLocation dim = p.serverLevel().dimension().location();
        int gap = what.indexOf(' ');
        if (gap > 0 && what.substring(0, gap).contains(":")) {
            ResourceLocation other = ResourceLocation.tryParse(what.substring(0, gap));
            if (other != null) { dim = other; what = what.substring(gap + 1); }
        }
        List<long[]> cs = what.equals("here") ? List.of(new long[] {p.chunkPosition().x, p.chunkPosition().z}) : Plots.picked(p, what, true);
        List<Spot> out = new ArrayList<>();
        for (long[] c : cs) {
            var claim = Opac.api(p.server).getServerClaimsManager().get(dim, (int) c[0], (int) c[1]);
            if (claim != null && claim.getPlayerId().equals(p.getUUID())) out.add(new Spot(dim, (int) c[0], (int) c[1]));
        }
        return out;
    }

    /** /land load and /land unload */
    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> land) {
        land.then(literal("load").then(argument("chunks", StringArgumentType.greedyString()).executes(c -> run(c, true))));
        land.then(literal("unload").then(argument("chunks", StringArgumentType.greedyString()).executes(c -> run(c, false))));
    }

    private static int run(CommandContext<CommandSourceStack> c, boolean on) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        var spots = spots(p, StringArgumentType.getString(c, "chunks"));
        c.getSource().sendSystemMessage(Theme.msg(on ? load(p, spots) : unload(p, spots)));
        return 1;
    }

    private KeepLoaded() {}
}
