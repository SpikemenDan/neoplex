package dev.neoplex.core.rules;

import dev.neoplex.core.Config;
import dev.neoplex.core.Gate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * A hoe works on an area: breaking a natural leaf or a wild plant breaks the ones of its kind around it, and
 * right-clicking a ripe crop (Right Click Harvest) picks the ripe crops around it. Better hoes reach further, and
 * sneaking does just one. Every extra block goes through the game's own break, as that player, so land protection
 * and drops are the same as breaking it by hand. Leaves a player placed are left alone.
 */
public final class HoeArea {
    /** Plants that clear together: only the same group as the one that was broken. Data packs can add to them. */
    private static final List<TagKey<Block>> PLANTS = List.of(tag("neoplexcore", "hoe_clears/grass"), tag("neoplexcore", "hoe_clears/vines"), tag("neoplexcore", "hoe_clears/seagrass"));
    private static final TagKey<Block> ONE_AT_A_TIME = tag("rightclickharvest", "radius_harvest_blacklist");
    private static final int NOTHING = -1, LEAF = PLANTS.size();

    /** Time all players together get in one tick, so clearing a jungle never slows the server down. */
    private static final long NANOS_PER_TICK = 3_000_000;
    private static final int AT_ONCE = 4, MOST_PER_TICK = 128, TOO_FAR = 32;

    /** What's left to break for one player. */
    private static final class Job {
        ServerLevel level;
        ItemStack held, tool;
        final Map<BlockPos, Integer> left = new LinkedHashMap<>();
    }

    private static final Map<UUID, Job> JOBS = new LinkedHashMap<>();
    private static boolean working;

    /** A swing that will clear an area if its own block breaks. */
    public record Swing(ServerPlayer player, BlockPos pos, int kind, int reach, boolean free, ItemStack tool) {}

    /** True while extra blocks are being broken: no message then, since the player didn't aim at them. */
    public static boolean working() { return working; }

