package dev.neoplex.core.bank;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Economy;
import dev.neoplex.core.economy.Statement;
import dev.neoplex.core.market.CounterBook;
import dev.neoplex.core.net.LecternPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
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
import java.util.List;

/**
 * The /bank screen. A vanilla 3-row chest menu filled with display items, so it needs no client mod.
 * Clicks on the top 27 slots are buttons; nothing can be taken out of or put into them.
 *
 *  Row 1: balance, how cards pay                          Row 2: deposit all coins, withdraw one of each coin
 *  Row 3: take the book, which money pays bills first, close
 */
public final class BankMenu extends ChestMenu {
    private static final int BALANCE = 1, CREDIT = 5;
    private static final int DEPOSIT = 10, FIRST_COIN = 12; // coins in slots 12..17, smallest first
    private static final int TAKE = 18, ORDER = 19, CLOSE = 26;

    private final ServerPlayer player;
    private final SimpleContainer display;
    private final List<String> coinIds; // smallest first

    /** Opened from a certified bank book on a lectern or from an ATM; ctx says where coins go. */
    public static void open(ServerPlayer player, AtmService.Context ctx) { open(player, ctx, null, null); }

    /** From a bank book: which book, and the lectern it's on. */
    public static void open(ServerPlayer player, AtmService.Context ctx, String book, net.minecraft.core.BlockPos lectern) {
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new BankMenu(id, inv, (ServerPlayer) p, ctx, book, lectern),
                Component.literal(ctx.label())));
    }

    private final AtmService.Context ctx;
    private final String book;
    private final net.minecraft.server.level.ServerLevel level;
    private final net.minecraft.core.BlockPos lectern;
    private String said = "";
    private int saidCount;

    private BankMenu(int id, Inventory inv, ServerPlayer player, AtmService.Context ctx, String book, net.minecraft.core.BlockPos lectern) {
        this(id, inv, player, new SimpleContainer(27), ctx, book, lectern);
    }

    private BankMenu(int id, Inventory inv, ServerPlayer player, SimpleContainer display, AtmService.Context ctx, String book, net.minecraft.core.BlockPos lectern) {
        super(MenuType.GENERIC_9x3, id, inv, display, 3);
        this.book = book;
        this.lectern = lectern;
        this.level = player.serverLevel();
        this.player = player;
        this.ctx = ctx;
        this.display = display;
        List<String> ids = new ArrayList<>(Economies.coins().keySet());
        java.util.Collections.reverse(ids);
        // Without a cash drawer, coins only move through Numismatics itself.
        this.coinIds = ctx.drawer() != null || Economies.get().name().equals("numismatics") ? ids : List.of();
        refresh();
    }

    private void refresh() {
        Economy eco = Economies.get();
        PlayerRecord r = PPData.get(player.getServer()).player(player.getUUID());
        boolean near = true;
        String needTerminal = "Stand within " + Config.TERMINAL_RANGE.get() + " blocks of a bank terminal";
        display.clearContent();

        long balance = BankService.balance(player.getServer(), player.getUUID());
        display.setItem(BALANCE, icon(Items.GOLD_INGOT, "Balance: " + Economies.fmt(balance), balance < 0 ? ChatFormatting.RED : ChatFormatting.GOLD,
                "Carried coins: " + Economies.fmt(eco.carried(player))));
        display.setItem(CREDIT, icon(Items.PAPER, "Cards spend what's in your bank", ChatFormatting.AQUA,
                "Only bills you can't pay take it below zero"));

        if (!coinIds.isEmpty()) {
            display.setItem(DEPOSIT, icon(Items.HOPPER, "Deposit all coins", ChatFormatting.GREEN,
                    near ? "Puts every coin you carry into the bank" : needTerminal));
            for (int i = 0; i < coinIds.size(); i++) {
                String id = coinIds.get(i);
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
                int value = Economies.coins().get(id);
                display.setItem(FIRST_COIN + i, icon(item, "Withdraw " + item.getDescription().getString(), ChatFormatting.WHITE,
                        "Worth " + Economies.fmt(value),
                        near ? "Left-click: 1   Right-click: 8" : needTerminal));
            }
        }
        display.setItem(ORDER, icon(r.cashFirst ? Items.GOLD_NUGGET : Items.GOLD_BLOCK,
                "Pay with: " + (r.cashFirst ? "cash first, then bank" : "bank first, then cash"), ChatFormatting.YELLOW,
                "Used for fines and death costs", "Click to switch"));
        boolean take = book != null && CounterBook.mayTake(player, book);
        if (take) display.setItem(TAKE, icon(Items.WRITTEN_BOOK, "Take the book", ChatFormatting.YELLOW, "The bank closes until you put", "it back on a lectern."));
        display.setItem(CLOSE, icon(Items.BARRIER, "Close", ChatFormatting.GRAY));
        broadcastChanges();
        if (LecternPayload.wanted(player)) LecternPayload.send(player, containerId, view(eco, r, take));
    }

    /** The same things as numbers, for the screen Neoplex Core draws. */
    private CompoundTag view(Economy eco, PlayerRecord r, boolean take) {
        CompoundTag t = new CompoundTag();
        var b = book == null ? null : dev.neoplex.core.building.Buildings.get(player.getServer(), book);
        t.putString("kind", "bank");
        t.putString("name", b != null ? dev.neoplex.core.building.Buildings.name(b) : book != null ? book : ctx.label().startsWith("ATM") ? "ATM" : "Bank");
        t.putString("owner", ctx.owner() == null ? "" : PPData.get(player.getServer()).player(ctx.owner()).lastName);
        t.putDouble("fee", ctx.fee());
        t.putLong("bank", eco.bank(player.getUUID()));
        t.putLong("cash", eco.carried(player));
        t.putLong("debt", r.debt); // how far below zero it is; games before 0.29 show it as debt
        t.putBoolean("cashFirst", r.cashFirst);
        t.putInt("order", ORDER);
        t.putInt("deposit", coinIds.isEmpty() ? -1 : DEPOSIT);
        t.putInt("take", take ? TAKE : -1);
        t.putString("say", said);
        t.putInt("said", saidCount);
        ListTag coins = new ListTag();
        for (int i = 0; i < coinIds.size(); i++) {
            CompoundTag c = new CompoundTag();
            c.putString("id", coinIds.get(i));
            c.putInt("slot", FIRST_COIN + i);
            long value = Economies.coins().get(coinIds.get(i));
            c.putLong("value", value);
            c.putLong("one", value + (ctx.drawer() == null ? 0 : AtmService.feeOn(ctx, value)));
            c.putLong("eight", value * 8 + (ctx.drawer() == null ? 0 : AtmService.feeOn(ctx, value * 8)));
            coins.add(c);
        }
        t.put("coins", coins);
        return t;
    }

    private static ItemStack icon(Item item, String name, ChatFormatting color, String... lore) {
        ItemStack s = new ItemStack(item);
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(dev.neoplex.core.Theme.style(color)).withStyle(st -> st.withItalic(false)));
        List<Component> lines = new ArrayList<>();
        for (String l : lore) {
            MutableComponent c = Component.literal(l).withStyle(ChatFormatting.GRAY).withStyle(st -> st.withItalic(false));
            lines.add(c);
        }
        if (!lines.isEmpty()) s.set(DataComponents.LORE, new ItemLore(lines));
        return s;
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player p) {
        // Block anything that could move items into or out of the display slots.
        if (type == ClickType.QUICK_CRAFT || type == ClickType.QUICK_MOVE || type == ClickType.PICKUP_ALL) {
            sendAllDataToRemote();
            return;
        }
        if (slot < 0 || slot >= 27) {
            super.clicked(slot, button, type, p); // the player's own inventory works as normal
            return;
        }
        if (type == ClickType.PICKUP) press(slot, button == 1);
        sendAllDataToRemote();
    }

    private void press(int slot, boolean rightClick) {
        var server = player.getServer();
        Economy eco = Economies.get();
        if (slot == CLOSE) {
            player.closeContainer();
            return;
        }
        if (slot == TAKE && book != null && CounterBook.mayTake(player, book)) {
            player.closeContainer();
            player.sendSystemMessage(dev.neoplex.core.Theme.msg(CounterBook.take(player, level, lectern, book)));
            return;
        }
        if (slot == ORDER) {
            PlayerRecord r = PPData.get(server).player(player.getUUID());
            r.cashFirst = !r.cashFirst;
            PPData.get(server).setDirty();
            say("You now pay with " + (r.cashFirst ? "cash first, then your bank." : "your bank first, then cash."));
            refresh();
            return;
        }
        if (slot == DEPOSIT && !coinIds.isEmpty()) {
            if (ctx.drawer() != null) { say(AtmService.deposit(player, ctx)); refresh(); return; }
            long carried = eco.carried(player);
            long taken = eco.takeCarried(player, carried);
            long put = Statement.credit(server, player.getUUID(), Statement.Kind.DEPOSIT, taken);
            long excess = taken - put;
            if (excess > 0) {
                dev.neoplex.core.economy.Purse.addValue(player, excess);
                dev.neoplex.core.economy.Purse.sync(player);
            }
            say(put > 0
                    ? "Deposited " + Economies.fmt(put) + (excess > 0 ? " (" + Economies.fmt(excess) + " returned: bank is full)." : ".")
                    : excess > 0 ? "Your bank is full." : "You have no coins to deposit.");
        } else if (slot >= FIRST_COIN && slot < FIRST_COIN + coinIds.size()) {
            if (BankService.owed(server, player.getUUID()) > 0) { say("Your bank is below zero"); refresh(); return; }
            String id = coinIds.get(slot - FIRST_COIN);
            if (ctx.drawer() != null) { say(AtmService.withdraw(player, ctx, id, rightClick ? 8 : 1)); refresh(); return; }
            int value = Economies.coins().get(id);
            int count = rightClick ? 8 : 1;
            long taken = eco.withdrawBank(player.getUUID(), (long) value * count);
            int coins = (int) (taken / value);
            long change = taken - (long) coins * value;
            if (change > 0) {
                long putBack = eco.depositBank(player.getUUID(), change);
                if (putBack < change) {
                    dev.neoplex.core.economy.Purse.addValue(player, change - putBack);
                    dev.neoplex.core.economy.Purse.sync(player);
                }
            }
            if (coins == 0) { say("Not enough money in the bank for that coin."); }
            else {
                ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)), coins);
                dev.neoplex.core.economy.Purse.give(player, stack); // withdrawn coins go into the purse
                Statement.add(server, player.getUUID(), Statement.Kind.WITHDRAWAL, (long) coins * value);
                say("Withdrew " + coins + " x " + stack.getHoverName().getString() + ".");
            }
        } else {
            return;
        }
        refresh();
    }

    private void say(String text) {
        said = text;
        saidCount++;
        player.displayClientMessage(Component.literal(text), true);
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        if (!p.isAlive() || p.level() != level) return false;
        if (book != null) {
            return book.equals(CounterBook.at(level, lectern)) && p.blockPosition().distSqr(lectern) <= 64.0;
        }
        if (ctx.drawer() != null) {
            var atmPos = dev.neoplex.core.market.Warehouse.pos(ctx.drawer()).above();
            var atmLevel = dev.neoplex.core.market.Warehouse.level(level.getServer(), ctx.drawer());
            return atmLevel == level && p.blockPosition().distSqr(atmPos) <= 64.0
                    && AtmService.isAtm(level.getBlockState(atmPos))
                    && AtmService.savedAtm(level.getServer(), dev.neoplex.core.market.Warehouse.key(level, atmPos)) != null;
        }
        return true;
    }

    @Override
    public void removed(Player p) {
        display.clearContent(); // display items must never drop or end up in an inventory
        super.removed(p);
    }
}
