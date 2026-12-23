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
import net.minecraft.nbt.CompoundTag;
import java.util.UUID;
import java.util.Map;
import java.util.UUID;

/**
 * Farm tax on players' claims (safe zones), taken as goods: a share of harvested crops (5%) and mob drops (10%) goes
 * straight from the drops into the government's market vaults, with fractions carried over, so the market has stock
 * to sell. Nobody is billed money, so the tax shrinks when prices are low. If the vaults are full, nothing is taken.
 * Rogue Zones and government land aren't taxed.
 */
public final class FarmTax {

    public static boolean isCrop(BlockState s) {
        Block b = s.getBlock();
        return s.is(BlockTags.CROPS) || b instanceof CropBlock || b instanceof NetherWartBlock || b instanceof CocoaBlock
                || b instanceof SweetBerryBushBlock || b instanceof SugarCaneBlock || b instanceof CactusBlock
                || b instanceof BambooStalkBlock || b == Blocks.MELON || b == Blocks.PUMPKIN;
    }

    /** Takes the government's share of drops produced at pos, if it's on a player's claim. */
    public static void take(ServerLevel level, BlockPos pos, Collection<ItemEntity> drops, double rate) {
        if (rate <= 0 || drops.isEmpty()) return;
        UUID owner = Opac.owner(level, pos);
        MinecraftServer server = level.getServer();
        PPData d = PPData.get(server);
        if (owner == null || !d.players.containsKey(owner)) return; // wilderness or server/government claims
        if (d.vaults.isEmpty()) return;
        CompoundTag frac = d.extra.getCompound("taxFrac");
        long taken = 0;
        for (ItemEntity e : drops) {
            ItemStack st = e.getItem();
            if (st.isEmpty() || !Warehouse.tradable(st)) continue;
            String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
            String key = owner + "|" + id;
            double total = st.getCount() * rate + frac.getDouble(key);
            int want = (int) Math.min(st.getCount(), Math.floor(total + 1e-9));
            if (want <= 0) { frac.putDouble(key, total); continue; }
            int in = Warehouse.depositToVaults(server, st.copyWithCount(want));
            frac.putDouble(key, in < want ? frac.getDouble(key) : total - want); // full vaults: nothing taken, nothing owed
            if (in <= 0) continue;
            st.shrink(in);
            e.setItem(st);
            Warehouse.stockMoved(server, id, in);
            taken += in;
        }
        d.extra.put("taxFrac", frac);
        if (taken > 0) {
            CompoundTag t = d.extra.getCompound("taxTaken");
            long today = PriceHistory.dayNow();
            if (t.getLong("day") != today) { t = new CompoundTag(); t.putLong("day", today); }
            t.putLong(owner.toString(), t.getLong(owner.toString()) + taken);
            d.extra.put("taxTaken", t);
        }
        d.setDirty();
    }

    public static void crops(ServerLevel level, BlockPos pos, BlockState state, Collection<ItemEntity> drops) {
        if (isCrop(state)) take(level, pos, drops, Config.TAX_CROPS.get());
    }

    public static void mobDrops(ServerLevel level, BlockPos pos, Collection<ItemEntity> drops) {
        take(level, pos, drops, Config.TAX_MOBS.get());
    }

    /** Animal products from interactions (milk) aren't drops, so there's nothing to take: kept for the event hook. */
    public static void animalProduct(ServerLevel level, BlockPos pos, ItemStack product) {}

    /** Once a minute: clears any money tax still owed from before farm tax became goods. */
    public static void tick(MinecraftServer server) {
        PPData d = PPData.get(server);
        if (!d.taxDue.isEmpty()) { d.taxDue.clear(); d.setDirty(); }
    }

    /** Items taken from this player's land today. */
    public static long takenToday(MinecraftServer server, UUID id) {
        CompoundTag t = PPData.get(server).extra.getCompound("taxTaken");
        return t.getLong("day") == PriceHistory.dayNow() ? t.getLong(id.toString()) : 0;
    }

    private FarmTax() {}
}
