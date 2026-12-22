package dev.neoplex.core.gov;

import dev.neoplex.core.AeroCompat;
import dev.neoplex.core.Config;
import dev.neoplex.core.Theme;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.opac.Opac;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Sheriff's powers come only from warrants. A Supreme Court justice issues a warrant naming one player, the
 * permissions it grants (move, search, seize, break) and how long it lasts. Without one the Sheriff is like anyone else.
 * <ul>
 *   <li>move: use the controls and fuel parts of the player's claimed ships (not their storage), to fly them away,
 *   for example to an impound lot.</li>
 *   <li>search: look inside the player's containers, on their land and ships, without taking anything.</li>
 *   <li>seize: take items out of those containers.</li>
 *   <li>break: break blocks on the player's land and ships.</li>
 * </ul>
 * Every warrant, search, seizure and break is written to the court log, and the Sheriff sees a countdown boss bar.
 * Impound: a claimed ship parked in an impound area can't be used or broken by anyone but the Sheriff until its
 * owner pays the impound fee (/impound pay), which unlocks it for 30 minutes.
 */
public final class Law {
    /** Warrant permissions. Stored on the named player in PPData.warrants as "neoplexcore:w_<perm>" = expiry (epoch minutes). */
    public static final java.util.List<String> PERMS = java.util.List.of("move", "search", "seize", "break");
    private static final Map<UUID, Map<UUID, net.minecraft.server.level.ServerBossEvent>> BARS = new HashMap<>();


    public static boolean isSheriff(ServerPlayer p) {
        return Government.can(p.getServer(), p.getUUID(), Role.Perm.ENFORCE);
    }

    private static String key(String perm) { return "neoplexcore:w_" + perm; }

    /** perms is a comma list (move,search,seize,break or all). Returns the result message. */
    public static String issue(MinecraftServer server, String issuer, UUID target, String name, String perms, int hours, String reason) {
        java.util.List<String> list = new java.util.ArrayList<>();
        for (String x : perms.toLowerCase(java.util.Locale.ROOT).split(",")) {
            x = x.trim();
            if (x.equals("all")) { list.clear(); list.addAll(PERMS); break; }
            if (!PERMS.contains(x)) return "Unknown warrant permission \"" + x + "\". Use move, search, seize, break or all.";
            if (!list.contains(x)) list.add(x);
        }
        if (list.isEmpty()) return "Name at least one permission: move, search, seize, break or all.";
        PPData d = PPData.get(server);
        long until = System.currentTimeMillis() / 60_000L + hours * 60L;
        Map<String, Integer> w = d.warrants.computeIfAbsent(target, k -> new HashMap<>());
        for (String x : list) w.put(key(x), (int) until);
        d.setDirty();
        String what = String.join(", ", list);
        Warehouse.log(server, "[court] " + issuer + " issued a warrant on " + name + " (" + what + ") for " + hours + "h: " + reason);
        for (UUID s : Government.holdersWith(server, Role.Perm.ENFORCE)) {
            ServerPlayer sp = server.getPlayerList().getPlayer(s);
            if (sp != null) sp.sendSystemMessage(Theme.msg("New warrant on " + name + " (" + what + ") for " + hours + "h: " + reason + "."));
        }
        return "Warrant on " + name + " (" + what + ") issued for " + hours + " hours.";
    }

    public static String revoke(MinecraftServer server, String issuer, UUID target, String name) {
        Map<String, Integer> w = PPData.get(server).warrants.get(target);
        boolean any = false;
        if (w != null) for (String x : PERMS) any |= w.remove(key(x)) != null;
        PPData.get(server).setDirty();
        if (any) Warehouse.log(server, "[court] " + issuer + " revoked the warrant on " + name);
        return any ? "Warrant on " + name + " revoked." : name + " has no active warrant.";
    }

    /** Minutes left on this permission against target, or 0. */
    static long left(MinecraftServer server, UUID target, String perm) {
        Map<String, Integer> w = PPData.get(server).warrants.get(target);
        Integer until = w == null ? null : w.get(key(perm));
        long now = System.currentTimeMillis() / 60_000L;
        return until == null || until <= now ? 0 : until - now;
    }

