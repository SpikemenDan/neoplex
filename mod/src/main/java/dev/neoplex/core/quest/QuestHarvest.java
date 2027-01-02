package dev.neoplex.core.quest;

import dev.neoplex.core.Config;
import dev.neoplex.core.Gate;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.opac.Opac;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Quests that count what a player gathers instead of what they hold: item steps tagged {@link #TAG} in the quest book.
 * A harvest, catch or kill counts for the player who did it. What machines, water, pistons or mob farms gather counts
 * for the owner of the land it happens on. Only new items count, where they come into the world: ripe crops, wild and
 * grown plants, loot, fish. Buying, trading, picking up and moving items never do, and neither does taking back a plant
 * someone placed. FTB Quests is optional: without it nothing is counted.
 */
public final class QuestHarvest {
    public static final String TAG = "neoplex_gather";

    /** Goods gathered in another form than the quest asks for, and how many of them one makes. */
    private record Form(ResourceLocation item, int each) {}
    private static final Map<ResourceLocation, Form> FORMS = Map.of(
            id("farmersdelight:rice_panicle"), new Form(id("farmersdelight:rice"), 1),
            id("zenadesidelight:cinnamon_log"), new Form(id("zenadesidelight:cinnamon"), 4));

    /** Items some quest counts. Empty until the book is read, and without FTB Quests. */
    private static Set<Item> wanted = Set.of();
    private static boolean bookRead;
    private static final Map<UUID, Map<Item, Integer>> GATHERED = new HashMap<>();

    /** The player whose click is being handled right now. */
    private static ServerPlayer acting;
    /** Loot each dying mob's own table made, and how much, so nothing it had picked up counts and re-entrant deaths don't clobber each other. */
    private static final Map<LivingEntity, Map<ItemEntity, ItemStack>> LOOT = new IdentityHashMap<>();

    /** A stalk a player cut: what stood on it (or hung from it) falls over the next ticks and is theirs too. */
    private record Cut(ServerLevel level, BlockPos pos, long time, UUID who) {}
    private static final List<Cut> CUTS = new ArrayList<>();

    private static ResourceLocation id(String s) { return ResourceLocation.parse(s); }

    private static boolean installed() { return ModList.get().isLoaded("ftbquests"); }

    /** Whether tagged steps are counted here. If not, they work like any other item step. */
    public static boolean on() { return Gate.on && Config.QUEST_HARVESTS.get(); }

    private static boolean counting(Level level) {
        return !wanted.isEmpty() && on() && level instanceof ServerLevel s && s.getServer().isSameThread();
    }

    // ---- Who ----

    /** Runs a player's click, so what it picks is theirs. */
    public static <T> T by(ServerPlayer p, Supplier<T> click) {
        ServerPlayer before = acting;
        acting = p.isFakePlayer() ? null : p;
        try { return click.get(); } finally { acting = before; }
    }

    private static UUID real(Entity e) { return e instanceof ServerPlayer p && !p.isFakePlayer() ? p.getUUID() : null; }

    /** The player who did it, or else the owner of the land. */
    private static UUID who(ServerLevel level, BlockPos pos, Entity by) {
        UUID player = real(by);
        if (player != null) return player;
        if (by == null && acting != null) return acting.getUUID();
        return owner(level, pos);
    }

    private static UUID owner(ServerLevel level, BlockPos pos) {
        UUID owner = Opac.owner(level, pos);
        return owner != null && PPData.get(level.getServer()).players.containsKey(owner) ? owner : null; // not government land
    }

    // ---- Plants ----

    /** Crops, flowers, leaves and the like, never blocks that only hold or are made of goods. */
    private static boolean plant(BlockState s) {
        Block b = s.getBlock();
        if (b instanceof BushBlock || b instanceof LeavesBlock || b instanceof VineBlock || b instanceof SporeBlossomBlock
                || b == Blocks.MELON || b == Blocks.PUMPKIN || b instanceof BeehiveBlock) return true;
        return !s.hasBlockEntity() && age(s) != null;
    }

    private static IntegerProperty age(BlockState s) {
        for (Property<?> p : s.getProperties()) if (p instanceof IntegerProperty i && p.getName().equals("age")) return i;
        return null;
    }

    private static boolean stalk(BlockState s) { return s.getBlock() instanceof SugarCaneBlock || s.getBlock() instanceof GrowingPlantBlock || s.getBlock() instanceof BambooStalkBlock; }

    /** Whether a plant has more to give than the item it was planted with. */
    private static boolean grown(BlockState s) {
        if (s.getBlock() instanceof SweetBerryBushBlock) return s.getValue(SweetBerryBushBlock.AGE) > 1;
        if (s.getBlock() instanceof GrowingPlantBlock) return s.hasProperty(BlockStateProperties.BERRIES) && s.getValue(BlockStateProperties.BERRIES);
        IntegerProperty age = stalk(s) ? null : age(s);
        return age == null || s.getValue(age).equals(Collections.max(age.getPossibleValues()));
    }

    private static boolean plantedAs(BlockState s, ItemStack st) { return st.getItem() instanceof BlockItem i && i.getBlock() == s.getBlock(); }

    private static boolean counts(BlockState s, ItemStack st) {
        if (FORMS.containsKey(key(st.getItem())) && plantedAs(s, st)) return true; // a log
        return plant(s) && (!plantedAs(s, st) || grown(s));
    }

    private static ResourceLocation key(Item i) { return BuiltInRegistries.ITEM.getKey(i); }

    // ---- What counts ----

    /** A block broke, by a player or not. */
    public static void broken(ServerLevel level, BlockPos pos, BlockState state, Entity by, Collection<ItemEntity> drops) {
        if (!counting(level)) return;
        UUID who = stalk(state) ? cut(level, pos, by) : null;
        Boolean placed = null;
        for (ItemEntity e : drops) {
            ItemStack st = e.getItem();
            if (st.isEmpty() || !wants(st.getItem()) || !counts(state, st)) continue;
            if (placed == null) placed = Planted.take(level, pos, state);
            if (placed) return;
            if (who == null) who = who(level, pos, by);
            add(who, st);
        }
    }

    /** Whose a falling piece of a stalk is: the player who cut it a moment ago, one block away. */
    private static UUID cut(ServerLevel level, BlockPos pos, Entity by) {
        long now = level.getGameTime();
        CUTS.removeIf(c -> c.level != level || now - c.time > 3 || now < c.time);
        UUID who = real(by) != null ? real(by) : by == null && acting != null ? acting.getUUID() : null;
        if (who == null && by == null)
            for (Cut c : CUTS) if (c.pos.getX() == pos.getX() && c.pos.getZ() == pos.getZ() && Math.abs(c.pos.getY() - pos.getY()) == 1) who = c.who;
        if (who == null) return owner(level, pos);
        CUTS.add(new Cut(level, pos.immutable(), now, who));
        return who;
    }

    /** A Create machine is about to break the block at pos: counts what it gets. */
    public static Consumer<ItemStack> machine(Level level, BlockPos pos, Entity by, Consumer<ItemStack> out) {
        if (out == null || !counting(level)) return out;
        ServerLevel sl = (ServerLevel) level;
        BlockState state = level.getBlockState(pos);
        if (Planted.take(sl, pos, state)) return out;
        BlockPos at = pos.immutable();
        return st -> {
            if (wants(st.getItem()) && counts(state, st)) add(who(sl, at, by), st);
            out.accept(st);
        };
    }

    /** Something came off a block that stays: berries, grapes, tomatoes, honeycomb, or a crop that is replanted. */
    public static void picked(Level level, BlockPos pos, ItemStack st) {
        if (!counting(level) || !wants(st.getItem()) || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) return;
        BlockState state = level.getBlockState(pos);
        if (!plant(state) || state.getBlock() instanceof SugarCaneBlock && Planted.take((ServerLevel) level, pos, state)) return;
        add(who((ServerLevel) level, pos, null), st);
    }

    /** Remembers which drops the mob's own loot table made. */
    public static void loot(LivingEntity mob, Runnable roll) {
        Collection<ItemEntity> drops = mob.captureDrops();
        if (drops == null || !counting(mob.level())) { roll.run(); return; }
        int before = drops.size();
        roll.run();
        Map<ItemEntity, ItemStack> mine = new IdentityHashMap<>();
        int i = 0;
        for (ItemEntity e : drops) if (i++ >= before) mine.put(e, e.getItem().copy());
        if (!mine.isEmpty()) LOOT.put(mob, mine);
        else LOOT.remove(mob);
    }

    /** A mob died: for the player who killed it, or the owner of the land a mob farm stands on. If its drops were already taken away, they count as they fell. */
    public static void killed(LivingEntity mob, Entity by, Collection<ItemEntity> drops, boolean taken) {
        Map<ItemEntity, ItemStack> mine = LOOT.remove(mob);
        if (!counting(mob.level())) return;
        ServerLevel level = (ServerLevel) mob.level();
        UUID who = real(by);
        if (who == null) who = real(mob.getKillCredit());
        if (who == null) who = owner(level, mob.blockPosition());
        for (ItemEntity e : drops) {
            boolean own = mine != null && mine.containsKey(e);
            if (own || mob instanceof WitherBoss && e.getItem().is(Items.NETHER_STAR)) add(who, taken && own ? mine.get(e) : e.getItem());
        }
    }

    /** A fishing catch. A fish that was let go before counted the first time. */
    public static void caught(Entity angler, Iterable<ItemStack> fish) {
        if (!counting(angler.level())) return;
        for (ItemStack st : fish) {
            CompoundTag own = st.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound("handson_fishing");
            if (!own.getBoolean("again")) add(real(angler), st);
        }
    }

    /** An animal that lives on dropped something: for whoever brushed it, the owner of the land, or else the nearest player. */
    public static void shed(Entity animal, ItemEntity item) {
        if (item == null || !counting(animal.level())) return;
        ServerLevel level = (ServerLevel) animal.level();
        UUID who = acting != null ? acting.getUUID() : owner(level, animal.blockPosition());
        add(who != null ? who : real(level.getNearestPlayer(animal, 16)), item.getItem());
    }

    /** Someone placed a block: taking it back later isn't a harvest. */
    public static void placed(Level level, BlockPos pos, BlockState state, Item item) {
        if (!counting(level) || !(wants(item) || state.is(Blocks.MELON))) return;
        if (plant(state) ? grown(state) : FORMS.containsKey(key(item))) Planted.put((ServerLevel) level, pos, state);
    }

    // ---- Into the quest book ----

    private static boolean wants(Item i) {
        if (wanted.contains(i)) return true;
        Form f = FORMS.get(key(i));
        return f != null && wanted.contains(BuiltInRegistries.ITEM.get(f.item));
    }

    private static void add(UUID who, ItemStack st) {
        if (who == null || st.isEmpty()) return;
        Item item = st.getItem();
        int n = st.getCount();
        Form f = FORMS.get(key(item));
        if (f != null) { item = BuiltInRegistries.ITEM.get(f.item); n *= f.each; }
        if (wanted.contains(item)) GATHERED.computeIfAbsent(who, k -> new HashMap<>()).merge(item, n, Integer::sum);
    }

    /** Once a second: writes what was gathered into the quest books, also for players who are away. */
    public static void tick(MinecraftServer server) {
        if (!installed()) return;
        if (!bookRead || server.getTickCount() % 200 == 0) {
            Set<Item> read = HarvestSteps.read(); // the book can be reloaded
            if (read != null) { wanted = read; bookRead = true; }
        }
        for (Iterator<Map.Entry<UUID, Map<Item, Integer>>> it = GATHERED.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            it.remove();
            HarvestSteps.add(server, e.getKey(), e.getValue());
        }
    }

    public static void resetForNewWorld() {
        wanted = Set.of();
        bookRead = false;
        GATHERED.clear();
        LOOT.clear();
        CUTS.clear();
        acting = null;
        if (net.neoforged.fml.ModList.get().isLoaded("ftbquests")) HarvestSteps.resetForNewWorld();
    }

    private QuestHarvest() {}
}
