package dev.plunderprotect.economy;

import dev.plunderprotect.Config;
import dev.plunderprotect.PlunderProtect;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;

/** Picks the economy backend at server start. */
public final class Economies {
    private static Economy current;

    public static void init(MinecraftServer server) {
        String want = Config.ECONOMY_BACKEND.get().trim().toLowerCase();
        boolean hasNumismatics = ModList.get().isLoaded("numismatics");
        if (want.equals("numismatics") && !hasNumismatics) {
            PlunderProtect.LOGGER.warn("economy.backend = numismatics but Numismatics is not installed; using the ledger");
        }
        current = (hasNumismatics && !want.equals("ledger")) ? new NumismaticsEconomy() : new LedgerEconomy(server);
        PlunderProtect.LOGGER.info("Economy backend: {}", current.name());
    }

    public static Economy get() {
        if (current == null) throw new IllegalStateException("Economy used before server start");
        return current;
    }

    public static String fmt(long spurs) {
        return String.format("%,d %s", spurs, Config.CURRENCY_NAME.get());
    }

    private Economies() {}
}
