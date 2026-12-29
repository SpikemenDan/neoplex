package dev.neoplex.fixes.client;

import dev.ftb.mods.ftblibrary.ui.Widget;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/** Right-click in the quest book: show how to make the item. */
public final class QuestRecipes {
    private QuestRecipes() {
    }

    /** True for a right-click that the quest editor doesn't use itself. */
    public static boolean wants(MouseButton button) {
        return button.isRight() && ClientQuestFile.exists() && !ClientQuestFile.INSTANCE.canEdit()
                && ModList.get().isLoaded("jei");
    }

    public static void show(Widget widget) {
        widget.getIngredientUnderMouse().ifPresent(i -> {
            if (i.ingredient() instanceof ItemStack stack) {
                show(List.of(stack));
            }
        });
    }

    public static void show(List<ItemStack> items) {
        List<ItemStack> real = items.stream().filter(i -> !i.isEmpty()).toList();
        if (!real.isEmpty()) {
            JeiRecipes.show(real);
        }
    }
}
