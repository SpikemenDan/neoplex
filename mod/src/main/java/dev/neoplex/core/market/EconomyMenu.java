package dev.neoplex.core.market;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The /economy screen: a 6-row chest menu. Top row: the economy as a whole. Rows 2-5: traded and
 * government-listed items with their value, base value and 24-hour change. Clicking anything draws its chart
 * (left = 24 hours, right = 7 days, shift = all time). Bottom row: pages and close.
 */
public final class EconomyMenu extends ChestMenu {
    private static final int INDEX = 2, VOLUME = 4, TREASURY = 6, HELP = 0;
    private static final int FIRST_ITEM = 9, PER_PAGE = 36;
    private static final int PREV = 45, CLOSE = 49, NEXT = 53;

    private final ServerPlayer player;
    private final SimpleContainer display;
    private final List<String> items;
    private int page;

    public static void open(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new EconomyMenu(id, inv, (ServerPlayer) p, new SimpleContainer(54)),
                Component.literal("Economy")));
    }

    private EconomyMenu(int id, Inventory inv, ServerPlayer player, SimpleContainer display) {
        super(MenuType.GENERIC_9x6, id, inv, display, 6);
        this.player = player;
        this.display = display;
        this.items = listItems(player.getServer());
        refresh();
    }

    /** Items the warehouse holds (most valuable stock first), then items with price history. */
    static List<String> listItems(MinecraftServer server) {
        PPData d = PPData.get(server);
        Warehouse.refreshIfOlder(server, 20);
        List<String> held = new ArrayList<>(Warehouse.allStock().keySet());
        held.sort((a, b) -> Double.compare(Warehouse.stock(b) * Warehouse.price(b), Warehouse.stock(a) * Warehouse.price(a)));
        Set<String> all = new LinkedHashSet<>(held);
        List<String> rest = new ArrayList<>();
        for (String id : d.hourly.keySet()) if (!PriceHistory.special(id)) rest.add(id);
        java.util.Collections.sort(rest);
        all.addAll(rest);
        all.removeIf(id -> BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(id)).isEmpty());
        return new ArrayList<>(all);
    }

    private int pages() { return Math.max(1, (items.size() + PER_PAGE - 1) / PER_PAGE); }

    private void refresh() {
        MinecraftServer server = player.getServer();
        display.clearContent();
        double index = PriceHistory.index(server);
        display.setItem(HELP, icon(new ItemStack(Items.BOOK), "How to read this", ChatFormatting.YELLOW,
                "Prices are the government price, set only",
                "by how much the warehouse holds.",
                "Buy and sell at a government market counter.",
                "Click anything for its price chart:",
                "left = 24 hours, right = 7 days, shift = all time.",
                "Any item: hold it and type /chart"));
        display.setItem(INDEX, icon(new ItemStack(Items.NETHER_STAR), "Economy index: " + String.format(Locale.ROOT, "%.0f", index), ChatFormatting.GOLD,
                "Average government price vs base value",
                "100 = at base value",
                "24h change: " + pct(PriceHistory.change24h(server, PriceHistory.ECONOMY)),
                "Click for the chart"));
        display.setItem(VOLUME, icon(new ItemStack(Items.GOLD_INGOT), "Money traded (24h): " + Economies.fmt(PriceHistory.volume24h(server)), ChatFormatting.GOLD,
                "Player trades and government market",
                "Click for the chart"));
        long[] money = dev.neoplex.core.economy.Treasury.positions(server);
        int pct = Warehouse.slotsTotal() == 0 ? 0 : 100 * Warehouse.slotsUsed() / Warehouse.slotsTotal();
        display.setItem(TREASURY, icon(new ItemStack(Items.EMERALD_BLOCK), "Treasury: " + Economies.fmt(money[0]), ChatFormatting.GOLD,
                "In banks: " + Economies.fmt(money[1]),
                "Coins in circulation: " + Economies.fmt(money[2]),
                "Owed by banks below zero: " + Economies.fmt(money[3]),
                "Warehouse: " + (Warehouse.isOpen() ? pct + "% full" : "closed"),
                "Click for the treasury chart"));

        for (int i = 0; i < PER_PAGE; i++) {
            int k = page * PER_PAGE + i;
            if (k >= items.size()) break;
            String id = items.get(k);
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
            double value = PriceBook.unitValue(server, id), base = BaseValues.of(id);
            List<String> lore = new ArrayList<>();
            lore.add("Price: " + PriceBook.fmtUnit(value) + " each");
            lore.add("Base value: " + PriceBook.fmtUnit(base));
            lore.add("Warehouse stock: " + Warehouse.stock(id) + " (normal " + Math.round(Warehouse.target(id)) + ")");
            lore.add("24h change: " + pct(PriceHistory.change24h(server, id)));
            lore.add("Left: 24h chart   Right: 7 days   Shift: all time");
            display.setItem(FIRST_ITEM + i, icon(new ItemStack(item), item.getDescription().getString(), ChatFormatting.WHITE, lore.toArray(String[]::new)));
        }
        if (page > 0) display.setItem(PREV, icon(new ItemStack(Items.ARROW), "Previous page", ChatFormatting.GRAY));
        display.setItem(CLOSE, icon(new ItemStack(Items.BARRIER), "Close  (page " + (page + 1) + " of " + pages() + ")", ChatFormatting.GRAY));
        if (page + 1 < pages()) display.setItem(NEXT, icon(new ItemStack(Items.ARROW), "Next page", ChatFormatting.GRAY));
        broadcastChanges();
    }

    private static String pct(double v) {
        return Double.isNaN(v) ? "no history yet" : (v >= 0 ? "+" : "") + String.format(Locale.ROOT, "%.1f%%", v);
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
        if (slot < 0 || slot >= 54) {
            if (type != ClickType.QUICK_MOVE && type != ClickType.PICKUP_ALL && type != ClickType.QUICK_CRAFT) super.clicked(slot, button, type, p);
            sendAllDataToRemote();
            return;
        }
        if (type == ClickType.PICKUP || type == ClickType.QUICK_MOVE) {
            ChartMap.Range range = type == ClickType.QUICK_MOVE ? ChartMap.Range.ALL : button == 1 ? ChartMap.Range.WEEK : ChartMap.Range.DAY;
            press(slot, range);
        }
        sendAllDataToRemote();
    }

    private void press(int slot, ChartMap.Range range) {
        if (slot == CLOSE) { player.closeContainer(); return; }
        if (slot == PREV && page > 0) { page--; refresh(); return; }
        if (slot == NEXT && page + 1 < pages()) { page++; refresh(); return; }
        String key = null, name = null;
        if (slot == INDEX) { key = PriceHistory.ECONOMY; name = "Economy index"; }
        else if (slot == VOLUME) { key = PriceHistory.VOLUME; name = "Money traded"; }
        else if (slot == TREASURY) { key = PriceHistory.MONEY + "treasury"; name = "Treasury"; }
        else if (slot >= FIRST_ITEM && slot < FIRST_ITEM + PER_PAGE) {
            int k = page * PER_PAGE + slot - FIRST_ITEM;
            if (k < items.size()) {
                key = items.get(k);
                name = BuiltInRegistries.ITEM.get(ResourceLocation.parse(key)).getDescription().getString();
            }
        }
        if (key == null) return;
        player.closeContainer();
        ChartMap.show(player, key, name, range);
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        return p.isAlive();
    }

    @Override
    public void removed(Player p) {
        display.clearContent();
        super.removed(p);
    }
}