    /** True when p is the Sheriff and holds an active warrant permission against the owner of pos. */
    public static boolean allowed(ServerPlayer p, UUID owner, String perm) {
        return owner != null && !owner.equals(p.getUUID()) && isSheriff(p) && left(p.getServer(), owner, perm) > 0;
    }

    public static String list(MinecraftServer server) {
        StringBuilder b = new StringBuilder();
        PPData.get(server).warrants.forEach((id, w) -> {
            java.util.List<String> on = new java.util.ArrayList<>();
            long max = 0;
            for (String x : PERMS) { long l = left(server, id, x); if (l > 0) on.add(x + " (" + fmtLeft(l) + " left)"); }
            if (!on.isEmpty()) b.append("\n ").append(dev.neoplex.core.land.LandNames.ownerName(server, id)).append(": ").append(String.join(", ", on));
        });
        return b.isEmpty() ? "No active warrants." : "Active warrants:" + b;
    }

    static String fmtLeft(long minutes) {
        return minutes >= 60 ? (minutes / 60) + "h " + (minutes % 60) + "m" : minutes + "m";
    }

    /** Once a second: a boss bar countdown on each online Sheriff for every active warrant. */
    public static void tick(MinecraftServer server) {
        java.util.Set<UUID> sheriffs = new java.util.HashSet<>();
        for (UUID s : Government.holdersWith(server, Role.Perm.ENFORCE)) {
            ServerPlayer sp = server.getPlayerList().getPlayer(s);
            if (sp == null) continue;
            sheriffs.add(s);
            Map<UUID, net.minecraft.server.level.ServerBossEvent> bars = BARS.computeIfAbsent(s, k -> new HashMap<>());
            java.util.Set<UUID> seen = new java.util.HashSet<>();
            PPData.get(server).warrants.forEach((target, w) -> {
                java.util.List<String> on = new java.util.ArrayList<>();
                long max = 0;
                for (String x : PERMS) { long l = left(server, target, x); if (l > 0) { on.add(x); max = Math.max(max, l); } }
                if (on.isEmpty()) return;
                seen.add(target);
                var bar = bars.computeIfAbsent(target, k -> {
                    var e = new net.minecraft.server.level.ServerBossEvent(Component.empty(),
                            net.minecraft.world.BossEvent.BossBarColor.YELLOW, net.minecraft.world.BossEvent.BossBarOverlay.PROGRESS);
                    e.addPlayer(sp);
                    return e;
                });
                java.util.List<String> parts = new java.util.ArrayList<>();
                for (String x : on) parts.add(x + " " + fmtLeft(left(server, target, x)));
                bar.setName(Component.literal("Warrant: ").withStyle(Theme.ACCENT)
                        .append(Component.literal(dev.neoplex.core.land.LandNames.ownerName(server, target) + " · " + String.join(" · ", parts)).withStyle(net.minecraft.ChatFormatting.WHITE)));
                bar.setProgress(Math.max(0f, Math.min(1f, max / (float) (Config.WARRANT_MAX_HOURS.get() * 60))));
                if (!bar.getPlayers().contains(sp)) bar.addPlayer(sp);
            });
            bars.entrySet().removeIf(e -> { if (seen.contains(e.getKey())) return false; e.getValue().removeAllPlayers(); return true; });
        }
        BARS.entrySet().removeIf(e -> {
            if (sheriffs.contains(e.getKey())) return false;
            e.getValue().values().forEach(net.minecraft.server.level.ServerBossEvent::removeAllPlayers);
            return true;
        });
    }

    public static void forget(UUID id) {
        var bars = BARS.remove(id);
        if (bars != null) bars.values().forEach(net.minecraft.server.level.ServerBossEvent::removeAllPlayers);
    }

    /** Owner of whatever is at pos: the ship's AeroClaims owner, else the land's claim owner. */
    public static UUID ownerAt(ServerLevel level, BlockPos pos) {
        UUID ship = AeroCompat.shipOwner(level, pos);
        return ship != null ? ship : Opac.owner(level, pos);
    }

    private static IItemHandler items(ServerLevel level, BlockPos pos) {
        return level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
    }

