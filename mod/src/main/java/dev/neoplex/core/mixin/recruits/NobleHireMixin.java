package dev.neoplex.core.mixin.recruits;

import com.talhanation.recruits.entities.AbstractRecruitEntity;
import dev.neoplex.core.Gate;
import dev.neoplex.core.compat.NoblePrices;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Charges what the noble's offer says. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.VillagerEvents")
public abstract class NobleHireMixin {
    @ModifyArg(method = {"createHiredRecruitFromVillager", "spawnHiredRecruit"}, at = @At(value = "INVOKE",
            target = "Lcom/talhanation/recruits/CommandEvents;handleRecruiting(Lnet/minecraft/world/entity/player/Player;Lcom/talhanation/recruits/world/RecruitsGroup;Lcom/talhanation/recruits/entities/AbstractRecruitEntity;Z)Z"), index = 2)
    private static AbstractRecruitEntity neoplex$price(AbstractRecruitEntity recruit) {
        if (Gate.on && !recruit.level().isClientSide) recruit.setCost(NoblePrices.of(BuiltInRegistries.ENTITY_TYPE.getKey(recruit.getType()), recruit.getCost()));
        return recruit;
    }
}
