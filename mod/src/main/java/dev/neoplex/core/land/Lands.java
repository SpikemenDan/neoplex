package dev.neoplex.core.land;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.neoplex.core.Theme;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.opac.Opac;
import dev.neoplex.core.rules.StatusService;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import xaero.pac.common.server.claims.player.IServerPlayerClaimInfo;
import xaero.pac.common.server.player.config.PlayerConfig;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigAPI;
import xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions;

import java.util.*;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * A player's lands: their chunks, split into parts with a name each. The parts are Open Parties and Claims sub-claims, the
 * same ones its own screens show, and everything outside one is the main land. Splitting, joining and giving away only
 * move claims from one to another, so no money changes hands and what was paid for a chunk stays with it.
 */
public final class Lands {
    /** The part that's always there, and every part at once. */
    public static final String MAIN = "main", ALL = "all";
    /** How long the other player has to take land they're offered. */
    private static final long OFFER_MS = 120_000;

    public record Land(String id, String name, int chunks) {}

    /** {@code what} is a land's id or "all". The number of chunks is what the other player agreed to. */
    public record Offer(UUID from, UUID to, String what, int chunks, long expires) {}

    private static final Map<UUID, Offer> OFFERS = new HashMap<>(); // keyed by the player giving

    private record Chunk(ResourceLocation dim, ChunkPos pos) {}

    private static PlayerConfig<?> config(MinecraftServer server, UUID owner) {
        return (PlayerConfig<?>) Opac.api(server).getPlayerConfigManager().getLoadedConfig(owner);
    }

    /** The number Open Parties and Claims knows a land by. A claim whose part is gone, or never was, is main land. */
    public static int index(MinecraftServer server, UUID owner, int claimed) {
        var c = config(server, owner);
        return c == null ? -1 : c.getEffectiveSubConfig(claimed).getSubIndex();
    }

    private static String idOf(PlayerConfig<?> c, int claimed) {
        String id = c.getEffectiveSubConfig(claimed).getSubId();
        return id == null ? MAIN : id;
    }

    /** The land called this id, or null. */
    private static PlayerConfig<?> land(PlayerConfig<?> c, String id) { return c.getSubConfig(id); }

    private static String name(MinecraftServer server, UUID owner, PlayerConfig<?> land) {
        String n = land.getEffective(PlayerConfigOptions.CLAIMS_NAME);
        return n == null || n.isBlank() ? LandNames.ownerName(server, owner) + "'s land" : n;
    }

    /** Every land with chunks in it, the main one first. */
    public static List<Land> of(MinecraftServer server, UUID owner) {
        var c = config(server, owner);
        List<Land> out = new ArrayList<>();
        chunks(server, owner).forEach((id, l) -> out.add(new Land(id, name(server, owner, land(c, id)), l.size())));
        out.sort(Comparator.comparing((Land l) -> !l.id.equals(MAIN)).thenComparing(l -> l.name.toLowerCase(Locale.ROOT)));
        return out;
    }

    /** The owner's chunks in every dimension, by the land they're in. */
    private static Map<String, List<Chunk>> chunks(MinecraftServer server, UUID owner) {
        Map<String, List<Chunk>> out = new LinkedHashMap<>();
        var mgr = Opac.api(server).getServerClaimsManager();
        if (!mgr.hasPlayerInfo(owner)) return out;
        var c = config(server, owner);
        mgr.getPlayerInfo(owner).getStream().forEach(dim -> dim.getValue().getStream().forEach(list -> {
            var to = out.computeIfAbsent(idOf(c, list.getClaimState().getSubConfigIndex()), k -> new ArrayList<>());
            list.getStream().forEach(pos -> to.add(new Chunk(dim.getKey(), new ChunkPos(pos.x, pos.z))));
        }));
        return out;
    }

    private static List<Chunk> chunks(MinecraftServer server, UUID owner, String what) {
        var by = chunks(server, owner);
        return what.equals(ALL) ? by.values().stream().flatMap(List::stream).toList() : by.getOrDefault(what, List.of());
    }

