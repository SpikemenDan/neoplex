package dev.neoplex.core.gov;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.market.BaseValues;
import dev.neoplex.core.market.PriceHistory;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.opac.Opac;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Farm tax on claimed land (safe zones). Harvested crops and animal products are taxed at 5% of base value and mob
 * drops at 10%, charged to the owner of the claim where they were produced. Tax builds up during the day and is
 * billed once a day; anything the owner can't pay becomes debt. Plunder zones aren't taxed.
 */
public final class FarmTax {

    public static boolean isCrop(BlockState s) {
        Block b = s.getBlock();
        return s.is(BlockTags.CROPS) || b instanceof CropBlock || b instanceof NetherWartBlock || b instanceof CocoaBlock
                || b instanceof SweetBerryBushBlock || b instanceof SugarCaneBlock || b instanceof CactusBlock
                || b instanceof BambooStalkBlock || b == Blocks.MELON || b == Blocks.PUMPKIN;
    }

    static double value(Collection<ItemStack> items) {
        double v = 0;
        for (ItemStack st : items) if (!st.isEmpty()) v += BaseValues.of(BuiltInRegistries.ITEM.getKey(st.getItem()).toString()) * st.getCount();
        return v;
    }

    static double valueOfEntities(Collection<ItemEntity> drops) {
        return value(drops.stream().map(ItemEntity::getItem).toList());
    }

    /** Adds tax for something produced at pos, if it's on a player's claim. */
    public static void accrue(ServerLevel level, BlockPos pos, double value, double rate) {
        if (value <= 0 || rate <= 0) return;
        UUID owner = Opac.owner(level, pos);
        PPData d = PPData.get(level.getServer());
        if (owner == null || !d.players.containsKey(owner)) return; // wilderness or server/government claims
        d.taxDue.merge(owner, value * rate, Double::sum);
        d.setDirty();
    }

    public static void crops(ServerLevel level, BlockPos pos, BlockState state, Collection<ItemEntity> drops) {
        if (isCrop(state)) accrue(level, pos, valueOfEntities(drops), Config.TAX_CROPS.get());
    }

    public static void mobDrops(ServerLevel level, BlockPos pos, Collection<ItemEntity> drops) {
        accrue(level, pos, valueOfEntities(drops), Config.TAX_MOBS.get());
    }

    public static void animalProduct(ServerLevel level, BlockPos pos, ItemStack product) {
        accrue(level, pos, value(java.util.List.of(product)), Config.TAX_ANIMALS.get());
    }

    /** Once a minute: sends the daily bill when the day changes. */
    public static void tick(MinecraftServer server) {
        PPData d = PPData.get(server);
        long today = PriceHistory.dayNow();
        if (d.lastTaxDay == today) return;
        boolean first = d.lastTaxDay < 0;
        d.lastTaxDay = today;
        d.setDirty();
        if (!first) bill(server);
    }

    public static long bill(MinecraftServer server) {
        PPData d = PPData.get(server);
        long total = 0;
        for (Map.Entry<UUID, Double> e : new java.util.ArrayList<>(d.taxDue.entrySet())) {
            long owed = (long) Math.floor(e.getValue());
            if (owed <= 0) continue;
            d.taxDue.put(e.getKey(), e.getValue() - owed);
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            var ch = Payments.chargeWithDebt(server, e.getKey(), p, owed, Treasury.TAX);
            if (ch.toDebt() > 0) dev.neoplex.core.rules.StatusService.startDebtCountdown(server, e.getKey(), "your farm tax");
            total += owed;
            if (p != null) p.sendSystemMessage(dev.neoplex.core.Theme.msg("Farm tax for yesterday: " + Economies.fmt(owed)
                    + (ch.toDebt() > 0 ? ". " + Economies.fmt(ch.toDebt()) + " of it became debt." : ".")));
        }
        d.setDirty();
        if (total > 0) Warehouse.log(server, "[tax] billed " + total);
        return total;
    }

    public static double due(MinecraftServer server, UUID id) {
        return PPData.get(server).taxDue.getOrDefault(id, 0.0);
    }

    private FarmTax() {}
}
