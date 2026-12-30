package dev.neoplex.core.quest;

import dev.neoplex.core.Config;
import dev.neoplex.core.Gate;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.Theme;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/**
 * Quest money. A quest in the FTB Quests book carries a "custom" reward tagged neoplex_plex_&lt;amount&gt;. When a player claims
 * it, the Mainland pays that much new money into their bank, once per player per reward, however teams or progress change.
 * A reward the quest file marks as a team's is claimed once per team, so everyone in the claimer's party team at that
 * moment is paid too. The pack's own quests have none of those.
 * FTB Quests is optional: everything goes through reflection, and nothing happens while the Neoplex rules are off.
 */
public final class QuestMoney {
    private QuestMoney() {}

    static final String TAG = "neoplex_plex_";

    public static void init() {
        if (!ModList.get().isLoaded("ftbquests")) return;
        try {
            Class<?> eventCls = Class.forName("dev.ftb.mods.ftbquests.events.CustomRewardEvent");
            Object event = eventCls.getField("EVENT").get(null);
            Class<?> actorCls = Class.forName("dev.architectury.event.EventActor");
            Object pass = Class.forName("dev.architectury.event.EventResult").getMethod("pass").invoke(null);
            Method getReward = eventCls.getMethod("getReward"), getPlayer = eventCls.getMethod("getPlayer");
            Object actor = Proxy.newProxyInstance(actorCls.getClassLoader(), new Class<?>[]{actorCls}, (p, m, args) -> {
                if (m.getName().equals("act") && args != null && args.length == 1) {
                    try {
                        claimed((ServerPlayer) getPlayer.invoke(args[0]), getReward.invoke(args[0]));
                    } catch (Throwable t) {
                        NeoplexCore.LOGGER.warn("Quest money: could not pay a quest reward", t);
                    }
                    return pass;
                }
                return switch (m.getName()) {
                    case "hashCode" -> System.identityHashCode(p);
                    case "equals" -> p == args[0];
                    case "toString" -> "NeoplexQuestMoney";
                    default -> null;
                };
            });
            Class.forName("dev.architectury.event.Event").getMethod("register", Object.class).invoke(event, actor);
            NeoplexCore.LOGGER.info("Quest money: listening for FTB Quests rewards");
        } catch (Throwable t) {
            NeoplexCore.LOGGER.warn("Quest money: FTB Quests is installed but its reward event wasn't found; quests won't pay", t);
        }
    }

    private static Boolean soloApplied;
    private static int closedFor;

    /** Keeps FTB Teams' party creation in step with the questsPerPlayer setting, and closes teams made before it. Cheap; called every few seconds. */
    public static void applyPerPlayer(MinecraftServer server) {
        if (!ModList.get().isLoaded("ftbteams")) return;
        boolean solo = Config.QUESTS_PER_PLAYER.get();
        int id = System.identityHashCode(server); // a single-player game can open another world
        if (!solo) closedFor = 0;
        else if (closedFor != id) {
            closedFor = id;
            QuestTeams.closeAll(server);
        }
        if (soloApplied != null && soloApplied == solo) return;
        try {
            Object api = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI").getMethod("api").invoke(null);
            Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI$API").getMethod("setPartyCreationFromAPIOnly", boolean.class).invoke(api, solo);
            soloApplied = solo;
            NeoplexCore.LOGGER.info("Quest teams: " + (solo ? "off, everyone has their own quest book" : "on"));
        } catch (Throwable t) {
            soloApplied = solo;
            NeoplexCore.LOGGER.warn("Quest teams: could not change FTB Teams party creation", t);
        }
    }

