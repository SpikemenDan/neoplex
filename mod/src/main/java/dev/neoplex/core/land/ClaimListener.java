package dev.neoplex.core.land;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import dev.neoplex.core.rules.LandMath;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.claims.action.api.ClaimingAction;
import xaero.pac.common.claims.player.api.IPlayerChunkClaimAPI;
import xaero.pac.common.server.claims.action.listener.api.IClaimActionListenerAPI;
import xaero.pac.common.server.claims.action.listener.override.api.ClaimActionPermissionOverride;
import xaero.pac.common.server.claims.action.listener.override.api.ClaimActionPermissionOverrideType;
import xaero.pac.common.server.claims.api.IServerClaimsManagerAPI;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hooks every claim Open Parties and Claims is about to make (map screen, commands, area claims).
 * Before: refuse hidden/warrant chunks and chunks the player can't afford. After: charge, record, refund on unclaim.
 * Only players who are online are charged; server claims (government land) and admin tools pass through free.
 */
public final class ClaimListener implements IClaimActionListenerAPI {
    /** Price quoted in the "before" step, charged in the "after" step (the owned-chunk count changes in between). */
    private final Map<String, Long> quoted = new HashMap<>();

    @Override
    public String getName() {
        return "neoplexcore:land";
    }

    @Override
    public ClaimActionPermissionOverride overrideClaimingActionPermission(UUID playerId, ResourceLocation dim, int cx, int cz,
            ClaimingAction action, IServerClaimsManagerAPI claims, ClaimActionPermissionOverride current, MinecraftServer server) {
        if (!dev.neoplex.core.Gate.on || action != ClaimingAction.CLAIM || Plots.BUSY.get()) return current;
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player == null) return current; // server claims, expired-claim cleanup, etc.
        IPlayerChunkClaimAPI existing = claims.get(dim, cx, cz);
        if (existing != null) return current; // re-claim or someone else's: OPAC decides

        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        if (level == null) return current;
        // Only the chunk you stand in, checked before anything else, so the map can't be used to probe hidden land.
        if (Config.CLAIM_ONLY_WHERE_STANDING.get() && (player.level() != level || player.chunkPosition().x != cx || player.chunkPosition().z != cz)) {
            return new ClaimActionPermissionOverride(ClaimActionPermissionOverrideType.FORBID, Component.literal("Stand in this chunk to claim it."));
        }

        LandRules.Verdict v = LandRules.check(server, playerId, level, cx, cz);
        if (v == LandRules.Verdict.NEEDS_LAND_WARRANT) {
            return new ClaimActionPermissionOverride(ClaimActionPermissionOverrideType.FORBID,
                    Component.literal("Drifters need a land warrant from the government to buy land."));
        }
        if (v != LandRules.Verdict.OK) {
            return new ClaimActionPermissionOverride(ClaimActionPermissionOverrideType.FORBID,
                    Component.literal(Config.REFUSAL_MESSAGE.get()));
        }
        String outskirts = Outskirts.mayBuy(player, level, cx, cz);
        if (outskirts != null) return new ClaimActionPermissionOverride(ClaimActionPermissionOverrideType.FORBID, Component.literal(outskirts));
        String below = dev.neoplex.core.bank.BankService.refuse(server, playerId, "buy land");
        if (below != null) return new ClaimActionPermissionOverride(ClaimActionPermissionOverrideType.FORBID, Component.literal(below));
        long price = LandRules.price(server, playerId, level, cx, cz);
        if (!Payments.canAfford(server, player, price, dev.neoplex.core.economy.Treasury.LAND)) {
            return new ClaimActionPermissionOverride(ClaimActionPermissionOverrideType.FORBID,
                    Component.literal("You can't afford this chunk: it costs " + Economies.fmt(price) + "."));
        }
        quoted.put(PPData.chunkKey(dim.toString(), cx, cz), price);
        return current;
    }

    @Override
    public void handleSuccessfulClaimingAction(UUID playerId, ResourceLocation dim, int cx, int cz,
            ClaimingAction action, IServerClaimsManagerAPI claims, MinecraftServer server) {
        if (!dev.neoplex.core.Gate.on) return;
        Outskirts.forget();
        if (Plots.BUSY.get()) return;
        String key = PPData.chunkKey(dim.toString(), cx, cz);
        PPData data = PPData.get(server);
        if (action == ClaimingAction.CLAIM) {
            Long price = quoted.remove(key);
            if (price == null) return;
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            // Area claims can quote several chunks before charging any; anything not covered takes the bank below zero.
            Payments.Charge c = Payments.chargeWithDebt(server, playerId, player, price, dev.neoplex.core.economy.Treasury.LAND, dev.neoplex.core.economy.Statement.Kind.LAND, 1, "Chunk");
            data.landPaid.put(key, price);
            if (LandRules.needsWarrant(dim.toString())) {
                data.warrants.computeIfAbsent(playerId, k -> new HashMap<>()).merge(dim.toString(), -1, Integer::sum);
            }
            if (LandRules.needsLandWarrant(server, playerId)) {
                data.warrants.computeIfAbsent(playerId, k -> new HashMap<>()).merge(LandRules.LAND_WARRANT, -1, Integer::sum);
            }
            data.setDirty();
            if (player != null) {
                String msg = "Bought chunk " + cx + ", " + cz + " for " + Economies.fmt(price) + ".";
                if (c.toDebt() > 0) msg += " Your bank is at " + Economies.fmt(dev.neoplex.core.bank.BankService.balance(server, playerId)) + " now.";
                if (c.toDebt() > 0) player.sendSystemMessage(dev.neoplex.core.Theme.msg(msg));
                else dev.neoplex.core.Notify.bar(player, msg);
            }
        } else if (action == ClaimingAction.UNCLAIM || action == ClaimingAction.UNCLAIM_UNANCHORED) {
            Long paid = data.landPaid.remove(key);
            if (paid == null) return;
            long refund = LandMath.refund(paid, Config.LAND_DONATION_REFUND.get());
            dev.neoplex.core.economy.Treasury.create(server, dev.neoplex.core.economy.Treasury.REFUND, playerId, refund, dev.neoplex.core.economy.Statement.Kind.REFUND, "Land"); // the ward returns half the offering: new money, never more than was paid
            data.setDirty();
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player != null && refund > 0) {
                dev.neoplex.core.Notify.bar(player, "Chunk returned. Refund: " + Economies.fmt(refund));
            }
        }
    }
}