    private static TagKey<Block> tag(String mod, String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(mod, path));
    }

    private static int kind(BlockState s) {
        if (s.getBlock() instanceof LeavesBlock) return s.hasProperty(LeavesBlock.PERSISTENT) && !s.getValue(LeavesBlock.PERSISTENT) ? LEAF : NOTHING;
        for (int i = 0; i < PLANTS.size(); i++) if (s.is(PLANTS.get(i))) return i;
        return NOTHING;
    }

    /** The vanilla tier a hoe counts as. Other mods' tiers go by what they can mine; anything unknown is the lowest. */
    private static Tiers tier(ItemStack hoe) {
        if (!(hoe.getItem() instanceof TieredItem t)) return Tiers.WOOD;
        Tier tier = t.getTier();
        if (tier instanceof Tiers v) return v;
        var cant = tier.getIncorrectBlocksForDrops();
        return cant == BlockTags.INCORRECT_FOR_NETHERITE_TOOL ? Tiers.NETHERITE : cant == BlockTags.INCORRECT_FOR_DIAMOND_TOOL ? Tiers.DIAMOND
                : cant == BlockTags.INCORRECT_FOR_IRON_TOOL ? Tiers.IRON : cant == BlockTags.INCORRECT_FOR_STONE_TOOL ? Tiers.STONE : Tiers.WOOD;
    }

    /** Blocks this hoe reaches to each side: 0 is just the one, 4 is 9 wide. */
    public static int reach(ItemStack hoe, boolean crops) {
        if (!hoe.is(ItemTags.HOES)) return 0;
        return ((crops ? Config.HOE_CROP_AREA : Config.HOE_AREA).get(tier(hoe)).get() - 1) / 2;
    }

    private static boolean one(ServerPlayer p) { return !Gate.on || working || p.isFakePlayer() || p.isShiftKeyDown(); }

    /** Before a player breaks a block: the swing to finish afterwards, or null if it's an ordinary one. */
    public static Swing before(ServerPlayer p, BlockPos pos) {
        ItemStack hoe = p.getMainHandItem();
        if (!hoe.is(ItemTags.HOES) || one(p)) return null;
        int reach = reach(hoe, false);
        BlockState state = reach == 0 ? null : p.serverLevel().getBlockState(pos);
        int kind = state == null ? NOTHING : kind(state);
        return kind == NOTHING ? null : new Swing(p, pos.immutable(), kind, reach, state.getDestroySpeed(p.serverLevel(), pos) == 0, hoe.copy());
    }

    /** The block broke: the ones around it follow, nearest first, over the next ticks. */
    public static void after(Swing s) {
        ServerPlayer p = s.player();
        ServerLevel level = p.serverLevel();
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos q : BlockPos.withinManhattan(s.pos(), s.reach(), s.reach(), s.reach()))
            if (!q.equals(s.pos()) && kind(level.getBlockState(q)) == s.kind()) found.add(q.immutable());
        if (found.isEmpty()) return;
        // Grass costs a hoe nothing by itself; a swing that clears an area always costs one use
        if (s.free()) p.getMainHandItem().hurtAndBreak(1, p, LivingEntity.getSlotForHand(InteractionHand.MAIN_HAND));
        ItemStack held = p.getMainHandItem();
        Job job = JOBS.get(p.getUUID());
        if (job == null || job.level != level || !sameTool(p, job)) JOBS.put(p.getUUID(), job = new Job());
        job.level = level;
        job.held = held;
        job.tool = s.tool();
        job.tool.set(DataComponents.UNBREAKABLE, new Unbreakable(false)); // the swing has been paid for
        for (BlockPos q : found) job.left.putIfAbsent(q, s.kind());
    }

    /** The hoe is still in hand, or it broke on that swing and the hand is empty. */
    private static boolean sameTool(ServerPlayer p, Job j) {
        ItemStack now = p.getMainHandItem();
        return j.held.isEmpty() ? now.isEmpty() : now == j.held;
    }

    public static void tick(net.minecraft.server.MinecraftServer server) {
        if (JOBS.isEmpty()) return;
        long end = System.nanoTime() + NANOS_PER_TICK;
        for (int done = 0; done < MOST_PER_TICK && !JOBS.isEmpty() && (done == 0 || System.nanoTime() < end); done += AT_ONCE)
            JOBS.entrySet().removeIf(e -> !some(server.getPlayerList().getPlayer(e.getKey()), e.getValue()));
    }

    /** Breaks the next few; false when there's nothing left to do. */
    private static boolean some(ServerPlayer p, Job job) {
        if (p == null || p.isRemoved() || !p.isAlive() || p.serverLevel() != job.level || !sameTool(p, job)) return false;
        var items = p.getInventory().items;
        int slot = p.getInventory().selected;
        ItemStack mine = items.get(slot);
        var it = job.left.entrySet().iterator();
        items.set(slot, job.tool); // a copy that doesn't wear, only for the moment of breaking
        working = true;
        try {
            for (int n = 0; n < AT_ONCE && it.hasNext(); n++) {
                var next = it.next();
                it.remove();
                BlockPos q = next.getKey();
                if (q.closerToCenterThan(p.position(), TOO_FAR) && job.level.isLoaded(q) && kind(job.level.getBlockState(q)) == next.getValue()) p.gameMode.destroyBlock(q);
            }
        } finally {
            working = false;
            items.set(slot, mine);
        }
        return !job.left.isEmpty();
    }

    /** Whether picking this crop picks the ones around it. Cocoa, sugar cane and cactus are one at a time. */
    public static boolean fieldCrop(BlockState s) {
        return (s.getBlock() instanceof CropBlock || s.getBlock() instanceof NetherWartBlock) && !s.is(ONE_AT_A_TIME);
    }

    /** After a crop was picked with a right-click: tries the ones around it on the same layer until the hoe breaks. */
    public static void crops(ServerPlayer p, BlockPos pos, Consumer<BlockPos> pick) {
        ItemStack hoe = p.getMainHandItem();
        int r = one(p) ? 0 : reach(hoe, true);
        if (r == 0) return;
        List<BlockPos> around = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(pos.offset(-r, 0, -r), pos.offset(r, 0, r)))
            if (!q.equals(pos) && fieldCrop(p.serverLevel().getBlockState(q))) around.add(q.immutable());
        around.sort(Comparator.comparingDouble(q -> q.distSqr(pos)));
        working = true;
        try {
            for (BlockPos q : around) {
                if (hoe.isEmpty() || p.getMainHandItem() != hoe) return;
                pick.accept(q);
            }
        } finally {
            working = false;
        }
    }

    public static void forget(UUID id) { JOBS.remove(id); }

    public static void resetForNewWorld() { JOBS.clear(); }

    private HoeArea() {}
}
