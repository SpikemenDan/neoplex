package dev.neoplex.core.market;

import dev.neoplex.core.building.Buildings;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.gov.Government;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Certified market books. The government turns a Book and Quill into a written "Government Market" book with
 * /gov counter book <name>. Placed on any lectern, it becomes that counter: right-clicking the lectern opens the
 * market instead of the book, and only whoever runs the counter can take it off (Take Book). The book's pages show the counter's status and shelf
 * prices and are rewritten every minute and on each use. Copies (generation above 0) and books from an older
 * certification (a different token) are ordinary books.
 */
public final class CounterBook {
    private static final String NAME = "neoplex_counter", TOKEN = "neoplex_token";
    private static final int LINES_PER_PAGE = 12, MAX_PAGES = 20, TITLE_MAX = 32;

    /** Minecraft rejects written book titles longer than 32 characters during save/network encoding. */
    static String safeTitle(String prefix, String name) {
        String full = prefix + (name == null ? "" : name);
        return full.length() <= TITLE_MAX ? full : full.substring(0, TITLE_MAX);
    }

    /** Turns the held Book and Quill into the counter's certified book. Returns an error, or null. */
    public static String certify(ServerPlayer player, String name, String kind) {
        if (player == null || name == null || name.isBlank()) return "Pick a valid building or counter name.";
        ItemStack held = player.getMainHandItem();
        if (!held.is(Items.WRITABLE_BOOK)) return "Hold a Book and Quill in your main hand.";
        MinecraftServer server = player.getServer();
        if (server == null) return "Server isn't ready yet.";
        PPData d = PPData.get(server);
        PPData.Counter c = d.counters.get(name);
        if (c == null) {
            c = new PPData.Counter("", null, null);
            c.kind = kind == null ? "market" : kind;
            d.counters.put(name, c);
        } else {
            if (c.kind == null || c.kind.isEmpty()) c.kind = kind == null ? "market" : kind;
            else if (!c.kind.equals(kind)) return name + " is already a " + c.kind + " book. Pick another name.";
        }
        c.token = UUID.randomUUID().toString(); // any older book for this counter stops working
        c.pos = "";
        d.setDirty();
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = new CompoundTag();
        tag.putString(NAME, name);
        tag.putString(TOKEN, c.token);
        book.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        try {
            write(server, name, book);
        } catch (Throwable t) {
            dev.neoplex.core.NeoplexCore.LOGGER.warn("Couldn't fill pages while certifying counter book '{}'; issuing minimal book instead", name, t);
            boolean bank = "bank".equals(c.kind), farm = "farm".equals(c.kind);
            String title = safeTitle(bank ? "Bank: " : farm ? "Farm: " : "Market: ", name);
            book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                    Filterable.passThrough(title), "Government", 0,
                    List.of(Filterable.passThrough(Component.literal((bank ? "Government Bank\n" : farm ? "Farmer's Market\n" : "Government Market\n") + name + "\n\nPut this book on a lectern to refresh its pages."))), true));
            book.set(DataComponents.CUSTOM_NAME, Component.literal(title));
        }
        held.shrink(1);
        if (held.isEmpty()) player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, book);
        else if (!player.getInventory().add(book)) player.drop(book, false);
        Warehouse.log(server, "[market] " + player.getGameProfile().getName() + " certified a " + kind + " book: " + name);
        return null;
    }

    /** The counter this book certifies, or null if it's an ordinary, copied or revoked book. */
    public static String counterOf(MinecraftServer server, ItemStack book) {
        if (!book.is(Items.WRITTEN_BOOK)) return null;
        CustomData cd = book.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return null;
        CompoundTag tag = cd.copyTag();
        if (!tag.contains(NAME)) return null;
        WrittenBookContent w = book.get(DataComponents.WRITTEN_BOOK_CONTENT);
        if (w == null || w.generation() != 0) return null;
        PPData.Counter c = PPData.get(server).counters.get(tag.getString(NAME));
        return c != null && !c.token.isEmpty() && c.token.equals(tag.getString(TOKEN)) ? tag.getString(NAME) : null;
    }

    /** Called when a lectern is right-clicked. Returns the counter to open, or null to let the lectern act normally. */
    public static String onLectern(ServerLevel level, BlockPos pos) {
        MinecraftServer server = level.getServer();
        String name = at(level, pos);
        if (name == null || !(level.getBlockEntity(pos) instanceof LecternBlockEntity lectern)) return null;
        PPData d = PPData.get(server);
        String key = Warehouse.key(level, pos);
        PPData.Counter c = d.counters.get(name);
        if (c == null) return null;
        if (!key.equals(c.pos)) { c.pos = key; d.setDirty(); }
        refreshLectern(server, name, lectern);
        return name;
    }

    /** The counter whose certified book is on this lectern now, or null. */
    public static String at(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof LecternBlockEntity l && l.hasBook() ? counterOf(level.getServer(), l.getBook()) : null;
    }

    /** Whoever runs the counter may take its book: the building's manager, an official with its power, or an admin. */
    public static boolean mayTake(ServerPlayer p, String name) {
        MinecraftServer server = p.getServer();
        PPData.Counter c = PPData.get(server).counters.get(name);
        if (c == null) return false;
        if (p.hasPermissions(2)) return true;
        if (Buildings.get(server, name) != null) return Buildings.canRun(server, p.getUUID(), name);
        return Government.can(server, p.getUUID(), Buildings.perm(c.kind));
    }

    /** Hands the lectern's book to the player. The counter keeps its chests and stock, and opens again wherever the book is put. */
    public static String take(ServerPlayer p, ServerLevel level, BlockPos pos, String name) {
        if (p.level() != level || !p.canInteractWithBlock(pos, 4)) return "You're too far from the lectern.";
        if (!mayTake(p, name)) return "Only its manager or an official can take the book.";
        if (!name.equals(at(level, pos)) || !(level.getBlockEntity(pos) instanceof LecternBlockEntity lectern)) return "The book isn't on this lectern any more.";
        ItemStack book = lectern.getBook().copy();
        lectern.clearContent();
        LecternBlock.resetBookState(p, level, pos, level.getBlockState(pos), false);
        PPData d = PPData.get(p.getServer());
        PPData.Counter c = d.counters.get(name);
        if (c != null) { c.pos = ""; d.setDirty(); }
        if (p.getMainHandItem().isEmpty()) p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, book); // ready to put on another lectern
        else if (!p.getInventory().add(book)) p.drop(book, false);
        String who = p.getGameProfile().getName();
        if (Buildings.get(p.getServer(), name) != null) Buildings.log(p.getServer(), name, who + " took the book off the lectern");
        else Warehouse.log(p.getServer(), "[market] " + who + " took the book of " + name + " off its lectern");
        return "You took the book. Put it on any lectern to open again.";
    }

    /** Once a minute: rewrites the pages of every certified book sitting on its lectern. */
    public static void tick(MinecraftServer server) {
        for (var e : new ArrayList<>(PPData.get(server).counters.entrySet())) {
            String key = e.getValue().pos;
            if (key == null || key.isEmpty()) continue;
            ServerLevel level = Warehouse.level(server, key);
            BlockPos pos = Warehouse.pos(key);
            if (level == null || !level.isLoaded(pos)) continue;
            if (level.getBlockEntity(pos) instanceof LecternBlockEntity lectern && lectern.hasBook()
                    && e.getKey().equals(counterOf(server, lectern.getBook())))
                refreshLectern(server, e.getKey(), lectern);
            else { e.getValue().pos = ""; PPData.get(server).setDirty(); } // taken, or the lectern was broken: the checklist says so
        }
    }

    private static void refreshLectern(MinecraftServer server, String name, LecternBlockEntity lectern) {
        ItemStack book = lectern.getBook().copy();
        try {
            write(server, name, book);
        } catch (Throwable t) {
            dev.neoplex.core.NeoplexCore.LOGGER.warn("Couldn't refresh counter book '{}' on lectern", name, t);
            return;
        }
        // Only touch the lectern when the pages changed, so unchanged books send no block updates.
        if (java.util.Objects.equals(book.get(DataComponents.WRITTEN_BOOK_CONTENT), lectern.getBook().get(DataComponents.WRITTEN_BOOK_CONTENT))) return;
        lectern.setBook(book);
        lectern.setChanged();
    }

    private static void write(MinecraftServer server, String name, ItemStack book) {
        PPData.Counter c = PPData.get(server).counters.get(name);
        if (c == null) return;
        if ("bank".equals(c.kind)) { writeBank(server, name, book); return; }
        Warehouse.refreshIfOlder(server, 100);
        List<Filterable<Component>> pages = new ArrayList<>();
        int pct = Warehouse.slotsTotal() == 0 ? 0 : 100 * Warehouse.slotsUsed() / Warehouse.slotsTotal();
        String status = Warehouse.stockKeys(c).isEmpty() ? "Not set up (no Stock)" : !Warehouse.isOpen() ? "CLOSED" : "Open";
        boolean farm = "farm".equals(c.kind);
        pages.add(Filterable.passThrough(Component.literal(
                (farm ? "Farmer's Market\n" : "Government Market\n") + name + "\n\n"
                        + "Status: " + status + "\n"
                        + (Warehouse.slotsTotal() == 0 ? "" : "Storage " + pct + "% full\n")
                        + "Treasury " + Economies.fmt(Treasury.balance(server)) + "\n\n"
                        + "Right-click this lectern to buy and sell.\n\n"
                        + "The next pages show what a bundle costs.")));
        List<String> lines = new ArrayList<>();
        Map<String, ItemStack> shelf = Warehouse.shelf(server, c);
        for (var e : shelf.entrySet()) {
            String id = e.getKey();
            boolean food = e.getValue().has(DataComponents.FOOD);
            String n = e.getValue().getHoverName().getString();
            if (n.length() > 16) n = n.substring(0, 15) + ".";
            int bundle = MarketList.bundle(id);
            lines.add((bundle > 1 ? bundle + " " : "") + n + ": " + Economies.fmt(Warehouse.buyQuote(id, bundle, food)).replace(" " + dev.neoplex.core.Config.CURRENCY_NAME.get(), "").replace(" " + dev.neoplex.core.Config.CURRENCY_SINGULAR.get(), "") + " (" + e.getValue().getCount() + ")");
        }
        if (lines.isEmpty()) lines.add("Nothing in stock.");
        for (int i = 0; i < lines.size() && pages.size() < MAX_PAGES; i += LINES_PER_PAGE) {
            StringBuilder b = new StringBuilder(i == 0 ? "In stock\n" : "");
            for (int j = i; j < Math.min(lines.size(), i + LINES_PER_PAGE); j++) b.append(lines.get(j)).append('\n');
            pages.add(Filterable.passThrough(Component.literal(b.toString())));
        }
        if (farm) {
            List<String> imp = new ArrayList<>();
            for (String id : Warehouse.imports()) {
                var rl = net.minecraft.resources.ResourceLocation.tryParse(id);
                var item = rl == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
                if (item == null) continue;
                String n = new ItemStack(item).getHoverName().getString();
                if (n.length() > 16) n = n.substring(0, 15) + ".";
                int bundle = MarketList.bundle(id);
                imp.add((bundle > 1 ? bundle + " " : "") + n + ": " + Economies.fmt(Warehouse.importPrice(id, bundle)).replace(" " + dev.neoplex.core.Config.CURRENCY_NAME.get(), "").replace(" " + dev.neoplex.core.Config.CURRENCY_SINGULAR.get(), ""));
            }
            for (int i = 0; i < imp.size() && pages.size() < MAX_PAGES - 1; i += LINES_PER_PAGE) {
                StringBuilder b = new StringBuilder(i == 0 ? "From " + dev.neoplex.core.Config.MAINLAND_NAME.get() + "\n" : "");
                for (int j = i; j < Math.min(imp.size(), i + LINES_PER_PAGE); j++) b.append(imp.get(j)).append('\n');
                pages.add(Filterable.passThrough(Component.literal(b.toString())));
            }
        }
        String time = String.format(Locale.ROOT, "%tR UTC", System.currentTimeMillis());
        pages.add(Filterable.passThrough(Component.literal("Updated " + time + ".\n\nThis is a certified government book. Copies don't work.")));
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough(safeTitle(farm ? "Farm: " : "Market: ", name)), "Government", 0, pages, true));
        book.set(DataComponents.CUSTOM_NAME, Component.literal((farm ? "Farmer's Market: " : "Government Market: ") + name));
    }

    private static void writeBank(MinecraftServer server, String name, ItemStack book) {
        List<Filterable<Component>> pages = new ArrayList<>();
        pages.add(Filterable.passThrough(Component.literal(
                "Government Bank\n" + name + "\n\n"
                        + "Right-click this lectern to open your account.\n\n"
                        + "Deposit or withdraw coins, and choose whether you pay with cash or your bank first.\n\n"
                        + "Cards spend what's in your bank. Only bills you can't pay take it below zero.")));
        pages.add(Filterable.passThrough(Component.literal("Coins you carry can be lost if you die as a Drifter. Money in the bank is safe.\n\nThis is a certified government book. Copies don't work.")));
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough(safeTitle("Bank: ", name)), "Government", 0, pages, true));
        book.set(DataComponents.CUSTOM_NAME, Component.literal("Government Bank: " + name));
    }

    public static boolean isBank(MinecraftServer server, String name) {
        PPData.Counter c = PPData.get(server).counters.get(name);
        return c != null && "bank".equals(c.kind);
    }

    /** Rewrites a certified book's pages soon after it's placed on a lectern. */
    public static void afterPlace(ServerLevel level, BlockPos pos) {
        level.getServer().execute(() -> onLectern(level, pos));
    }

    private CounterBook() {}
}
