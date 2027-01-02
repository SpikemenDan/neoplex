package dev.neoplex.core.economy;

import dev.neoplex.core.Config;
import dev.neoplex.core.NeoplexCore;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;

/** Picks the economy backend at server start. */
public final class Economies {
    private static Economy current;

    public static void init(MinecraftServer server) {
        String want = Config.ECONOMY_BACKEND.get().trim().toLowerCase();
        boolean hasNumismatics = ModList.get().isLoaded("numismatics");
        if (want.equals("numismatics") && !hasNumismatics) {
            NeoplexCore.LOGGER.warn("economy.backend = numismatics but Numismatics is not installed; using the ledger");
        }
        current = (hasNumismatics && !want.equals("ledger")) ? new NumismaticsEconomy() : new LedgerEconomy(server);
        NeoplexCore.LOGGER.info("Economy backend: {}", current.name());
        if (hasNumismatics) { // load the card hook now, so a broken hook shows at start and not at the first payment
            try { Class.forName("dev.ithundxr.createnumismatics.content.backend.IDeductable"); Class.forName("dev.ithundxr.createnumismatics.registry.packets.SalepointPurchasePacket"); Class.forName("dev.ithundxr.createnumismatics.content.salepoint.SalepointPurchaseMenu$1"); }
            catch (Throwable t) { NeoplexCore.LOGGER.error("Bank card hook failed to load", t); }
        }
    }

    public static Economy get() {
        if (current == null) throw new IllegalStateException("Economy used before server start");
        return current;
    }

    /** Coin item id -> value, largest first. Numismatics coins, or the ledger's test coins. */
    public static java.util.Map<String, Integer> coins() {
        if (get().name().equals("numismatics")) return NumismaticsEconomy.COINS;
        java.util.Map<String, Integer> m = new java.util.LinkedHashMap<>();
        java.util.List<String[]> pairs = new java.util.ArrayList<>();
        for (String s : dev.neoplex.core.Config.LEDGER_TEST_COINS.get()) { String[] kv = s.split("="); if (kv.length == 2) pairs.add(kv); }
        pairs.sort((a, b) -> Integer.parseInt(b[1].trim()) - Integer.parseInt(a[1].trim()));
        for (String[] kv : pairs) m.put(kv[0].trim(), Integer.parseInt(kv[1].trim()));
        return m;
    }

    public static String fmt(long amount) {
        return String.format("%,d %s", amount, Math.abs(amount) == 1 ? Config.CURRENCY_SINGULAR.get() : Config.CURRENCY_NAME.get());
    }

    /** True from the moment the rules have started in this world until it closes. */
    public static boolean ready() { return current != null; }

    public static void resetForNewWorld() { current = null; }

    private Economies() {}
}