    /** Storage the Sheriff can't open on a vehicle: anything with 9+ slots. Engines and burners have fewer. */
    public static boolean isStorage(ServerLevel level, BlockPos pos) {
        IItemHandler h = items(level, pos);
        return h != null && h.getSlots() >= 9;
    }

    /** On right-click: lets the Sheriff look inside a container covered by a search warrant. True when handled. */
    public static boolean trySearch(ServerPlayer p, BlockPos pos) {
        if (!isSheriff(p)) return false;
        ServerLevel level = p.serverLevel();
        UUID owner = ownerAt(level, pos);
        if (owner == null || owner.equals(p.getUUID()) || Opac.sameParty(p.getServer(), owner, p.getUUID())) return false;
        boolean seize = allowed(p, owner, "seize");
        if (!seize && !allowed(p, owner, "search")) return false;
        IItemHandler h = items(level, pos);
        if (h == null || h.getSlots() == 0) return false;
        boolean paged = h.getSlots() > 54;
        int rows = paged ? 6 : Math.max(1, (h.getSlots() + 8) / 9);
        String ownerName = dev.neoplex.core.land.LandNames.ownerName(p.getServer(), owner);
        String where = level.getBlockState(pos).getBlock().getName().getString() + " at " + pos.toShortString();
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new WarrantMenu(rows, id, inv, level, pos, owner, paged, ownerName, where),
                Component.literal((seize ? "Seize: " : "Search: ") + ownerName + (seize ? " (click to take)" : " (look only)"))));
        Warehouse.log(p.getServer(), "[court] Sheriff " + p.getGameProfile().getName() + (seize ? " opened for seizure " : " searched ") + ownerName + "'s "
                + where + " in " + level.dimension().location() + " (" + h.getSlots() + " slots)");
        return true;
    }

    /**
     * Look-only view of a container, read fresh on every click. With a seizure warrant, clicking a slot takes that
     * stack from the real container. The warrant, the distance and the block are checked again on every click, so it
     * stops working the moment any of them changes. Containers over 54 slots get pages (bottom row: back / next).
     */
    private static final class WarrantMenu extends ChestMenu {
        private static final int PER_PAGE = 45, PREV = 45, NEXT = 53;
        private final SimpleContainer view;
        private final ServerLevel level;
        private final BlockPos pos;
        private final UUID owner;
        private final boolean paged;
        private final String ownerName, where;
        private int page;

        WarrantMenu(int rows, int id, Inventory inv, ServerLevel level, BlockPos pos, UUID owner, boolean paged, String ownerName, String where) {
            this(rows, id, inv, new SimpleContainer(rows * 9), level, pos, owner, paged, ownerName, where);
        }

        private WarrantMenu(int rows, int id, Inventory inv, SimpleContainer c, ServerLevel level, BlockPos pos, UUID owner, boolean paged, String ownerName, String where) {
            super(switch (rows) {
                case 1 -> MenuType.GENERIC_9x1; case 2 -> MenuType.GENERIC_9x2; case 3 -> MenuType.GENERIC_9x3;
                case 4 -> MenuType.GENERIC_9x4; case 5 -> MenuType.GENERIC_9x5; default -> MenuType.GENERIC_9x6;
            }, id, inv, c, rows);
            this.view = c; this.level = level; this.pos = pos; this.owner = owner; this.paged = paged; this.ownerName = ownerName; this.where = where;
            refresh();
        }

        private IItemHandler handler() {
            return level.isLoaded(pos) ? items(level, pos) : null;
        }

        private int perPage() { return paged ? PER_PAGE : view.getContainerSize(); }

        private void refresh() {
            IItemHandler h = handler();
            view.clearContent();
            if (h == null) return;
            int start = page * perPage();
            for (int i = 0; i < perPage() && start + i < h.getSlots(); i++) view.setItem(i, h.getStackInSlot(start + i).copy());
            if (paged) {
                int pages = (h.getSlots() + PER_PAGE - 1) / PER_PAGE;
                if (page > 0) view.setItem(PREV, named(net.minecraft.world.item.Items.ARROW, "Back (page " + page + " of " + pages + ")"));
                if (page < pages - 1) view.setItem(NEXT, named(net.minecraft.world.item.Items.ARROW, "Next (page " + (page + 2) + " of " + pages + ")"));
            }
        }

        private static ItemStack named(net.minecraft.world.item.Item item, String name) {
            ItemStack s = new ItemStack(item);
            s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(name));
            return s;
        }

        private boolean valid(Player p) {
            return p instanceof ServerPlayer sp && sp.level() == level && sp.distanceToSqr(pos.getCenter()) <= 64
                    && (allowed(sp, owner, "search") || allowed(sp, owner, "seize")) && handler() != null && owner.equals(ownerAt(level, pos));
        }

        @Override public void clicked(int slot, int button, ClickType type, Player p) {
            if (!(p instanceof ServerPlayer sp)) return;
            if (!valid(sp)) { sp.closeContainer(); sp.sendSystemMessage(Theme.msg("The warrant no longer covers this container.")); return; }
            IItemHandler h = handler();
            if (paged && slot == PREV && page > 0) page--;
            else if (paged && slot == NEXT && (page + 1) * PER_PAGE < h.getSlots()) page++;
            else if (slot >= 0 && slot < perPage() && type == ClickType.PICKUP && allowed(sp, owner, "seize")) {
                int real = page * perPage() + slot;
                if (real < h.getSlots()) {
                    ItemStack taken = h.extractItem(real, h.getStackInSlot(real).getCount(), false);
                    if (!taken.isEmpty()) {
                        String desc = taken.getCount() + "x " + taken.getHoverName().getString();
                        if (!sp.getInventory().add(taken)) sp.drop(taken, false);
                        Warehouse.log(sp.getServer(), "[court] Sheriff " + sp.getGameProfile().getName() + " seized " + desc + " from " + ownerName + "'s " + where);
                        sp.sendSystemMessage(Theme.msg("Seized " + desc + "."));
                    }
                }
            }
            refresh();
            sendAllDataToRemote();
        }
        @Override public ItemStack quickMoveStack(Player p, int i) { return ItemStack.EMPTY; }
        @Override public boolean stillValid(Player p) { return valid(p); }
    }

    // ---- impound ----

    static boolean contains(CompoundTag t, ServerLevel level, BlockPos b) {
        return level.dimension().location().toString().equals(t.getString("dim"))
                && b.getX() >= t.getInt("x1") && b.getX() <= t.getInt("x2") && b.getY() >= t.getInt("y1") - 2 && b.getY() <= t.getInt("y2") + 2
                && b.getZ() >= t.getInt("z1") && b.getZ() <= t.getInt("z2");
    }

    /** Owner of an impounded ship that has no AeroClaims claim. */
    public static final UUID NO_OWNER = new UUID(0, 0);

    /**
     * The owner of the ship at pos if that ship sits in an impound area, else null. Unclaimed ships in an impound lot
     * return NO_OWNER: they're locked for everyone but the Sheriff. Claimed ones are recorded so the owner can pay.
     */
    public static UUID impoundedOwner(ServerLevel level, BlockPos pos) {
        PPData d = PPData.get(level.getServer());
        if (d.services.values().stream().noneMatch(t -> Services.IMPOUND.equals(t.getString("type")))) return null;
        if (!AeroCompat.isShip(level, pos)) return null;
        BlockPos world = AeroCompat.worldPos(level, pos);
        if (world == null) return null;
        boolean inLot = false;
        for (CompoundTag t : d.services.values())
            if (Services.IMPOUND.equals(t.getString("type")) && contains(t, level, world)) { inLot = true; break; }
        if (!inLot) return null;
        UUID owner = AeroCompat.shipOwner(level, pos);
        if (owner == null) return NO_OWNER;
        String ship = AeroCompat.shipId(level, pos);
        if (ship != null) { // owner + when it was last seen in the lot; /impound pay only counts ships seen there recently
            CompoundTag imp = d.extra.getCompound("impounded");
            CompoundTag e = new CompoundTag();
            e.putString("owner", owner.toString());
            e.putLong("seen", System.currentTimeMillis());
            imp.put(ship, e);
            d.extra.put("impounded", imp);
            d.setDirty();
        }
        return owner;
    }

    /** True when this player is locked out of the ship block at pos because it's impounded and unpaid. */
    public static boolean lockedOut(ServerPlayer p, BlockPos pos) {
        UUID owner = impoundedOwner(p.serverLevel(), pos);
        if (owner == null || isSheriff(p)) return false;
        if (owner.equals(NO_OWNER)) {
            p.sendSystemMessage(Theme.msg("This ship is impounded and has no registered owner. Ask the Sheriff."));
            return true;
        }
        String ship = AeroCompat.shipId(p.serverLevel(), pos);
        long pass = ship == null ? 0 : PPData.get(p.getServer()).extra.getCompound("impoundPasses").getLong(ship);
        if (pass > System.currentTimeMillis() && (owner.equals(p.getUUID()) || Opac.sameParty(p.getServer(), owner, p.getUUID()))) return false;
        p.sendSystemMessage(Theme.msg(owner.equals(p.getUUID())
                ? "Your ship is impounded. Pay " + Economies.fmt(Config.IMPOUND_FEE.get()) + " with /impound pay to take it back."
                : "This ship is impounded."));
        return true;
    }

    /** Pays the fee for each of the player's impounded ships that isn't already unlocked; unlocks each for impoundUnlockMinutes. */
    public static String pay(ServerPlayer p) {
        PPData d = PPData.get(p.getServer());
        CompoundTag imp = d.extra.getCompound("impounded"), passes = d.extra.getCompound("impoundPasses");
        long now = System.currentTimeMillis();
        java.util.List<String> mine = new java.util.ArrayList<>();
        imp.getAllKeys().removeIf(k -> imp.getCompound(k).getLong("seen") < now - 15 * 60_000L); // moved out or long gone
        for (String ship : imp.getAllKeys())
            if (imp.getCompound(ship).getString("owner").equals(p.getUUID().toString()) && passes.getLong(ship) <= now) mine.add(ship);
        if (mine.isEmpty()) return "None of your ships was seen in an impound lot in the last 15 minutes. If one is there, right-click it first.";
        long fee = Config.IMPOUND_FEE.get() * mine.size();
        if (!Payments.tryCharge(p.getServer(), p, fee, Treasury.FEES))
            return "You need " + Economies.fmt(fee) + " to pay the impound fee for " + mine.size() + " ship(s).";
        int minutes = Config.IMPOUND_UNLOCK_MINUTES.get();
        for (String ship : mine) { passes.putLong(ship, now + minutes * 60_000L); imp.remove(ship); }
        passes.getAllKeys().removeIf(k -> passes.getLong(k) < now);
        d.extra.put("impoundPasses", passes);
        d.extra.put("impounded", imp);
        d.setDirty();
        Warehouse.log(p.getServer(), "[gov] " + p.getGameProfile().getName() + " paid the impound fee " + fee + " for " + mine.size() + " ship(s)");
        return "Paid " + Economies.fmt(fee) + ". " + (mine.size() == 1 ? "Your ship is" : "Your " + mine.size() + " ships are") + " unlocked for " + minutes + " minutes, so fly out.";
    }

    /** Sheriff with a move warrant on the ship's owner may use its controls and fuel parts (not its storage). */
    public static boolean mayUseShip(ServerPlayer p, BlockPos pos) {
        UUID owner = AeroCompat.shipOwner(p.serverLevel(), pos);
        return owner != null && allowed(p, owner, "move") && !isStorage(p.serverLevel(), pos);
    }

    /** Sheriff with a break warrant on whoever owns pos (land or ship). */
    public static boolean mayBreak(ServerPlayer p, BlockPos pos) {
        return allowed(p, ownerAt(p.serverLevel(), pos), "break");
    }

    public static void logBreak(ServerPlayer p, BlockPos pos) {
        UUID owner = ownerAt(p.serverLevel(), pos);
        Warehouse.log(p.getServer(), "[court] Sheriff " + p.getGameProfile().getName() + " broke "
                + p.serverLevel().getBlockState(pos).getBlock().getName().getString() + " at " + pos.toShortString()
                + " owned by " + dev.neoplex.core.land.LandNames.ownerName(p.getServer(), owner) + " (warrant)");
    }

    private Law() {}
}
