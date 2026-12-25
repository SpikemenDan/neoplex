package dev.neoplex.core.compat;

import com.talhanation.recruits.Main;
import com.talhanation.recruits.config.RecruitsServerConfig;
import com.talhanation.recruits.entities.VillagerNobleEntity;
import com.talhanation.recruits.world.RecruitsHireTrade;
import com.talhanation.recruits.world.RecruitsHireTradesRegistry;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.stream.Stream;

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

    /** Takes out what can't be used here and brings the rest of a noble's offers up to today's prices. */
    public static void refresh(VillagerNobleEntity noble) {
        List<RecruitsHireTrade> offers = noble.getTrades();
        if (offers == null) return;
        boolean changed = Main.isSiegeWeaponsLoaded && Main.isSiegeWeaponsCompatible ? false : replaceSiegeEngineer(offers);
        for (RecruitsHireTrade offer : offers) {
            int now = of(offer.resourceLocation, offer.cost);
            changed |= now != offer.cost;
            offer.cost = now;
        }
        if (changed) noble.setTrades(offers);
    }

    /**
     * The siege engineer only works catapults and ballistas from the Siege Weapons mod. Without it, a noble sells
     * another soldier in his place, one it doesn't offer yet. Returns whether there was anything to replace.
     */
    private static boolean replaceSiegeEngineer(List<RecruitsHireTrade> offers) {
        boolean changed = false;
        for (int i = offers.size() - 1; i >= 0; i--) {
            RecruitsHireTrade old = offers.get(i);
            if (!old.resourceLocation.equals(RecruitsHireTradesRegistry.SIEGE_ENGINEER.resourceLocation)) continue;
            changed = true;
            RecruitsHireTrade other = Stream.of(RecruitsHireTradesRegistry.HORSEMAN, RecruitsHireTradesRegistry.NOMAD,
                            RecruitsHireTradesRegistry.PATROL_LEADER, RecruitsHireTradesRegistry.CROSSBOWMAN, RecruitsHireTradesRegistry.BOWMAN)
                    .filter(t -> offers.stream().noneMatch(o -> o.resourceLocation.equals(t.resourceLocation))).findFirst().orElse(null);
            if (other == null) {
                offers.remove(i);
                continue;
            }
            RecruitsHireTrade offer = other.copy();
            offer.maxUses = old.maxUses;
            offer.uses = old.uses;
            offers.set(i, offer);
        }
        return changed;
    }
}
