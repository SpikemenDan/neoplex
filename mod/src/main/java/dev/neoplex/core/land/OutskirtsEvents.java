package dev.neoplex.core.land;

import dev.neoplex.core.Gate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Enforces the Outskirts rules (see {@link Outskirts}). Mixins for fire, lava and buckets call the static checks here. */
public final class OutskirtsEvents {
    private static final long GAP_MS = 4000;
    private static final Map<UUID, Long> LAST = new ConcurrentHashMap<>();

    /** One quiet line above the hotbar, at most every few seconds. */
    static void refuse(ServerPlayer p, ServerLevel level, BlockPos pos) {
        if (dev.neoplex.core.rules.HoeArea.working()) return;
        long now = System.currentTimeMillis();
        Long last = LAST.get(p.getUUID());
        if (last != null && now - last < GAP_MS) return;
        LAST.put(p.getUUID(), now);
        p.displayClientMessage(Component.literal("Outskirts of " + Outskirts.names(p.getServer(), Outskirts.owners(level, pos))
                + ": only they can build here").withColor(0xE8D48A), true);
    }

    /** False when this player may not change blocks at pos (and tells them why). */
    public static boolean mayChange(Player player, Level level, BlockPos pos) {
        if (!Gate.on || !(player instanceof ServerPlayer p) || !(level instanceof ServerLevel l)) return true;
        if (Outskirts.mayBuild(p, l, pos)) return true;
        refuse(p, l, pos);
        return false;
    }

    /** Blocks in the Outskirts never burn away. */
    public static boolean fireMayBurn(Level level, BlockPos pos) {
        return !(level instanceof ServerLevel l) || !Outskirts.is(l, pos);
    }

    /** Lava and water can't flow into the Outskirts from outside them (the owner's own land excepted). */
    public static boolean fluidMayCross(BlockGetter getter, BlockPos from, BlockPos to) {
        if (!Gate.on || !(getter instanceof ServerLevel l)) return true;
        if ((from.getX() >> 4) == (to.getX() >> 4) && (from.getZ() >> 4) == (to.getZ() >> 4)) return true;
        Set<UUID> there = Outskirts.owners(l, to);
        if (there.isEmpty()) return true;
        if (!Outskirts.owners(l, from).isEmpty()) return true;
        UUID src = dev.neoplex.core.opac.Opac.owner(l, from);
        return src != null && there.contains(src);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (!e.isCanceled() && !mayChange(e.getPlayer(), (Level) e.getLevel(), e.getPos())) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.isCanceled() || !(e.getEntity() instanceof Player p) || !(e.getLevel() instanceof Level level)) return;
        if (!mayChange(p, level, e.getPos())) e.setCanceled(true);
    }

    /** Stripping logs, tilling, making paths: changes a block, so builders only. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onToolUse(BlockEvent.BlockToolModificationEvent e) {
        if (e.isCanceled() || e.isSimulated() || e.getPlayer() == null || !(e.getLevel() instanceof Level level)) return;
        if (!mayChange(e.getPlayer(), level, e.getPos())) e.setCanceled(true);
    }

    /** Lighting fires and hanging item frames, paintings or armor stands. Opening chests and doors is fine: the Outskirts aren't storage. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseOnBlock(PlayerInteractEvent.RightClickBlock e) {
        var item = e.getItemStack().getItem();
        if (!(item instanceof FlintAndSteelItem || item instanceof FireChargeItem || item instanceof net.minecraft.world.item.HangingEntityItem
                || item instanceof net.minecraft.world.item.ArmorStandItem)) return;
        BlockPos at = e.getPos().relative(e.getFace() == null ? net.minecraft.core.Direction.UP : e.getFace());
        if (!mayChange(e.getEntity(), e.getLevel(), at) || !mayChange(e.getEntity(), e.getLevel(), e.getPos())) e.setUseItem(TriState.FALSE);
    }

    /** Explosions still hurt players, but leave Outskirts blocks alone. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onExplosion(ExplosionEvent.Detonate e) {
        if (!Gate.on || !(e.getLevel() instanceof ServerLevel l)) return;
        e.getAffectedBlocks().removeIf(pos -> Outskirts.is(l, pos));
    }

    /** Lava setting things alight. Cobblestone and stone from lava meeting water still form. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onFluidPlace(BlockEvent.FluidPlaceBlockEvent e) {
        if (!Gate.on || !(e.getLevel() instanceof ServerLevel l)) return;
        if (e.getNewState().getBlock() instanceof BaseFireBlock && Outskirts.is(l, e.getPos())) e.setCanceled(true);
    }

    public static void forget(UUID id) { LAST.remove(id); }

    public static void resetForNewWorld() { LAST.clear(); }

    private OutskirtsEvents() {}
}