    /** Open Parties and Claims is moving this player's claims itself right now. */
    private static boolean busy(MinecraftServer server, UUID owner) {
        return Opac.api(server).getServerClaimsManager().getPlayerInfo(owner) instanceof IServerPlayerClaimInfo<?> i
                && (i.isReplacementInProgress() || i.isTransferInProgress() || i.isAreaClaimTaskInProgress());
    }

    private static final String BUSY = "Your land is still being changed. Try again in a moment.", NONE = "You don't own any of those chunks.",
            BAD_NAME = "A land's name can have letters, numbers, spaces and _'\"!?,-&%*():", GONE = "You don't have that land any more.";

    /** Puts chunks in a land, the owner's or someone else's. What was paid for each stays recorded with the chunk. */
    private static void move(MinecraftServer server, List<Chunk> chunks, UUID to, int land) {
        var mgr = Opac.api(server).getServerClaimsManager();
        Plots.BUSY.set(true);
        try {
            for (Chunk c : chunks) {
                var was = mgr.get(c.dim, c.pos.x, c.pos.z);
                mgr.claim(c.dim, to, land, c.pos.x, c.pos.z, was != null && was.getPlayerId().equals(to) && was.isForceloadable());
            }
        } finally {
            Plots.BUSY.set(false);
            Outskirts.forget();
        }
    }

    /** Which lands these chunks are in, to {@link #tidy} afterwards. */
    static Set<String> touched(MinecraftServer server, UUID owner, ResourceLocation dim, List<ChunkPos> chunks) {
        var c = config(server, owner);
        Set<String> out = new HashSet<>();
        for (ChunkPos p : chunks) {
            var claim = Opac.api(server).getServerClaimsManager().get(dim, p.x, p.z);
            if (claim != null && claim.getPlayerId().equals(owner)) out.add(idOf(c, claim.getSubConfigIndex()));
        }
        return out;
    }

    /** Forgets the lands that just lost their last chunk. */
    static void tidy(MinecraftServer server, UUID owner, Set<String> ids) {
        var left = chunks(server, owner).keySet();
        for (String id : ids) if (!id.equals(MAIN) && !left.contains(id)) config(server, owner).removeSubConfig(id);
    }

    /** A new, empty land with this name, or why there can't be one. */
    private static Object create(MinecraftServer server, UUID owner, String name) {
        var c = config(server, owner);
        if (c.getSubCount() >= c.getSubConfigLimit()) return "You can't have more than " + c.getSubConfigLimit() + " named lands.";
        String base = PlayerConfig.makeSubIdValid(name), id = base;
        for (int n = 2; id.equals(MAIN) || id.equals(ALL) || c.subConfigExists(id); n++) id = base.substring(0, Math.min(base.length(), 12)) + "-" + n;
        // Never number 0: land bought from the menu before Core 0.28 is claimed under it, and would all end up in here
        int[] top = {0};
        var info = Opac.api(server).getServerClaimsManager().getPlayerInfo(owner);
        info.getStream().forEach(dim -> dim.getValue().getStream().forEach(l -> top[0] = Math.max(top[0], l.getClaimState().getSubConfigIndex())));
        c.getSubConfigStream().forEach(s -> top[0] = Math.max(top[0], s.getSubIndex()));
        var land = c.createSubConfig(id, top[0] + 1, true);
        if (land == null) return "Couldn't make that land. Try again in a moment.";
        if (land.tryToSet(PlayerConfigOptions.CLAIMS_NAME, name) == IPlayerConfigAPI.SetResult.SUCCESS) return land;
        c.removeSubConfig(id);
        return BAD_NAME;
    }

    private static String clean(String name) { return name.replaceAll("\\s+", " ").trim(); }

    private static PlayerConfig<?> named(MinecraftServer server, UUID owner, String name) {
        for (Land l : of(server, owner)) if (l.name.equalsIgnoreCase(name)) return land(config(server, owner), l.id);
        return null;
    }

    private static String count(int n) { return n + (n == 1 ? " chunk" : " chunks"); }

    // ---- What players can do ----