    static void claimed(ServerPlayer player, Object reward) throws ReflectiveOperationException {
        if (player == null || reward == null) return;
        long amount = amount((Collection<?>) reward.getClass().getMethod("getTags").invoke(reward));
        if (amount <= 0) return;
        long id = reward.getClass().getField("id").getLong(reward);
        boolean paid = pay(player, id, amount);
        if (!(Boolean) reward.getClass().getMethod("isTeamReward").invoke(reward)) return; // everyone claims their own
        // A team's reward is claimed once for the whole team: everyone in the team when it's claimed gets paid too.
        var server = player.getServer();
        for (UUID mate : teammates(player)) {
            if (mate.equals(player.getUUID())) continue;
            ServerPlayer online = server.getPlayerList().getPlayer(mate);
            if (payId(server, mate, id, amount)) {
                if (online != null) dev.neoplex.core.Notify.bar(online, "+" + Economies.fmt(amount) + " for your team's quest, paid into your bank");
                else dev.neoplex.core.Notify.notice(server, mate, "Your team finished a quest: +" + Economies.fmt(amount) + " paid into your bank");
            }
        }
    }

    /** The other members of the player's FTB party team, or none. */
    static Set<UUID> teammates(ServerPlayer player) {
        if (!ModList.get().isLoaded("ftbteams")) return Set.of();
        try {
            Object api = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI").getMethod("api").invoke(null);
            Object mgr = api.getClass().getMethod("getManager").invoke(api);
            Optional<?> team = (Optional<?>) Class.forName("dev.ftb.mods.ftbteams.api.TeamManager")
                    .getMethod("getTeamForPlayer", ServerPlayer.class).invoke(mgr, player);
            if (team.isEmpty()) return Set.of();
            Class<?> teamCls = Class.forName("dev.ftb.mods.ftbteams.api.Team");
            if (!(Boolean) teamCls.getMethod("isPartyTeam").invoke(team.get())) return Set.of();
            @SuppressWarnings("unchecked") Set<UUID> members = (Set<UUID>) teamCls.getMethod("getMembers").invoke(team.get());
            return new LinkedHashSet<>(members);
        } catch (Throwable t) {
            NeoplexCore.LOGGER.warn("Quest money: could not read the player's team", t);
            return Set.of();
        }
    }

    /** The Plex amount from a reward's tags, or 0. */
    static long amount(Collection<?> tags) {
        if (tags == null) return 0;
        for (Object o : tags) {
            String t = String.valueOf(o).toLowerCase(java.util.Locale.ROOT);
            if (!t.startsWith(TAG)) continue;
            try {
                long n = Long.parseLong(t.substring(TAG.length()));
                if (n > 0) return Math.min(n, Config.QUEST_MAX_REWARD.get());
            } catch (NumberFormatException ignored) {}
        }
        return 0;
    }

    /** Pays a quest reward once per player and reward id. Returns true if it paid. */
    public static boolean pay(ServerPlayer player, long rewardId, long amount) {
        var server = player.getServer();
        if (server == null) return false;
        if (alreadyPaid(server, player.getUUID(), rewardId)) {
            if (Gate.on && Config.QUEST_MONEY.get()) player.sendSystemMessage(Theme.msg("Already paid for this quest."));
            return false;
        }
        if (!payId(server, player.getUUID(), rewardId, amount)) return false;
        dev.neoplex.core.Notify.bar(player, "+" + Economies.fmt(amount) + " for the quest, paid into your bank");
        return true;
    }

    static boolean alreadyPaid(MinecraftServer server, UUID who, long rewardId) {
        return PPData.get(server).extra.getCompound("questPaid").getCompound(who.toString()).contains(Long.toHexString(rewardId));
    }

    /** Pays one player, online or not, once per reward id. */
    static boolean payId(MinecraftServer server, UUID who, long rewardId, long amount) {
        if (!Gate.on || !Config.QUEST_MONEY.get()) return false;
        PPData d = PPData.get(server);
        CompoundTag all = d.extra.getCompound("questPaid");
        String key = Long.toHexString(rewardId);
        CompoundTag mine = all.getCompound(who.toString());
        if (mine.contains(key)) return false;
        mine.putLong(key, amount);
        all.put(who.toString(), mine);
        d.extra.put("questPaid", all);
        Treasury.create(server, Treasury.QUESTS, who, amount);
        d.setDirty();
        return true;
    }
}
