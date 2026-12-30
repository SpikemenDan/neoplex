package dev.neoplex.core.land;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.neoplex.core.Theme;
import dev.neoplex.core.opac.Opac;
import dev.neoplex.core.rules.LandLevel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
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
 * Who can do what on a player's land. Everything is kept in the player's own Open Parties and Claims settings: what's
 * allowed in its exception options, friends and blocked players in two player groups. Its groups can only let people in, so
 * {@link #isBlocked} keeps blocked players out, from a chunk access rule and OpacBlockedMixin.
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

    /** The settings behind one row that this server has and lets players change. */
    @SuppressWarnings("unchecked")
    private static List<IPlayerConfigOptionSpecAPI<String>> options(MinecraftServer server, What what) {
        List<IPlayerConfigOptionSpecAPI<String>> out = new ArrayList<>();
        for (String id : what.options) {
            var o = Opac.api(server).getPlayerConfigManager().getOptionForId(id);
            if (o != null && o.getType() == String.class) out.add((IPlayerConfigOptionSpecAPI<String>) o);
        }
        return out;
    }

    /** Who can do this on the owner's land, or null when it was set to something else in the Open Parties and Claims settings. */
    public static LandLevel level(MinecraftServer server, UUID owner, What what) {
        IPlayerConfigAPI c = config(server, owner);
        LandLevel found = null;
        for (var o : options(server, what)) {
            LandLevel l = switch (c.getEffective(o)) {
                case "N" -> LandLevel.ONLY_ME;
                case "P" -> LandLevel.TEAM;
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

    static String set(ServerPlayer p, What what, LandLevel level) {
        IPlayerConfigAPI c = config(p.server, p.getUUID());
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
        LandLevel now = effective(p.server, p.getUUID(), what);
        if (now != null && now != level) return what.label + ": " + now.label + ", like Build and Break.";
        return what.label + ": " + level.label + ".";
    }

    /** One of the two player groups, made when it's first needed. Null when the player's group limit is reached. */
    private static ICustomPlayerConfigGroupAPI group(IPlayerConfigAPI c, String id) {
        var groups = c.getPlayerGroups();
        var g = groups.getCustom(id);
        if (g == null) g = groups.addCustomLimited(id).left().orElse(null);
        if (g != null && id.equals(FRIENDS) && !g.groupIdIsIncluded("P")) g.includeGroup("P"); // friends always include the team
        return g;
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

    static String add(ServerPlayer p, String name, boolean block) {
        UUID who = Teams.known(p.server, name);
        if (who == null) return "Nobody called " + name + " has played here.";
        if (who.equals(p.getUUID())) return "That's you.";
        String real = Teams.nameOf(p.server, who);
        IPlayerConfigAPI c = config(p.server, p.getUUID());
        var to = group(c, block ? BLOCKED : FRIENDS);
        if (to == null) return "You have too many player groups in the Open Parties and Claims settings.";
        if (to.playerIdIsIncluded(who)) return real + (block ? " is already blocked." : " is already a friend.");
        if (to.getDirectMembers().size() >= MAX_PLAYERS || to.includeMemberLimited(who, real).right().isPresent()) return "Your list is full.";
        var from = c.getPlayerGroups().getCustom(block ? FRIENDS : BLOCKED);
        if (from != null && from.playerIdIsIncluded(who)) from.excludeMember(who, real); // on one list at a time
        return block ? "Blocked " + real + " from your land." : real + " is now a friend on your land.";
    }

    static String take(ServerPlayer p, String name, boolean block) {
        var g = config(p.server, p.getUUID()).getPlayerGroups().getCustom(block ? BLOCKED : FRIENDS);
        var m = g == null ? null : g.getDirectMembers().stream().filter(x -> x.getDisplayName().equalsIgnoreCase(name)).findFirst().orElse(null);
        if (m == null || g.excludeMember(m).isPresent()) return name + (block ? " isn't blocked." : " isn't on your friends list.");
        return block ? "Unblocked " + m.getDisplayName() + "." : "Removed " + m.getDisplayName() + " from your friends.";
    }

    /** Did the owner of these settings block this player? Government land has no such list. */
    public static boolean isBlocked(IPlayerConfigAPI claim, Entity accessor, UUID accessorId) {
        if (claim == null || claim.getPlayerId() == null || !(claim instanceof IPlayerConfig c)) return false;
        UUID who = accessor != null ? accessor.getUUID() : accessorId;
        if (who == null) return false;
        var g = c.getMain().getPlayerGroups().getCustom(BLOCKED);
        if (g == null || !g.playerIdIsIncluded(who)) return false;
        return !(accessor instanceof ServerPlayer p) || !ServerPlayerDataAPI.from(p).isClaimsAdminMode();
    }

    /** /land access ..., /land friend ... and /land block ... */
    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> land) {
        var access = literal("access");
        for (What what : What.values()) {
            var w = literal(what.word);
            for (LandLevel level : LandLevel.values()) w.then(literal(level.word).executes(c -> reply(c, set(c.getSource().getPlayerOrException(), what, level))));
            access.then(w);
        }
        land.then(access);
        land.then(literal("friend").then(named("add", false, true)).then(named("remove", false, false)));
        land.then(literal("block").then(named("add", true, true)).then(named("remove", true, false)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> named(String word, boolean block, boolean add) {
        return literal(word).then(argument("player", StringArgumentType.word())
                .suggests((c, b) -> {
                    ServerPlayer p = c.getSource().getPlayer();
                    return add || p == null ? SharedSuggestionProvider.suggest(c.getSource().getOnlinePlayerNames(), b)
                            : SharedSuggestionProvider.suggest(listed(p.server, p.getUUID(), block ? BLOCKED : FRIENDS).stream().map(Listed::name), b);
                })
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    String name = StringArgumentType.getString(c, "player");
                    return reply(c, add ? add(p, name, block) : take(p, name, block));
                }));
    }

    private static int reply(CommandContext<CommandSourceStack> c, String text) throws CommandSyntaxException {
        c.getSource().sendSystemMessage(Theme.msg(text));
        return 1;
    }

    private LandAccess() {}
}