    static String split(ServerPlayer p, List<Chunk> picked, String typed) {
        String name = clean(typed);
        if (picked.isEmpty()) return NONE;
        if (busy(p.server, p.getUUID())) return BUSY;
        if (named(p.server, p.getUUID(), name) != null) return "You already have a land called " + name + ".";
        Object made = create(p.server, p.getUUID(), name);
        if (!(made instanceof PlayerConfig<?> land)) return (String) made;
        put(p, picked, land);
        return name + " is its own land now, with " + count(picked.size()) + ".";
    }

    static String join(ServerPlayer p, List<Chunk> picked, String id) {
        var land = land(config(p.server, p.getUUID()), id);
        if (picked.isEmpty()) return NONE;
        if (land == null) return GONE;
        if (busy(p.server, p.getUUID())) return BUSY;
        put(p, picked, land);
        return count(picked.size()) + (picked.size() == 1 ? " is" : " are") + " part of " + name(p.server, p.getUUID(), land) + " now.";
    }

    private static void put(ServerPlayer p, List<Chunk> picked, PlayerConfig<?> land) {
        Set<String> from = new HashSet<>();
        for (Chunk c : picked) from.addAll(touched(p.server, p.getUUID(), c.dim, List.of(c.pos)));
        move(p.server, picked, p.getUUID(), land.getSubIndex());
        tidy(p.server, p.getUUID(), from);
    }

    static String rename(ServerPlayer p, String id, String typed) {
        String name = clean(typed);
        var land = land(config(p.server, p.getUUID()), id);
        if (land == null) return GONE;
        var same = named(p.server, p.getUUID(), name);
        if (same != null && same != land) return "You already have a land called " + name + ".";
        if (land.tryToSet(PlayerConfigOptions.CLAIMS_NAME, name) != IPlayerConfigAPI.SetResult.SUCCESS) return BAD_NAME;
        return "This land is now called " + name + ".";
    }

    /** What giving up a land, or all of them, pays back. */
    public static long refund(MinecraftServer server, UUID owner, String what) {
        long back = 0;
        for (var e : byDimension(chunks(server, owner, what)).entrySet())
            back += Plots.refundFor(server, e.getKey().toString(), e.getValue().stream().map(c -> new long[] {c.x, c.z}).toList());
        return back;
    }

    private static Map<ResourceLocation, List<ChunkPos>> byDimension(List<Chunk> chunks) {
        Map<ResourceLocation, List<ChunkPos>> out = new LinkedHashMap<>();
        for (Chunk c : chunks) out.computeIfAbsent(c.dim, k -> new ArrayList<>()).add(c.pos);
        return out;
    }

    static String giveUp(ServerPlayer p, String what) {
        List<Chunk> all = chunks(p.server, p.getUUID(), what);
        if (all.isEmpty()) return GONE;
        if (busy(p.server, p.getUUID())) return BUSY;
        long back = 0;
        for (var e : byDimension(all).entrySet()) back += Plots.release(p.server, p.getUUID(), e.getKey(), e.getValue(), true);
        return "Gave up " + count(all.size()) + ". It's Rogue Lands again." + (back > 0 ? " Refund: " + Economies.fmt(back) + "." : "");
    }

    // ---- Giving land to another player ----

    /** Land others are offering this player, or null for this one's own offer with {@code mine}. */
    public static List<Offer> offers(UUID to) {
        long now = System.currentTimeMillis();
        OFFERS.values().removeIf(o -> o.expires < now);
        return OFFERS.values().stream().filter(o -> o.to.equals(to)).toList();
    }

    public static Offer offerFrom(UUID from) {
        Offer o = OFFERS.get(from);
        return o == null || o.expires < System.currentTimeMillis() ? null : o;
    }

    public static String called(MinecraftServer server, Offer o) { return called(server, o.from, o.what); }

    private static String called(MinecraftServer server, UUID owner, String what) {
        var land = what.equals(ALL) ? null : land(config(server, owner), what);
        return land == null ? "all their land" : name(server, owner, land);
    }

