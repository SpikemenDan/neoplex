package dev.neoplex.core.ambush;

import dev.neoplex.core.Config;
import dev.neoplex.core.Gate;
import dev.neoplex.core.Theme;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * AMBUSH's ship bounties in Plex. AMBUSH sells bounty notices and pays rewards in emeralds, which has nothing to do with
 * our economy. While the Neoplex rules are on, cartographers sell the notices for coins and the Mainland, whose ships
 * the pirates rob, pays the reward as new money into the hunter's bank. The reward is AMBUSH's own difficulty rating
 * (14 to 64) times shipBountyPlexPerPoint. AMBUSH is optional: without it nothing here runs.
 */
public final class ShipBounties {
    private static final ResourceLocation NOTICE = ResourceLocation.fromNamespaceAndPath("ambush", "bounty_notice");
    private static final Pattern EMERALDS = Pattern.compile("\\b(\\d{1,3}) emeralds\\b");
    private static final String KEY = "shipBounties";

    public static boolean active() {
        return Gate.on && Config.SHIP_BOUNTY_PLEX.get();
    }

    /** The reward in Plex for one of AMBUSH's difficulty ratings. */
    public static long reward(int points) {
        return BountyMath.reward(points, Config.SHIP_BOUNTY_PER_POINT.get());
    }

    /** AMBUSH's own sentences, with "N emeralds" turned into Plex. */
    public static String inPlex(String text) {
        if (text == null || !active()) return text;
        return EMERALDS.matcher(text).replaceAll(m -> Economies.fmt(reward(Integer.parseInt(m.group(1)))));
    }

    // ---- the notice's price ----

    /** Runs after AMBUSH adds its trade, and swaps the emerald price for coins as the trade is rolled. */
    public static void onVillagerTrades(VillagerTradesEvent e) {
        if (e.getType() != VillagerProfession.CARTOGRAPHER) return;
        for (List<VillagerTrades.ItemListing> level : e.getTrades().values()) level.replaceAll(l -> (trader, random) -> inCoins(l.getOffer(trader, random)));
    }

    private static MerchantOffer inCoins(MerchantOffer o) {
        if (o == null || !active() || !NOTICE.equals(BuiltInRegistries.ITEM.getKey(o.getResult().getItem()))) return o;
        List<ItemCost> cost = coins(Config.SHIP_BOUNTY_NOTICE_PRICE.get());
        if (cost.isEmpty()) return o;
        // price multiplier 0: supply, demand and reputation never move this price, so it always matches the setting
        return new MerchantOffer(cost.get(0), cost.size() > 1 ? Optional.of(cost.get(1)) : Optional.empty(), o.getResult().copy(), o.getMaxUses(), o.getXp(), 0f);
    }

    /** The price in at most two kinds of Numismatics coin (a trade has two slots). Empty without Numismatics. */
    private static List<ItemCost> coins(long price) {
        List<ItemCost> out = new java.util.ArrayList<>();
        for (int[] c : BountyMath.split(price)) {
            Item coin = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("numismatics", COINS[c[0]])).orElse(null);
            if (coin == null) return List.of();
            out.add(new ItemCost(coin, c[1]));
        }
        return out;
    }

    private static final String[] COINS = {"sun", "crown", "cog", "sprocket", "bevel", "spur"};

    // ---- the daily limit ----

    /** May this player start another hunt today? Tells them if not. */
    public static boolean mayStart(ServerPlayer p) {
        int max = Config.SHIP_BOUNTIES_PER_DAY.get();
        if (!active() || max <= 0 || today(p) < max) return true;
        p.sendSystemMessage(Theme.msg("The Mainland pays for " + max + " ship bounties a day per player. Keep the notice and use it tomorrow."));
        return false;
    }

    public static void started(ServerPlayer p) { if (active()) count(p, 1); }

    /** The patrol never showed up and AMBUSH gave the notice back, so it doesn't count. */
    public static void returned(ServerPlayer p) { if (active()) count(p, -1); }

    private static int today(ServerPlayer p) {
        CompoundTag t = PPData.get(p.server).extra.getCompound(KEY);
        return t.getLong("day") == LocalDate.now().toEpochDay() ? t.getInt(p.getUUID().toString()) : 0;
    }

    private static void count(ServerPlayer p, int by) {
        PPData d = PPData.get(p.server);
        CompoundTag t = d.extra.getCompound(KEY);
        long day = LocalDate.now().toEpochDay();
        if (t.getLong("day") != day) { t = new CompoundTag(); t.putLong("day", day); }
        String who = p.getUUID().toString();
        t.putInt(who, Math.max(0, t.getInt(who) + by));
        d.extra.put(KEY, t);
        d.setDirty();
    }

    // ---- the reward ----

    /** Pays the reward instead of AMBUSH's emeralds. False when the rules are off, so AMBUSH pays as usual. */
    public static boolean pay(ServerPlayer p, ItemStack emeralds) {
        if (!active()) return false;
        long amount = reward(emeralds.getCount());
        Treasury.create(p.server, Treasury.SHIP_BOUNTY, p.getUUID(), amount);
        p.sendSystemMessage(Theme.msg("Ship bounty collected: +" + Economies.fmt(amount) + " from the Mainland, paid into your bank."));
        return true;
    }

    private ShipBounties() {}
}
