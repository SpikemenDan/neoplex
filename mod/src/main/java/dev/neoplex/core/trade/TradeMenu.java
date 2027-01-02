package dev.neoplex.core.trade;

import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.market.PriceBook;
import dev.neoplex.core.net.TradePayload;
import dev.neoplex.core.rules.PlexSign;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One player's view of a trade, drawn in a vanilla 6-row chest so no client mod is needed.
 *
 *   cols 0-3, rows 0-3: your offer (real slots)   col 4: divider   cols 5-8, rows 0-3: their offer (view only)
 *   row 4: +1 +8 +64 +512 money buttons (right-click takes away), your money, ..., their money
 *   row 5: your offer's market value (bottom-left), accept, cancel, their accept, their offer's value (bottom-right)
 */
public final class TradeMenu extends AbstractContainerMenu {
    private static final int[] MONEY_STEPS = {1, 8, 64, 512};
    private static final int MY_MONEY = 40, THEIR_MONEY = 44;
    private static final int MY_VALUE = 45, MY_ACCEPT = 47, CANCEL = 49, THEIR_ACCEPT = 51, THEIR_VALUE = 53;
    private static final int PLAYER_INV_START = 54, PLAYER_INV_END = 90;

    private final TradeSession session;
    private final int side;
    private final ServerPlayer player;
    private final SimpleContainer display = new SimpleContainer(54);
    private final int[] myOfferSlots = new int[16];
    private List<ItemStack> lastOffer = List.of();
    private String say = "";
    private int saidCount;

