package dev.neoplex.core.client.recruits;

import com.talhanation.recruits.client.gui.CommandScreen;
import com.talhanation.recruits.client.gui.RecruitInventoryScreen;
import dev.neoplex.core.NeoplexCore;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;

/** Tells JEI where the Recruits buttons are, so its item list no longer covers them. JEI finds this class by itself. */
@JeiPlugin
public final class RecruitsJei implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() { return ResourceLocation.fromNamespaceAndPath(NeoplexCore.MOD_ID, "recruits"); }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (ModList.get().isLoaded("recruits")) Handlers.register(registration);
    }

    /** Kept apart so the Recruits classes are only touched when the mod is there. */
    private static final class Handlers {
        static void register(IGuiHandlerRegistration registration) {
            registration.addGuiContainerHandler(RecruitInventoryScreen.class, new IGuiContainerHandler<>() {
                @Override
                public List<Rect2i> getGuiExtraAreas(RecruitInventoryScreen screen) {
                    List<Rect2i> areas = new ArrayList<>();
                    for (GuiEventListener child : screen.children())
                        if (child instanceof AbstractWidget w) areas.add(new Rect2i(w.getX(), w.getY(), w.getWidth(), w.getHeight()));
                    return areas;
                }
            });
            registration.addGuiContainerHandler(CommandScreen.class, new IGuiContainerHandler<>() {
                @Override
                public List<Rect2i> getGuiExtraAreas(CommandScreen screen) {
                    return List.of(new Rect2i(0, 0, screen.width, screen.height)); // no items here, so no item list
                }
            });
        }
    }
}
