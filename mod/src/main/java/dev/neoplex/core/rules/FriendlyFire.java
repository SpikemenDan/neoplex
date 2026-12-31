package dev.neoplex.core.rules;

import dev.neoplex.core.Gate;
import dev.neoplex.core.opac.Opac;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

/**
 * Friendly fire is off for hits aimed at a teammate: melee, sweeps, arrows, bullets and anything else swung or shot.
 * The kinds of damage in the area_damage tag (blasts, cannons, fire, potion clouds) still hurt. Recruits and pets count
 * as their owner. Teams are looked up at each hit, so leaving one ends it at once.
 */
public final class FriendlyFire {
    static final TagKey<DamageType> AREA = TagKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("neoplexcore", "area_damage"));

    /** Do these two belong to different players on the same team? */
    public static boolean teammates(Entity a, Entity b) {
        if (!Gate.on || a == null || b == null || a.getServer() == null) return false;
        UUID x = Owners.of(a);
        if (x == null) return false;
        UUID y = Owners.of(b);
        return y != null && !x.equals(y) && Opac.sameParty(a.getServer(), x, y);
    }

    /** Should this hit do nothing, because it's aimed at a teammate? */
    public static boolean blocks(Entity victim, DamageSource source) {
        return source.getEntity() != null && !source.is(AREA) && teammates(source.getEntity(), victim);
    }

    private FriendlyFire() {}
}
