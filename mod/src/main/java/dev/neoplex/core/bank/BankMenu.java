package dev.neoplex.core.bank;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Economy;
import dev.neoplex.core.economy.NumismaticsEconomy;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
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
 *  Row 1: balance, debt, credit left, interest           Row 2: deposit all coins, withdraw one of each coin
 *  Row 3: pay all debt, pay 64, close
 */
public final class BankMenu extends ChestMenu {
    private static final int BALANCE = 1, DEBT = 3, CREDIT = 5, INTEREST = 7;
    private static final int DEPOSIT = 10, FIRST_COIN = 12; // coins in slots 12..17, smallest first
    private static final int PAY_ALL = 21, PAY_64 = 23, CLOSE = 26;

    private final ServerPlayer player;
    private final SimpleContainer display;
    private final List<String> coinIds; // smallest first

    public static void open(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new BankMenu(id, inv, (ServerPlayer) p),
                Component.literal("Bank")));
    }

    private BankMenu(int id, Inventory inv, ServerPlayer player) {
        this(id, inv, player, new SimpleContainer(27));
    }

    private BankMenu(int id, Inventory inv, ServerPlayer player, SimpleContainer display) {
        super(MenuType.GENERIC_9x3, id, inv, display, 3);
        this.player = player;
        this.display = display;
        List<String> ids = new ArrayList<>(NumismaticsEconomy.COINS.keySet());
        java.util.Collections.reverse(ids);
        this.coinIds = Economies.get().name().equals("numismatics") ? ids : List.of();
        refresh();
    }

    private void refresh() {
        Economy eco = Economies.get();
        PlayerRecord r = PPData.get(player.getServer()).player(player.getUUID());
        boolean near = BankService.nearTerminal(player);
        String needTerminal = "Stand within " + Config.TERMINAL_RANGE.get() + " blocks of a bank terminal";
        display.clearContent();

        display.setItem(BALANCE, icon(Items.GOLD_INGOT, "Balance: " + Economies.fmt(eco.bank(player.getUUID())), ChatFormatting.GOLD,
                "Carried coins: " + Economies.fmt(eco.carried(player))));
        display.setItem(DEBT, icon(Items.REDSTONE, "Debt: " + Economies.fmt(r.debt), r.debt > 0 ? ChatFormatting.RED : ChatFormatting.GREEN,
                Config.AUTO_REPAY_FROM_BANK.get() ? "Money in your bank pays it off automatically" : "Pay it off below"));
        display.setItem(CREDIT, icon(Items.PAPER, "Credit left: " + Economies.fmt(Math.max(0, Config.CREDIT_LIMIT.get() - r.debt)), ChatFormatting.AQUA,
                "Limit " + Economies.fmt(Config.CREDIT_LIMIT.get()),
                "Card purchases go on credit when your balance runs short"));
        display.setItem(INTEREST, icon(Items.CLOCK, "Interest: " + Config.INTEREST_PERCENT_PER_DAY.get() + "% a day", ChatFormatting.YELLOW,
                "Charged on debt once a day"));

        if (!coinIds.isEmpty()) {
            display.setItem(DEPOSIT, icon(Items.HOPPER, "Deposit all coins", ChatFormatting.GREEN,
                    near ? "Puts every coin you carry into the bank" : needTerminal));
            for (int i = 0; i < coinIds.size(); i++) {
                String id = coinIds.get(i);
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
                int value = NumismaticsEconomy.COINS.get(id);
                display.setItem(FIRST_COIN + i, icon(item, "Withdraw " + item.getDescription().getString(), ChatFormatting.WHITE,
                        "Worth " + Economies.fmt(value),
                        near ? "Left-click: 1   Right-click: 8" : needTerminal));
            }
        }
        display.setItem(PAY_ALL, icon(Items.EMERALD_BLOCK, "Pay all debt from bank", ChatFormatting.GREEN));
        display.setItem(PAY_64, icon(Items.EMERALD, "Pay " + Economies.fmt(64) + " of debt from bank", ChatFormatting.GREEN));
        display.setItem(CLOSE, icon(Items.BARRIER, "Close", ChatFormatting.GRAY));
        broadcastChanges();
    }

    private static ItemStack icon(Item item, String name, ChatFormatting color, String... lore) {
        ItemStack s = new ItemStack(item);
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(color).withStyle(st -> st.withItalic(false)));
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
        if (slot == PAY_ALL || slot == PAY_64) {
            long paid = BankService.repayFromBank(server, player.getUUID(), slot == PAY_ALL ? Long.MAX_VALUE : 64);
            say(paid > 0 ? "Paid " + Economies.fmt(paid) + " of debt." : "Nothing paid: no debt, or no money in the bank.");
        } else if (slot == DEPOSIT && !coinIds.isEmpty()) {
            if (!BankService.nearTerminal(player)) { say("Go to a bank terminal to deposit coins."); return; }
            long carried = eco.carried(player);
            long taken = eco.takeCarried(player, carried);
            eco.depositBank(player.getUUID(), taken);
            say(taken > 0 ? "Deposited " + Economies.fmt(taken) + "." : "You have no coins to deposit.");
        } else if (slot >= FIRST_COIN && slot < FIRST_COIN + coinIds.size()) {
            if (!BankService.nearTerminal(player)) { say("Go to a bank terminal to withdraw coins."); return; }
            if (Config.AUTO_REPAY_FROM_BANK.get()) BankService.repayFromBank(server, player.getUUID(), Long.MAX_VALUE); // debt first
            String id = coinIds.get(slot - FIRST_COIN);
            int value = NumismaticsEconomy.COINS.get(id);
            int count = rightClick ? 8 : 1;
            long taken = eco.withdrawBank(player.getUUID(), (long) value * count);
            int coins = (int) (taken / value);
            long change = taken - (long) coins * value;
            if (change > 0) eco.depositBank(player.getUUID(), change);
            if (coins == 0) { say("Not enough money in the bank for that coin."); }
            else {
                ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)), coins);
                if (!player.getInventory().add(stack)) player.drop(stack, false);
                say("Withdrew " + coins + " x " + stack.getHoverName().getString() + ".");
            }
        } else {
            return;
        }
        refresh();
    }

    private void say(String text) {
        player.displayClientMessage(Component.literal(text), true);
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
        display.clearContent(); // display items must never drop or end up in an inventory
        super.removed(p);
    }
}
