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

/**
 * Quest money. A quest in the FTB Quests book carries a "custom" reward tagged neoplex_plex_&lt;amount&gt;. When a player claims
 * it, the Mainland pays that much new money into their bank, once per player per reward, however teams or progress change.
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

    static void claimed(ServerPlayer player, Object reward) throws ReflectiveOperationException {
        if (player == null || reward == null) return;
        long amount = amount((Collection<?>) reward.getClass().getMethod("getTags").invoke(reward));
        if (amount <= 0) return;
        long id = reward.getClass().getField("id").getLong(reward);
        pay(player, id, amount);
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
        if (server == null || !Gate.on || !Config.QUEST_MONEY.get()) return false;
        PPData d = PPData.get(server);
        CompoundTag all = d.extra.getCompound("questPaid");
        String who = player.getUUID().toString(), key = Long.toHexString(rewardId);
        CompoundTag mine = all.getCompound(who);
        if (mine.contains(key)) {
            player.sendSystemMessage(Theme.msg("You were already paid for this quest, so the Mainland sends nothing this time."));
            return false;
        }
        mine.putLong(key, amount);
        all.put(who, mine);
        d.extra.put("questPaid", all);
        Treasury.create(server, Treasury.QUESTS, player.getUUID(), amount);
        d.setDirty();
        player.sendSystemMessage(Theme.msg("+" + Economies.fmt(amount) + " from the Mainland, paid into your bank."));
        return true;
    }
}
