package dev.neoplex.core.economy;

import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * The only way the rest of the mod touches money. Amounts are in spurs.
 * Swapping currencies (Numismatics vs custom coins) means writing one new implementation.
 */
public interface Economy {
    String name();

    /** Bank balance; works for offline players. */
    long bank(UUID player);

    /** Takes up to {@code amount} from the bank and returns how much was actually taken. */
    long withdrawBank(UUID player, long amount);

    /** Deposits up to {@code amount} into the bank and returns how much was actually deposited. */
    long depositBank(UUID player, long amount);

    /** Remaining room in the player's bank account before hitting the implementation's cap. */
    default long bankRoom(UUID player) { return Long.MAX_VALUE; }

    /** Value of coins the player carries: the purse plus coins in the inventory. */
    long carried(ServerPlayer player);

    /**
     * Removes coins worth up to {@code amount} from the inventory and returns the value taken.
     * If a coin is worth more than what is still owed, the change goes to the purse.
     */
    long takeCarried(ServerPlayer player, long amount);

    /** All money in every bank account (players, shops, vendors). */
    long totalBanks(net.minecraft.server.MinecraftServer server);

    default long netWorth(ServerPlayer player) {
        return bank(player.getUUID()) + carried(player);
    }
}
