package dev.neoplex.core.market;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.net.LecternPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A certified government market counter. Top: status. Middle: what's on this counter's shelf, with the price to
 * buy. Selling: shift-click a stack in your own inventory. One price both ways, from warehouse stock.
 */
public final class CounterMenu extends ChestMenu {
    private static final int HELP = 0, TAKE = 2, STATUS = 4, PICKUP_CLOUD = 6, CLOSE = 8;
    /** The drawn screen's Sell buttons: sent in place of an amount, avoiding button 2 (real middle-click). */
    public static final int SELL_ALL = -1, SELL_ONE = -2;
    private static final int FIRST = 9, PER_PAGE = 36, PREV = 45, SELL_INFO = 49, NEXT = 53;

    private final ServerPlayer player;
    private final SimpleContainer display;
    private final String counterName;
    private List<String> ids = List.of();
    private java.util.Set<String> importIds = java.util.Set.of();
    private int page;
    private final net.minecraft.server.level.ServerLevel level;
    private final net.minecraft.core.BlockPos lectern;
    private String say = "";
    private int ticks, seen, saidCount;

    public static void open(ServerPlayer player, String counterName, net.minecraft.core.BlockPos lectern) {
        PPData.Counter c = PPData.get(player.getServer()).counters.get(counterName);
        boolean farm = c != null && "farm".equals(c.kind);
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new CounterMenu(id, inv, (ServerPlayer) p, counterName, lectern, new SimpleContainer(54)),
                Component.literal((farm ? "Farmer's market: " : "Government market: ") + counterName)));
    }

    private CounterMenu(int id, Inventory inv, ServerPlayer player, String counterName, net.minecraft.core.BlockPos lectern, SimpleContainer display) {
        super(MenuType.GENERIC_9x6, id, inv, display, 6);
        this.player = player;
        this.display = display;
        this.counterName = counterName;
        this.level = player.serverLevel();
        this.lectern = lectern;
        refresh();
    }

    private PPData.Counter counter() {
        return PPData.get(player.getServer()).counters.get(counterName);
    }

    private void refresh() {
        MinecraftServer server = player.getServer();
        display.clearContent();
        PPData.Counter c = counter();
        if (c == null) { player.closeContainer(); return; }
        Warehouse.refreshIfOlder(server, 20);
        display.setItem(HELP, icon(new ItemStack(Items.BOOK), "How this counter works", ChatFormatting.YELLOW,
                "Buy: click an item below.",
                "  Left = one bundle, right = more, shift = most.",
                "Sell: shift-click a stack in your inventory.",
                "One price both ways. It falls as the",
                "warehouse fills and rises as it empties."));
        int pct = Warehouse.slotsTotal() == 0 ? 0 : 100 * Warehouse.slotsUsed() / Warehouse.slotsTotal();
        display.setItem(STATUS, icon(new ItemStack(Items.CHEST), Warehouse.isOpen() ? "Market open" : "Market closed",
                Warehouse.isOpen() ? ChatFormatting.GREEN : ChatFormatting.RED,
                "Warehouse " + pct + "% full",
                "Treasury: " + Economies.fmt(Treasury.balance(server)),
                Warehouse.stockKeys(c).isEmpty() ? "This counter has no Stock chest yet" : "This counter buys, and sells what's in stock"));
        boolean take = CounterBook.mayTake(player, counterName);
        if (take) display.setItem(TAKE, icon(new ItemStack(Items.WRITTEN_BOOK), "Take the book", ChatFormatting.YELLOW,
                "The counter closes until you put", "it back on a lectern."));
        int pending = CloudPickup.pendingCount(server, player.getUUID());
        if (pending > 0) display.setItem(PICKUP_CLOUD, icon(new ItemStack(Items.CHEST_MINECART),
                "Ready for Pickup (" + pending + ")", ChatFormatting.GREEN,
                "Your waiting Create delivery orders.",
                "Click to move them into your inventory."));
        display.setItem(CLOSE, icon(new ItemStack(Items.BARRIER), "Close", ChatFormatting.GRAY));

        boolean farm = "farm".equals(c.kind);
        Map<String, ItemStack> shelf = Warehouse.shelf(server, c);
        ids = new ArrayList<>(shelf.keySet());
        java.util.Set<String> imp = new java.util.HashSet<>();
        if (farm) for (String id : Warehouse.imports()) if (!shelf.containsKey(id)) { ids.add(id); imp.add(id); }
        importIds = imp;
        int pages = Math.max(1, (ids.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.min(page, pages - 1);
        for (int i = 0; i < PER_PAGE; i++) {
            int k = page * PER_PAGE + i;
            if (k >= ids.size()) break;
            String id = ids.get(k);
            if (importIds.contains(id)) {
                ItemStack s = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id)));
                display.setItem(FIRST + i, icon(s, s.getHoverName().getString(), ChatFormatting.WHITE,
                        "Imported from " + dev.neoplex.core.Config.MAINLAND_NAME.get() + ": never runs out",
                        offers(id, n -> Warehouse.importPrice(id, n))));
                continue;
            }
            ItemStack sample = shelf.get(id);
            boolean food = sample.has(DataComponents.FOOD);
            ItemStack show = sample.copyWithCount(Math.min(64, Math.max(1, sample.getCount())));
            display.setItem(FIRST + i, icon(show, sample.getHoverName().getString(), ChatFormatting.WHITE,
                    "Price: " + PriceBook.fmtUnit(Warehouse.price(id)) + " each" + (Vintage.ages(id) ? " + aged-goods surcharge (sold fresh)" : food ? " + food surcharge" : ""),
                    offers(id, n -> Warehouse.buyQuote(id, n, food)),
                    "In stock here: " + dev.neoplex.core.rules.StockMath.amount(sample.getCount(), sample.getMaxStackSize()), "Warehouse stock: " + dev.neoplex.core.rules.StockMath.amount(Warehouse.stock(id), sample.getMaxStackSize())));
        }
        if (page > 0) display.setItem(PREV, icon(new ItemStack(Items.ARROW), "Previous page", ChatFormatting.GRAY));
        display.setItem(SELL_INFO, farm
                ? icon(new ItemStack(Items.HOPPER), "Sell: shift-click a stack in your inventory", ChatFormatting.GOLD,
                        "Crops, food and drinks.",
                        "Prices follow supply and demand.",
                        "Check a price first with /price.")
                : icon(new ItemStack(Items.HOPPER), "Sell: shift-click a stack in your inventory", ChatFormatting.GOLD,
                        "Raw materials only (ores, stone, mob drops).",
                        "Food and farm goods go to the farmer's market.",
                        "Check a price first with /price."));
        if (page + 1 < pages) display.setItem(NEXT, icon(new ItemStack(Items.ARROW), "Next page", ChatFormatting.GRAY));
        seen = mine();
        broadcastChanges();
        if (LecternPayload.wanted(player)) LecternPayload.send(player, containerId, view(c, farm, shelf, pages, pct, take));
    }

    /** The same things as numbers, for the screen Neoplex Core draws. */
    private CompoundTag view(PPData.Counter c, boolean farm, Map<String, ItemStack> shelf, int pages, int pct, boolean take) {
        long cash = dev.neoplex.core.economy.Purse.cash(player);
        CompoundTag t = new CompoundTag();
        var b = dev.neoplex.core.building.Buildings.get(player.getServer(), counterName);
        t.putString("kind", farm ? "farm" : "market");
        t.putString("name", b == null ? counterName : dev.neoplex.core.building.Buildings.name(b));
        t.putBoolean("open", Warehouse.isOpen());
        t.putBoolean("buys", !Warehouse.stockKeys(c).isEmpty());
        t.putBoolean("sells", !Warehouse.stockKeys(c).isEmpty());
        t.putInt("full", pct);
        t.putLong("treasury", Treasury.balance(player.getServer()));
        t.putLong("cash", cash);
        if (Warehouse.closedTo(player, c)) t.putString("below", "Your bank is below zero");
        t.putInt("page", page);
        t.putInt("pages", pages);
        t.putInt("take", take ? TAKE : -1);
        t.putInt("pickups", CloudPickup.pendingCount(player.getServer(), player.getUUID()));
        t.putString("say", say);
        t.putInt("said", saidCount);
        ListTag goods = new ListTag();
        for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < ids.size(); i++) {
            String id = ids.get(page * PER_PAGE + i);
            boolean imported = importIds.contains(id);
            ItemStack sample = shelf.get(id);
            boolean food = !imported && sample.has(DataComponents.FOOD);
            CompoundTag g = new CompoundTag();
            g.putInt("slot", FIRST + i);
            g.putString("id", id);
            g.putInt("left", imported ? -1 : sample.getCount());
            g.putString("extra", imported ? "From " + dev.neoplex.core.Config.MAINLAND_NAME.get() : Vintage.ages(id) ? "Includes the aged goods surcharge" : food ? "Includes the food surcharge" : "");
            java.util.function.IntToLongFunction cost = n -> imported ? Warehouse.importPrice(id, n) : Warehouse.buyQuote(id, n, food);
            int bundle = MarketList.bundle(id);
            int[] ns = MarketList.amounts(id);
            long[] costs = new long[ns.length];
            for (int k = 0; k < ns.length; k++) {
                int n = imported ? ns[k] : Math.max(bundle, Math.min(ns[k], sample.getCount()) / bundle * bundle);
                while (n > bundle && cost.applyAsLong(n) > cash) n -= bundle; // as many as the cash buys, like the sale itself
                ns[k] = n;
                costs[k] = cost.applyAsLong(n);
            }
            g.putInt("bundle", bundle);
            g.putIntArray("n", ns);
            g.putLongArray("cost", costs);
            goods.add(g);
        }
        t.put("goods", goods);
        ListTag offers = new ListTag();
        for (int s = 54; s < slots.size(); s++) {
            ItemStack st = slots.get(s).getItem();
            CompoundTag o = new CompoundTag();
            if (!st.isEmpty()) {
                String why = Warehouse.refuses(c, st);
                if (why != null) o.putString("why", why);
                else {
                    int[] ns = sales(st);
                    if (ns.length == 0) { o.putString("why", "Sells " + MarketList.bundle(PriceBook.id(st)) + " at a time"); offers.add(o); continue; }
                    long[] pays = new long[ns.length];
                    for (int k = 0; k < ns.length; k++) pays[k] = Warehouse.offer(player, c, st.copyWithCount(ns[k]));
                    if (pays[0] < 1) { o.putString("why", Warehouse.targetPrice(PriceBook.id(st)) * ns[0] < 1 ? "Worth less than 1 Plex" : "The market has too much"); offers.add(o); continue; }
                    o.putIntArray("n", ns);
                    o.putLongArray("pay", pays);
                    if (farm) o.putInt("vintage", Vintage.of(st, level));
                }
            }
            offers.add(o);
        }
        t.put("offers", offers);
        return t;
    }

    private long askedAt;

    /** Answers the All Items tab. At most a few times a second, so a held key can't flood the server. */
    public void ask(String what) {
        long now = System.currentTimeMillis();
        if (!dev.neoplex.core.Gate.on || now - askedAt < 100) return;
        askedAt = now;
        CompoundTag t = what.equals("list") ? MarketInfo.list() : what.startsWith("i:") ? MarketInfo.item(player.getServer(), what.substring(2)) : null;
        if (t != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, new LecternPayload.Info(t));
    }

    /** The amounts this item can sell in: one bundle, this stack, and all the player carries, in whole bundles. Part stacks count together. Empty when that's less than a bundle. */
    private int[] sales(ItemStack st) {
        String id = PriceBook.id(st);
        int bundle = MarketList.bundle(id), all = carried(st) / bundle * bundle;
        if (all == 0) return new int[0];
        all = Warehouse.worthSelling(id, all);
        return new int[] {bundle, Math.min(all, Math.max(bundle, st.getCount() / bundle * bundle)), all};
    }

    /** Whether two stacks sell together: exact match normally, or matching item + same Vintage on a farmer's market counter. */
    private boolean sameGood(ItemStack a, ItemStack b) {
        if (ItemStack.isSameItemSameComponents(a, b)) return true;
        PPData.Counter c = counter();
        if (c == null || !"farm".equals(c.kind) || !ItemStack.isSameItem(a, b)) return false;
        return Vintage.aging(a) && Vintage.aging(b) && Warehouse.tradable(a) && Warehouse.tradable(b)
                && Vintage.of(a, level) == Vintage.of(b, level);
    }

    /** How many of this item (and same Vintage on a farmer's market) the player carries. */
    private int carried(ItemStack st) {
        int n = 0;
        for (int s = 54; s < slots.size(); s++) if (sameGood(st, slots.get(s).getItem())) n += slots.get(s).getItem().getCount();
        return n;
    }

    /** Sells n of a stack, taking from the clicked slot first and then from the same item (or same Vintage) in other slots. */
    private void sell(PPData.Counter c, int slot, int n) {
        ItemStack kind = slots.get(slot).getItem().copy();
        n = Math.min(n, carried(kind));
        if (kind.isEmpty() || n <= 0) return;
        ItemStack part = kind.copyWithCount(n);
        tell(Warehouse.sell(player, c, part)); // takes what it bought out of the part
        int sold = n - part.getCount();
        for (int k = -1; k < slots.size() - 54 && sold > 0; k++) {
            Slot s = slots.get(k < 0 ? slot : 54 + k);
            if (!sameGood(kind, s.getItem())) continue;
            int take = Math.min(sold, s.getItem().getCount());
            s.getItem().shrink(take);
            s.setChanged();
            sold -= take;
        }
        refresh();
    }

    /** Changes when the player's items (their Vintage too) or cash do, so the prices beside them stay right. */
    private int mine() {
        int h = Long.hashCode(dev.neoplex.core.economy.Purse.cash(player));
        for (int s = 54; s < slots.size(); s++) { ItemStack st = slots.get(s).getItem(); h = h * 31 + (st.isEmpty() ? 0 : (ItemStack.hashItemAndComponents(st) * 31 + st.getCount()) * 31 + Vintage.of(st, level)); }
        return h;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (player != null && ++ticks % 10 == 0 && LecternPayload.wanted(player) && player.containerMenu == this && mine() != seen) refresh();
    }

    private void tell(Component line) {
        say = line.getString();
        saidCount++;
        player.sendSystemMessage(line);
    }

    /** "Left: 8 for 9 Plex   Right: 32 for 36 Plex   Shift: ..." */
    private static String offers(String id, java.util.function.IntToLongFunction cost) {
        int[] ns = MarketList.amounts(id);
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < ns.length; k++) b.append(k == 0 ? "Left: " : k == 1 && ns.length > 2 ? "   Right: " : "   Shift: ").append(ns[k]).append(" for ").append(Economies.fmt(cost.applyAsLong(ns[k])));
        return b.toString();
    }

    private static ItemStack icon(ItemStack s, String name, ChatFormatting color, String... lore) {
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(dev.neoplex.core.Theme.style(color)).withStyle(st -> st.withItalic(false)));
        List<Component> lines = new ArrayList<>();
        for (String l : lore) lines.add(Component.literal(l).withStyle(ChatFormatting.GRAY).withStyle(st -> st.withItalic(false)));
        if (!lines.isEmpty()) s.set(DataComponents.LORE, new ItemLore(lines));
        return s;
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player p) {
        PPData.Counter c = counter();
        if (c == null) { player.closeContainer(); return; }
        if (slot >= 54 && slot < slots.size()) {
            ItemStack stack = slots.get(slot).getItem();
            if (type == ClickType.QUICK_MOVE) {
                if (!stack.isEmpty()) {
                    int[] ns = sales(stack);
                    sell(c, slot, ns.length == 0 ? stack.getCount() : ns[1]); // too few: the sale says how many it takes
                }
            } else if (type == ClickType.CLONE && button == SELL_ALL && !stack.isEmpty()) {
                int[] ns = sales(stack);
                if (ns.length > 0) sell(c, slot, ns[2]);
            } else if (type == ClickType.CLONE && button == SELL_ONE && !stack.isEmpty()) {
                int[] ns = sales(stack);
                if (ns.length > 0) sell(c, slot, ns[0]);
            } else if (type == ClickType.CLONE && button != 2 && java.util.Arrays.stream(sales(stack)).anyMatch(n -> n == button)) {
                sell(c, slot, button); // older clients send the amount; a real middle click is button 2, never accepted
            } else if (type != ClickType.PICKUP_ALL && type != ClickType.QUICK_CRAFT) {
                super.clicked(slot, button, type, p); // normal moves inside your own inventory
            }
            sendAllDataToRemote();
            return;
        }
        if (slot >= 0 && slot < 54 && (type == ClickType.PICKUP || type == ClickType.QUICK_MOVE)) {
            if (slot == CLOSE) { player.closeContainer(); return; }
            if (slot == PICKUP_CLOUD && CloudPickup.pendingCount(player.getServer(), player.getUUID()) > 0) {
                int got = CloudPickup.claim(player);
                int left = CloudPickup.pendingCount(player.getServer(), player.getUUID());
                tell(Component.literal(got > 0
                        ? "Picked up " + got + " waiting order(s)." + (left > 0 ? " (" + left + " left: inventory full.)" : "")
                        : "Make room in your inventory to pick up your waiting order(s)."));
                refresh();
                sendAllDataToRemote();
                return;
            }
            if (slot == TAKE && CounterBook.mayTake(player, counterName)) {
                player.closeContainer();
                player.sendSystemMessage(dev.neoplex.core.Theme.msg(CounterBook.take(player, level, lectern, counterName)));
                return;
            }
            if (slot == PREV && page > 0) { page--; refresh(); }
            else if (slot == NEXT) { page++; refresh(); }
            else if (slot >= FIRST && slot < FIRST + PER_PAGE) {
                int k = page * PER_PAGE + slot - FIRST;
                if (k < ids.size()) {
                    String id = ids.get(k);
                    int[] ns = MarketList.amounts(id);
                    int n = ns[type == ClickType.QUICK_MOVE ? ns.length - 1 : button == 1 ? Math.min(1, ns.length - 1) : 0];
                    tell(importIds.contains(id) ? Warehouse.buyImport(player, c, id, n) : Warehouse.buy(player, c, id, n));
                    refresh();
                }
            }
        }
        sendAllDataToRemote();
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        return p.isAlive() && p.level() == level && p.blockPosition().distSqr(lectern) <= 64.0
                && counter() != null && counterName.equals(CounterBook.at(level, lectern)); // closes when the book is taken or player walks away
    }

    @Override
    public void removed(Player p) {
        display.clearContent();
        super.removed(p);
    }
}
