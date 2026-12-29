package dev.neoplex.fixes.client;

import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Holds on to JEI while it runs. Only touched when JEI is installed. */
@JeiPlugin
public final class JeiRecipes implements IModPlugin {
    private static IJeiRuntime runtime;

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("neoplexfixes", "quest_recipes");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jei) {
        runtime = jei;
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    static void show(List<ItemStack> items) {
        if (runtime != null) {
            var focus = runtime.getJeiHelpers().getFocusFactory();
            runtime.getRecipesGui().show(items.stream()
                    .<IFocus<?>>map(i -> focus.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, i.copyWithCount(1)))
                    .toList());
        }
    }
}