    static String offer(ServerPlayer p, String what, ServerPlayer to) {
        if (to == p) return "That's you.";
        int n = chunks(p.server, p.getUUID(), what).size();
        if (n == 0) return GONE;
        String who = to.getGameProfile().getName(), me = p.getGameProfile().getName(), why = cantTake(p.server, to, chunks(p.server, p.getUUID(), what));
        if (why != null) return why;
        OFFERS.put(p.getUUID(), new Offer(p.getUUID(), to.getUUID(), what, n, System.currentTimeMillis() + OFFER_MS));
        long fee = dailyFee(p.server, to.getUUID(), n);
        to.sendSystemMessage(Theme.msg(me + " wants to give you " + called(p.server, p.getUUID(), what) + ", " + count(n) + "." + (fee > 0 ? " As a Drifter you'd pay " + Economies.fmt(fee) + " a day for it." : "") + " ")
                .append(answer("[Take It]", "/land take " + me)).append(" ").append(answer("[Decline]", "/land decline " + me)));
        return who + " has 2 minutes to take it.";
    }

    private static Component answer(String label, String command) {
        return Component.literal(label).withStyle(s -> s.withColor(Theme.ORANGE).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
    }

    /** The same limits as buying this land: warrants, and how many chunks a player may have. */
    private static String cantTake(MinecraftServer server, ServerPlayer to, List<Chunk> chunks) {
        UUID id = to.getUUID();
        String who = to.getGameProfile().getName();
        var mgr = Opac.api(server).getServerClaimsManager();
        if (busy(server, id)) return who + "'s land is still being changed. Try again in a moment.";
        if (Opac.ownedChunks(server, id) + chunks.size() > mgr.getPlayerFullClaimLimit(id)) return who + " can't have that many chunks.";
        if (LandRules.needsLandWarrant(server, id) && LandRules.warrantChunksLeft(server, id, LandRules.LAND_WARRANT) < chunks.size()) return who + " is a Drifter and needs a land warrant for that.";
        for (var e : byDimension(chunks).entrySet())
            if (LandRules.needsWarrant(e.getKey().toString()) && LandRules.warrantChunksLeft(server, id, e.getKey().toString()) < e.getValue().size()) return who + " needs a government warrant for land there.";
        return null;
    }

    static String take(ServerPlayer p, ServerPlayer from) {
        Offer o = offerFrom(from.getUUID());
        String who = from.getGameProfile().getName(), me = p.getGameProfile().getName();
        if (o == null || !o.to.equals(p.getUUID())) return who + " isn't offering you land.";
        OFFERS.remove(from.getUUID());
        var given = o.what.equals(ALL) ? chunks(p.server, from.getUUID()) : Map.of(o.what, chunks(p.server, from.getUUID(), o.what));
        List<Chunk> all = given.values().stream().flatMap(List::stream).toList();
        if (all.size() != o.chunks) return who + "'s land changed since they offered it. Ask them again.";
        if (busy(p.server, from.getUUID())) return who + "'s land is still being changed. Try again in a moment.";
        String why = cantTake(p.server, p, all);
        if (why != null) return why;
        String called = called(p.server, o);
        given.forEach((id, chunks) -> move(p.server, chunks, p.getUUID(), place(p, land(config(p.server, from.getUUID()), id)).getSubIndex()));
        tidy(p.server, from.getUUID(), given.keySet());
        useWarrants(p.server, p.getUUID(), all);
        Warehouse.log(p.server, "[land] " + who + " gave " + me + " " + called + ", " + count(all.size()));
        from.sendSystemMessage(Theme.msg(me + " took " + (o.what.equals(ALL) ? "all your land" : called) + "."));
        return "You own " + count(all.size()) + " more now.";
    }

    /** Where given land goes: a land with its name, or the main one when it has none of its own. */
    private static PlayerConfig<?> place(ServerPlayer p, PlayerConfig<?> was) {
        var c = config(p.server, p.getUUID());
        String name = was.getEffective(PlayerConfigOptions.CLAIMS_NAME);
        if (name == null || name.isBlank()) return c;
        var same = named(p.server, p.getUUID(), name);
        return same != null ? same : create(p.server, p.getUUID(), name) instanceof PlayerConfig<?> made ? made : c;
    }

    private static void useWarrants(MinecraftServer server, UUID id, List<Chunk> chunks) {
        PPData d = PPData.get(server);
        if (LandRules.needsLandWarrant(server, id)) d.warrants.computeIfAbsent(id, k -> new HashMap<>()).merge(LandRules.LAND_WARRANT, -chunks.size(), Integer::sum);
        for (var e : byDimension(chunks).entrySet())
            if (LandRules.needsWarrant(e.getKey().toString())) d.warrants.computeIfAbsent(id, k -> new HashMap<>()).merge(e.getKey().toString(), -e.getValue().size(), Integer::sum);
        d.setDirty();
    }

    static String decline(ServerPlayer p, ServerPlayer from) {
        Offer o = offerFrom(from.getUUID());
        if (o == null || !o.to.equals(p.getUUID())) return from.getGameProfile().getName() + " isn't offering you land.";
        OFFERS.remove(from.getUUID());
        from.sendSystemMessage(Theme.msg(p.getGameProfile().getName() + " didn't take your land."));
        return "You didn't take it.";
    }

    /** What a Drifter pays each day for this many chunks, or 0. */
    public static long dailyFee(MinecraftServer server, UUID id, int chunks) {
        return StatusService.status(server, id) == Status.PLUNDERER ? LandRules.plundererFee(server) * chunks : 0;
    }

    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() { OFFERS.clear(); }

    // ---- /land split, join, rename, giveup, give, take, decline ----

    private interface Act { String run(ServerPlayer p) throws CommandSyntaxException; }

    private static int act(CommandContext<CommandSourceStack> c, Act act) throws CommandSyntaxException {
        c.getSource().sendSystemMessage(Theme.msg(act.run(c.getSource().getPlayerOrException())));
        return 1;
    }

    /** The player's own chunks: those picked on the map, or the one they stand in. */
    private static List<Chunk> own(ServerPlayer p, boolean picked) {
        ResourceLocation dim = p.serverLevel().dimension().location();
        if (picked) return Plots.picked(p, "menu", true).stream().map(x -> new Chunk(dim, new ChunkPos((int) x[0], (int) x[1]))).toList();
        return p.getUUID().equals(Opac.owner(p.serverLevel(), p.blockPosition())) ? List.of(new Chunk(dim, p.chunkPosition())) : List.of();
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> land) {
        var split = literal("split");
        var join = literal("join");
        for (boolean picked : new boolean[] {true, false}) {
            split.then(literal(picked ? "picked" : "here").then(argument("name", StringArgumentType.greedyString())
                    .executes(c -> act(c, p -> split(p, own(p, picked), StringArgumentType.getString(c, "name"))))));
            join.then(literal(picked ? "picked" : "here").then(which(false).executes(c -> act(c, p -> join(p, own(p, picked), StringArgumentType.getString(c, "land"))))));
        }
        land.then(split).then(join)
                .then(literal("rename").then(which(false).then(argument("name", StringArgumentType.greedyString())
                        .executes(c -> act(c, p -> rename(p, StringArgumentType.getString(c, "land"), StringArgumentType.getString(c, "name")))))))
                .then(literal("giveup").then(which(true).executes(c -> act(c, p -> giveUp(p, StringArgumentType.getString(c, "land"))))))
                .then(literal("give").then(which(true).then(argument("player", EntityArgument.player())
                        .executes(c -> act(c, p -> offer(p, StringArgumentType.getString(c, "land"), EntityArgument.getPlayer(c, "player")))))))
                .then(literal("take").then(argument("player", EntityArgument.player()).executes(c -> act(c, p -> take(p, EntityArgument.getPlayer(c, "player"))))))
                .then(literal("decline").then(argument("player", EntityArgument.player()).executes(c -> act(c, p -> decline(p, EntityArgument.getPlayer(c, "player"))))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> which(boolean all) {
        return argument("land", StringArgumentType.word()).suggests((c, b) -> {
            ServerPlayer p = c.getSource().getPlayer();
            List<String> ids = new ArrayList<>(p == null ? List.of() : of(p.server, p.getUUID()).stream().map(Land::id).toList());
            if (all) ids.add(ALL);
            return SharedSuggestionProvider.suggest(ids, b);
        });
    }

    private Lands() {}
}