    TradeMenu(int id, Inventory inv, TradeSession session, int side) {
        super(MenuType.GENERIC_9x6, id);
        this.session = session;
        this.side = side;
        this.player = (ServerPlayer) inv.player;
        Container mine = session.offers[side];
        for (int i = 0; i < 54; i++) {
            int row = i / 9, col = i % 9;
            if (row < 4 && col < 4) {
                int idx = row * 4 + col;
                myOfferSlots[idx] = i;
                addSlot(new Slot(mine, idx, 0, 0));
            } else {
                addSlot(new Slot(display, i, 0, 0) {
                    @Override public boolean mayPickup(Player p) { return false; }
                    @Override public boolean mayPlace(ItemStack s) { return false; }
                });
            }
        }
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlot(new Slot(inv, 9 + r * 9 + c, 0, 0));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 0, 0));
        lastOffer = snapshot();
        refresh(); // send TradePayload before ClientboundOpenScreenPacket reaches the client
    }

    void say(String text) {
        this.say = text == null ? "" : text;
        this.saidCount++;
    }

    private boolean isMyOfferSlot(int slot) {
        return slot >= 0 && slot < 54 && slot / 9 < 4 && slot % 9 < 4;
    }

    void refresh() {
        int other = 1 - side;
        display.clearContent();
        ItemStack pane = named(new ItemStack(Items.ORANGE_STAINED_GLASS_PANE), " ", ChatFormatting.GRAY);
        for (int i = 0; i < 54; i++) if (!isMyOfferSlot(i)) display.setItem(i, pane.copy());
        // Their offer, view only.
        for (int idx = 0; idx < 16; idx++) {
            ItemStack s = session.offers[other].getItem(idx);
            display.setItem((idx / 4) * 9 + 5 + (idx % 4), s.copy());
        }
        String[] stepNames = {"+1", "+8", "+64", "+512"};
        for (int i = 0; i < 4; i++) {
            display.setItem(36 + i, named(new ItemStack(Items.GOLD_NUGGET, i + 1),
                    stepNames[i] + " to your money offer", ChatFormatting.YELLOW, "Right-click to take it back off", (dev.neoplex.core.economy.Purse.enabled() ? "Paid in cash from your purse" : "Paid from your bank")));
        }
        display.setItem(MY_MONEY, named(new ItemStack(Items.GOLD_INGOT), "Your money: " + Economies.fmt(session.money[side]), ChatFormatting.GOLD,
                (dev.neoplex.core.economy.Purse.enabled() ? "Cash: " + Economies.fmt(Economies.get().carried(player)) : "Bank: " + Economies.fmt(Economies.get().bank(player.getUUID())))));
        display.setItem(THEIR_MONEY, named(new ItemStack(Items.GOLD_INGOT), "Their money: " + Economies.fmt(session.money[other]), ChatFormatting.GOLD));
        display.setItem(MY_VALUE, valueIcon("Your offer", side));
        display.setItem(THEIR_VALUE, valueIcon("Their offer", other));
        display.setItem(MY_ACCEPT, session.accepted[side]
                ? named(new ItemStack(Items.LIME_WOOL), "You accepted", ChatFormatting.GREEN, "Click to take it back")
                : named(new ItemStack(Items.RED_WOOL), session.isGift() ? "Accept gift" : "Accept trade", ChatFormatting.RED, "Both players must accept", "Any change clears both accepts"));
        display.setItem(THEIR_ACCEPT, session.accepted[other]
                ? named(new ItemStack(Items.LIME_WOOL), "They accepted", ChatFormatting.GREEN)
                : named(new ItemStack(Items.RED_WOOL), "They haven't accepted", ChatFormatting.RED));
        display.setItem(CANCEL, named(new ItemStack(Items.BARRIER), "Cancel trade", ChatFormatting.GRAY, "Everyone gets their items back"));
        broadcastChanges();
        if (TradePayload.wanted(player)) TradePayload.send(player, containerId, view());
    }

    /** Same trade state as structured data for the Neoplex folder TradeScreen. */
    private CompoundTag view() {
        int other = 1 - side;
        ServerPlayer partner = session.players[other];
        boolean purse = dev.neoplex.core.economy.Purse.enabled();
        long balance = purse ? Economies.get().carried(player) : Economies.get().bank(player.getUUID());
        CompoundTag t = new CompoundTag();
        t.putString("partner", partner.getGameProfile().getName());
        t.putString("partnerId", partner.getUUID().toString());
        t.putLong("myMoney", session.money[side]);
        t.putLong("theirMoney", session.money[other]);
        t.putLong("balance", balance);
        t.putBoolean("purse", purse);
        t.putBoolean("myAccept", session.accepted[side]);
        t.putBoolean("theirAccept", session.accepted[other]);
        t.putBoolean("gift", session.isGift());
        t.putString("say", say);
        t.putInt("said", saidCount);
        fillValue(t, "my", side);
        fillValue(t, "their", other);
        return t;
    }

    private void fillValue(CompoundTag t, String prefix, int s) {
        var server = player.getServer();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (int i = 0; i < 16; i++) {
            ItemStack st = session.offers[s].getItem(i);
            if (!st.isEmpty()) counts.merge(PriceBook.id(st), st.getCount(), Integer::sum);
        }
        double total = session.money[s];
        boolean unknown = false;
        ListTag lines = new ListTag();
        for (var e : counts.entrySet()) {
            double unit = PriceBook.unitValue(server, e.getKey());
            if (unit < 0) unknown = true;
            else total += unit * e.getValue();
            ResourceLocation rl = ResourceLocation.tryParse(e.getKey());
            Item item = rl == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(rl).orElse(Items.AIR);
            String label = item == Items.AIR ? e.getKey() : new ItemStack(item).getHoverName().getString();
            String worth = unit < 0 ? "no price yet" : "~" + PlexSign.in(PriceBook.fmtUnit(unit * e.getValue()));
            lines.add(StringTag.valueOf(e.getValue() + "x " + label + ": " + worth));
        }
        if (session.money[s] > 0) lines.add(StringTag.valueOf("Money: " + PlexSign.of(session.money[s])));
        if (lines.isEmpty()) lines.add(StringTag.valueOf("Nothing offered yet"));
        t.putLong(prefix + "Value", Math.round(total));
        t.putBoolean(prefix + "ValuePlus", unknown);
        t.put(prefix + "Lines", lines);
    }

    /** Government value of one side's offer: a guide only; players agree their own price. */
    private ItemStack valueIcon(String who, int s) {
        var server = player.getServer();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (int i = 0; i < 16; i++) {
            ItemStack st = session.offers[s].getItem(i);
            if (!st.isEmpty()) counts.merge(PriceBook.id(st), st.getCount(), Integer::sum);
        }
        double total = session.money[s];
        boolean unknown = false;
        List<String> lore = new ArrayList<>();
        for (var e : counts.entrySet()) {
            double unit = PriceBook.unitValue(server, e.getKey());
            if (unit < 0) unknown = true;
            else total += unit * e.getValue();
            lore.add(e.getValue() + "x " + e.getKey() + ": " + (unit < 0 ? "no price yet" : "~" + PriceBook.fmtUnit(unit * e.getValue())));
        }
        if (session.money[s] > 0) lore.add("Money: " + Economies.fmt(session.money[s]));
        lore.add("At today's government price. You set your own price.");
        return named(new ItemStack(Items.PAPER), who + " is worth ~" + Economies.fmt(Math.round(total)) + (unknown ? " +" : ""),
                ChatFormatting.AQUA, lore.toArray(new String[0]));
    }

    private static ItemStack named(ItemStack s, String name, ChatFormatting color, String... lore) {
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(dev.neoplex.core.Theme.style(color)).withStyle(st -> st.withItalic(false)));
        if (lore.length > 0) {
            List<Component> lines = new ArrayList<>();
            for (String l : lore) lines.add(Component.literal(l).withStyle(ChatFormatting.GRAY).withStyle(st -> st.withItalic(false)));
            s.set(DataComponents.LORE, new ItemLore(lines));
        }
        return s;
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player p) {
        if (session.isDone()) return;
        if (slot >= 0 && slot < 54 && !isMyOfferSlot(slot)) {
            if (type == ClickType.PICKUP) press(slot, button == 1);
            sendAllDataToRemote();
            return;
        }
        super.clicked(slot, button, type, p);
    }

    private void press(int slot, boolean right) {
        if (slot >= 36 && slot < 40) {
            long step = MONEY_STEPS[slot - 36];
            session.addMoney(side, right ? -step : step);
        } else if (slot == MY_ACCEPT) {
            session.toggleAccept(side);
        } else if (slot == CANCEL) {
            session.cancel(player.getGameProfile().getName() + " cancelled");
        }
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        if (session.isDone()) return ItemStack.EMPTY;
        Slot from = slots.get(index);
        if (!from.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = from.getItem();
        if (isMyOfferSlot(index)) {
            moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, true);
        } else if (index >= PLAYER_INV_START) {
            for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) { // first merge, then empty slots
                for (int si : myOfferSlots) {
                    Slot to = slots.get(si);
                    ItemStack there = to.getItem();
                    if (pass == 0 && !there.isEmpty() && ItemStack.isSameItemSameComponents(there, stack)) {
                        int move = Math.min(stack.getCount(), to.getMaxStackSize(there) - there.getCount());
                        if (move > 0) { there.grow(move); stack.shrink(move); to.setChanged(); }
                    } else if (pass == 1 && there.isEmpty()) {
                        to.set(stack.split(Math.min(stack.getCount(), to.getMaxStackSize(stack))));
                    }
                    if (stack.isEmpty()) break;
                }
            }
        }
        from.setChanged();
        return ItemStack.EMPTY;
    }

    private List<ItemStack> snapshot() {
        List<ItemStack> l = new ArrayList<>(16);
        for (int i = 0; i < 16; i++) l.add(session.offers[side].getItem(i).copy());
        return l;
    }

    @Override
    public void broadcastChanges() {
        if (!session.isDone()) {
            List<ItemStack> now = snapshot();
            boolean same = now.size() == lastOffer.size();
            for (int i = 0; same && i < now.size(); i++) same = ItemStack.matches(now.get(i), lastOffer.get(i));
            if (!same) {
                lastOffer = now;
                session.changed(); // refreshes both views (and calls back into broadcastChanges)
                return;
            }
        }
        super.broadcastChanges();
    }

    @Override
    public boolean stillValid(Player p) {
        if (session.isDone() || !p.isAlive()) return false;
        ServerPlayer other = session.players[1 - side];
        if (!other.isAlive() || p.level() != other.level()) return false;
        double max = dev.neoplex.core.Config.TRADE_MAX_DISTANCE.get();
        return max <= 0 || p.distanceToSqr(other) <= max * max;
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        if (!session.isDone()) session.cancel(player.getGameProfile().getName() + " closed the trade");
    }
}
