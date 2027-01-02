package dev.neoplex.core.land;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.neoplex.core.Theme;
import dev.neoplex.core.building.Buildings;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.opac.Opac;
import dev.neoplex.core.rules.LandLevel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import xaero.pac.common.claims.player.mode.api.ClaimingModes;
import xaero.pac.common.server.player.config.IPlayerConfig;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigAPI;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigOptionSpecAPI;
import xaero.pac.common.server.player.config.group.custom.api.ICustomPlayerConfigGroupAPI;
import xaero.pac.common.server.player.data.api.ServerPlayerDataAPI;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Who can do what on a player's land, or on the government's. Everything is kept in the owner's Open Parties and Claims
 * settings: what's allowed in its exception options, friends and blocked players in two player groups. Its groups can only
 * let people in, so {@link #isBlocked} keeps blocked players out, from a chunk access rule and OpacBlockedMixin.
 */
public final class LandAccess {
    /** The player groups, as they show in the Open Parties and Claims settings. */
    static final String FRIENDS = "Friends", BLOCKED = "Blocked";
    private static final int MAX_PLAYERS = 64; // both lists share the 256 places a player's groups have

    /** Things to allow. Building is full access; the others open only their own blocks and animals. */
    public enum What {
        BUILD("build", "Build and Break", "minecraft:grass_block", "claims.protection.exceptions.fullAccess"),
        CHESTS("chests", "Open Chests", "minecraft:chest", use("Chests"), use("Barrels"), use("Shulker_Boxes"), use("Mod_Storage"), use("Hoppers"), use("Dispenser-like"), use("Furnaces")),
        DOORS("doors", "Doors and Buttons", "minecraft:oak_door", use("Doors"), use("Controls"), "claims.protection.exceptions.platesByPlayers"),
        PORTALS("portals", "Use Portals", "minecraft:obsidian", "claims.protection.exceptions.netherPortalsPlayers"),
        CROPS("crops", "Harvest Crops", "minecraft:wheat", use("Crops"), "claims.protection.exceptions.groups.block.break.Crops"),
        ANIMALS("animals", "Animals and Villagers", "minecraft:egg", "claims.protection.exceptions.groups.entity.anyItemInteract.Livestock", "claims.protection.exceptions.groups.entity.interact.Traders");

        public final String word, label, icon;
        final String[] options;

        What(String word, String label, String icon, String... options) {
            this.word = word;
            this.label = label;
            this.icon = icon;
            this.options = options;
        }

        private static String use(String group) { return "claims.protection.exceptions.groups.block.interact." + group; }
    }

    private static IPlayerConfigAPI config(MinecraftServer server, UUID owner) { return Opac.api(server).getPlayerConfigManager().getLoadedConfig(owner); }

    static final String NOT_YOURS = "Only officials who can buy government land can change this.";

    public static boolean isGov(UUID owner) { return Outskirts.GOVERNMENT.equals(owner); }

    /** What a level is called: on government land, what's closed to others is still open to its officials and employees. */
    public static String label(UUID owner, LandLevel l) { return l == LandLevel.ONLY_ME && isGov(owner) ? "Government" : l.label; }

    /** The levels to choose from while building is at this level. */
    public static List<LandLevel> choices(UUID owner, What what, LandLevel build) {
        LandLevel from = what == What.BUILD || build == null ? LandLevel.ONLY_ME : build;
        return isGov(owner) ? LandLevel.forGovernment(what == What.BUILD, from) : LandLevel.from(from);
    }

    /** The settings behind one row that this server has and lets players change. */
    private static List<IPlayerConfigOptionSpecAPI<String>> options(MinecraftServer server, What what) {
        List<IPlayerConfigOptionSpecAPI<String>> out = new ArrayList<>();
        for (String id : what.options) {
            var o = option(server, id);
            if (o != null) out.add(o);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static IPlayerConfigOptionSpecAPI<String> option(MinecraftServer server, String id) {
        var o = Opac.api(server).getPlayerConfigManager().getOptionForId(id);
        return o != null && o.getType() == String.class ? (IPlayerConfigOptionSpecAPI<String>) o : null;
    }

    /** Who can do this on the owner's land, or null when it was set to something else in the Open Parties and Claims settings. */
    public static LandLevel level(MinecraftServer server, UUID owner, What what) {
        IPlayerConfigAPI c = config(server, owner);
        LandLevel found = null;
        for (var o : options(server, what)) {
            LandLevel l = switch (c.getEffective(o)) {
                case "N" -> LandLevel.ONLY_ME;
                case "P" -> isGov(owner) ? LandLevel.ONLY_ME : LandLevel.TEAM;
                case FRIENDS -> LandLevel.FRIENDS;
                case "E" -> LandLevel.EVERYONE;
                default -> null;
            };
            if (l == null || found != null && l != found) return null;
            found = l;
        }
        return found == null ? LandLevel.ONLY_ME : found;
    }

    /** Null keeps meaning "something else"; otherwise the level that really counts beside the building one. */
    public static LandLevel effective(MinecraftServer server, UUID owner, What what) {
        LandLevel l = level(server, owner, what);
        if (what == What.BUILD || l == null) return l;
        LandLevel build = level(server, owner, What.BUILD);
        return build == null ? l : l.with(build);
    }

    static String set(ServerPlayer p, UUID owner, What what, LandLevel level) {
        IPlayerConfigAPI c = config(p.server, owner);
        String value = switch (level) {
            case ONLY_ME -> "N";
            case TEAM -> "P";
            case EVERYONE -> "E";
            case FRIENDS -> group(c, FRIENDS) == null ? null : FRIENDS;
        };
        boolean any = false;
        if (value != null)
            for (var o : options(p.server, what)) any |= c.tryToSet(o, value) == IPlayerConfigAPI.SetResult.SUCCESS;
        if (!any) return "This server doesn't let players change that.";
        log(p, owner, "set " + what.label + " to " + label(owner, level));
        LandLevel now = effective(p.server, owner, what);
        if (now != null && now != level) return what.label + ": " + label(owner, now) + ", like Build and Break.";
        return what.label + ": " + label(owner, level) + ".";
    }

    /** Government land is everyone's business, so its changes go in the government's log. */
    private static void log(ServerPlayer p, UUID owner, String what) {
        if (isGov(owner)) Warehouse.log(p.server, "[gov land] " + p.getGameProfile().getName() + " " + what);
    }

    /** One of the two player groups, made when it's first needed. Null when the player's group limit is reached. */
    private static ICustomPlayerConfigGroupAPI group(IPlayerConfigAPI c, String id) {
        var groups = c.getPlayerGroups();
        var g = groups.getCustom(id);
        if (g == null) g = groups.addCustomLimited(id).left().orElse(null);
        if (g != null && id.equals(FRIENDS) && !isGov(c.getPlayerId())) {
            if (!g.groupIdIsIncluded("P")) g.includeGroup("P"); // friends always include the team
            if (!g.groupIdIsIncluded("A")) g.includeGroup("A"); // and the team's allies
        }
        return g;
    }

    /** Ensures all claims (default config, existing players, and government land) allow or block hostile mob spawns. */
    public static void applySafeZoneHostileMobs(MinecraftServer server, boolean allow) {
        String val = allow ? "E" : "N";
        var mgr = Opac.api(server).getPlayerConfigManager();
        var nat = option(server, "claims.protection.exceptions.naturalSpawnHostile");
        var spw = option(server, "claims.protection.exceptions.spawnersHostile");
        if (nat == null && spw == null) return;
        var def = mgr.getDefaultConfig();
        if (nat != null) def.tryToSet(nat, val);
        if (spw != null) def.tryToSet(spw, val);
        var srv = mgr.getLoadedConfig(Outskirts.GOVERNMENT);
        if (nat != null) srv.tryToSet(nat, val);
        if (spw != null) srv.tryToSet(spw, val);
        for (UUID id : PPData.get(server).players.keySet()) {
            var cfg = mgr.getLoadedConfig(id);
            if (nat != null) cfg.tryToSet(nat, val);
            if (spw != null) cfg.tryToSet(spw, val);
        }
    }

    /** One-time switch: sets Use Portals to My Team ("P") for the default config and all existing player claims. */
    public static void migratePortalsToTeam(MinecraftServer server) {
        var opt = option(server, "claims.protection.exceptions.netherPortalsPlayers");
        if (opt == null) return;
        var mgr = Opac.api(server).getPlayerConfigManager();
        mgr.getDefaultConfig().tryToSet(opt, "P");
        for (UUID id : PPData.get(server).players.keySet()) {
            mgr.getLoadedConfig(id).tryToSet(opt, "P");
        }
    }

    public record Listed(UUID id, String name) {}

    private static List<Listed> listed(MinecraftServer server, UUID owner, String group) {
        var g = config(server, owner).getPlayerGroups().getCustom(group);
        if (g == null) return List.of();
        return g.getDirectMembers().stream().map(m -> new Listed(m.getId(), m.getDisplayName()))
                .sorted(java.util.Comparator.comparing(m -> m.name().toLowerCase(java.util.Locale.ROOT))).toList();
    }

    public static List<Listed> friends(MinecraftServer server, UUID owner) { return listed(server, owner, FRIENDS); }

    public static List<Listed> blocked(MinecraftServer server, UUID owner) { return listed(server, owner, BLOCKED); }

    static String add(ServerPlayer p, UUID owner, String name, boolean block) {
        UUID who = Teams.known(p.server, name);
        if (who == null) who = whitelistId(p.server, name);
        if (who == null) return "Nobody called " + name + " has played here.";
        if (who.equals(p.getUUID())) return "That's you.";
        String real = Teams.nameOf(p.server, who);
        if (real == null || real.isEmpty()) real = name;
        if (isGov(owner) && Government.works(p.server, who)) return real + " already works for the government.";
        IPlayerConfigAPI c = config(p.server, owner);
        var to = group(c, block ? BLOCKED : FRIENDS);
        if (to == null) return "You have too many player groups in the Open Parties and Claims settings.";
        if (to.playerIdIsIncluded(who)) return real + (block ? " is already blocked." : " is already a friend.");
        if (to.getDirectMembers().size() >= MAX_PLAYERS || to.includeMemberLimited(who, real).right().isPresent()) return "Your list is full.";
        var from = c.getPlayerGroups().getCustom(block ? FRIENDS : BLOCKED);
        if (from != null && from.playerIdIsIncluded(who)) from.excludeMember(who, real); // on one list at a time
        log(p, owner, block ? "blocked " + real : "added " + real + " as a friend");
        String land = isGov(owner) ? "government land." : "your land.";
        return block ? "Blocked " + real + " from " + land : real + " is now a friend on " + land;
    }

    static String take(ServerPlayer p, UUID owner, String name, boolean block) {
        var g = config(p.server, owner).getPlayerGroups().getCustom(block ? BLOCKED : FRIENDS);
        var m = g == null ? null : g.getDirectMembers().stream().filter(x -> x.getDisplayName().equalsIgnoreCase(name)).findFirst().orElse(null);
        if (m == null || g.excludeMember(m).isPresent()) return name + (block ? " isn't blocked." : " isn't on the friends list.");
        log(p, owner, (block ? "unblocked " : "removed friend ") + m.getDisplayName());
        return block ? "Unblocked " + m.getDisplayName() + "." : "Removed " + m.getDisplayName() + " from the friends list.";
    }

    /** Government chunks that only its staff can build in or open things in, whatever its land access says. */
    static boolean staffOnly(MinecraftServer server, ResourceLocation dim, int cx, int cz) {
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        if (level == null) return true;
        if (Buildings.overlapsChunk(server, dim.toString(), cx, cz) || GovLand.holdsGovernmentStorage(server, level, cx, cz)) return true;
        for (String k : PPData.get(server).atms.keySet()) {
            BlockPos at = k.startsWith(dim + "|") ? Warehouse.pos(k) : null;
            if (at != null && at.getX() >> 4 == cx && at.getZ() >> 4 == cz) return true;
        }
        return false;
    }

    /** Building is open to others on this government land, but not in this chunk (staff and officials are always allowed). */
    public static boolean noBuilding(MinecraftServer server, IPlayerConfigAPI claim, ResourceLocation dim, int cx, int cz, Entity accessor, UUID accessorId) {
        if (claim == null || !isGov(claim.getPlayerId()) || isGov(accessorId)) return false;
        UUID who = accessor != null ? accessor.getUUID() : accessorId;
        if (who != null && Government.works(server, who)) return false;
        var full = option(server, What.BUILD.options[0]);
        if (full == null || claim.getEffective(full).equals("N") || claim.getEffective(full).equals("P")) return false; // nobody new gets in
        return !actsAsServer(accessor) && staffOnly(server, dim, cx, cz);
    }

    /** Containers are open to others on this government land, but not inside this building/vault/ATM chunk (staff and officials are always allowed). */
    public static boolean noOpening(IPlayerConfigAPI claim, IPlayerConfigOptionSpecAPI<String> option, ResourceLocation dim, BlockPos pos) {
        return noOpening(claim, option, dim, pos, null, null);
    }

    public static boolean noOpening(IPlayerConfigAPI claim, IPlayerConfigOptionSpecAPI<String> option, ResourceLocation dim, BlockPos pos, Entity accessor, UUID accessorId) {
        if (claim == null || !isGov(claim.getPlayerId())) return false;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return false;
        UUID who = accessor != null ? accessor.getUUID() : accessorId;
        if (who != null && Government.works(server, who)) return false;
        String whoSetting = claim.getEffective(option);
        if (whoSetting.equals("N") || whoSetting.equals("P") || !options(server, What.CHESTS).contains(option)) return false;
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        if (level == null || Buildings.at(server, level, pos) != null) return true;
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        if (GovLand.holdsGovernmentStorage(server, level, cx, cz)) return true;
        for (String k : PPData.get(server).atms.keySet()) {
            BlockPos at = k.startsWith(dim + "|") ? Warehouse.pos(k) : null;
            if (at != null && at.getX() >> 4 == cx && at.getZ() >> 4 == cz) return true;
        }
        return false;
    }

    /** An admin in one of the Open Parties and Claims admin modes. */
    private static boolean actsAsServer(Entity accessor) {
        if (!(accessor instanceof ServerPlayer p)) return false;
        var d = ServerPlayerDataAPI.from(p);
        return d.isClaimsAdminMode() || p.hasPermissions(2) && d.getClaimingMode() == ClaimingModes.SERVER;
    }

    /** Did the owner of these settings block this player? */
    public static boolean isBlocked(IPlayerConfigAPI claim, Entity accessor, UUID accessorId) {
        if (claim == null || claim.getPlayerId() == null || !(claim instanceof IPlayerConfig c)) return false;
        UUID who = accessor != null ? accessor.getUUID() : accessorId;
        if (who == null) return false;
        var g = c.getMain().getPlayerGroups().getCustom(BLOCKED);
        if (g == null || !g.playerIdIsIncluded(who)) return false;
        if (isGov(claim.getPlayerId()) && accessor != null && Government.works(accessor.getServer(), who)) return false; // hired after they were blocked
        return !(accessor instanceof ServerPlayer p) || !ServerPlayerDataAPI.from(p).isClaimsAdminMode();
    }

    /** /land access ..., /land friend ... and /land block ..., and the same under /land government for government land. */
    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> land) {
        addTo(land, false);
        var gov = literal("government");
        addTo(gov, true);
        land.then(gov);
    }

    private static void addTo(LiteralArgumentBuilder<CommandSourceStack> to, boolean gov) {
        var access = literal("access");
        for (What what : What.values()) {
            var w = literal(what.word);
            for (LandLevel level : choices(gov ? Outskirts.GOVERNMENT : null, what, null))
                w.then(literal(word(gov, level)).executes(c -> change(c, gov, (p, owner) -> set(p, owner, what, level))));
            access.then(w);
        }
        to.then(access);
        to.then(literal("friend").then(named("add", gov, false, true)).then(named("remove", gov, false, false)));
        to.then(literal("block").then(named("add", gov, true, true)).then(named("remove", gov, true, false)));
    }

    public static String word(boolean gov, LandLevel level) { return gov && level == LandLevel.ONLY_ME ? "government" : level.word; }

    private static LiteralArgumentBuilder<CommandSourceStack> named(String word, boolean gov, boolean block, boolean add) {
        return literal(word).then(argument("player", StringArgumentType.word())
                .suggests((c, b) -> {
                    ServerPlayer p = c.getSource().getPlayer();
                    UUID owner = p == null ? null : Outskirts.speaksFor(p, gov);
                    return add || owner == null ? SharedSuggestionProvider.suggest(c.getSource().getOnlinePlayerNames(), b)
                            : SharedSuggestionProvider.suggest(listed(p.server, owner, block ? BLOCKED : FRIENDS).stream().map(Listed::name), b);
                })
                .executes(c -> {
                    String name = StringArgumentType.getString(c, "player");
                    return change(c, gov, (p, owner) -> add ? add(p, owner, name, block) : take(p, owner, name, block));
                }));
    }

    /** Runs a change on the player's own land, or on the government's if their role lets them. */
    private static int change(CommandContext<CommandSourceStack> c, boolean gov, java.util.function.BiFunction<ServerPlayer, UUID, String> change) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        UUID owner = Outskirts.speaksFor(p, gov);
        return reply(c, owner == null ? NOT_YOURS : change.apply(p, owner));
    }

    private static int reply(CommandContext<CommandSourceStack> c, String text) throws CommandSyntaxException {
        c.getSource().sendSystemMessage(Theme.msg(text));
        return 1;
    }

    private static UUID whitelistId(MinecraftServer server, String name) {
        var wl = server.getPlayerList().getWhiteList();
        for (String entry : wl.getUserList()) {
            if (entry.equalsIgnoreCase(name)) {
                var opt = server.getProfileCache() == null ? java.util.Optional.<com.mojang.authlib.GameProfile>empty() : server.getProfileCache().get(entry);
                if (opt.isPresent()) return opt.get().getId();
            }
        }
        return null;
    }

    private LandAccess() {}
}
