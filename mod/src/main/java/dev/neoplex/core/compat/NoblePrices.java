package dev.neoplex.core.compat;

import com.talhanation.recruits.config.RecruitsServerConfig;
import com.talhanation.recruits.entities.VillagerNobleEntity;
import com.talhanation.recruits.world.RecruitsHireTrade;
import com.talhanation.recruits.world.RecruitsHireTradesRegistry;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * What a noble asks for each kind of recruit. Recruits writes a price on an offer once, but charges something else:
 * today's setting for the ordinary kinds, and a single coin for the special ones (messenger, scout, captain and so on).
 * With this the offer and the charge both come from here. Only touch this class when Recruits is installed.
 */
public final class NoblePrices {
    private NoblePrices() {}

    /** The price of this kind right now, or the given one if it isn't something nobles sell. */
    public static int of(ResourceLocation kind, int otherwise) {
        if (!kind.getNamespace().equals("recruits")) return otherwise;
        return switch (kind.getPath()) {
            case "recruit" -> RecruitsServerConfig.RecruitCost.get();
            case "recruit_shieldman" -> RecruitsServerConfig.ShieldmanCost.get();
            case "bowman" -> RecruitsServerConfig.BowmanCost.get();
            case "crossbowman" -> RecruitsServerConfig.CrossbowmanCost.get();
            case "nomad" -> RecruitsServerConfig.NomadCost.get();
            case "horseman" -> RecruitsServerConfig.HorsemanCost.get();
            default -> {
                RecruitsHireTrade trade = RecruitsHireTradesRegistry.getByResourceLocation(kind);
                yield trade == null ? otherwise : trade.cost;
            }
        };
    }

    /** Brings a noble's offers up to today's prices. */
    public static void refresh(VillagerNobleEntity noble) {
        List<RecruitsHireTrade> offers = noble.getTrades();
        if (offers == null) return;
        boolean changed = false;
        for (RecruitsHireTrade offer : offers) {
            int now = of(offer.resourceLocation, offer.cost);
            changed |= now != offer.cost;
            offer.cost = now;
        }
        if (changed) noble.setTrades(offers);
    }
}
