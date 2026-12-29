package dev.neoplex.fixes.client;

import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftbquests.client.gui.quests.TabButton;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

/** Opens the finder from the column on the right of the quest book. */
public final class FinderButton extends TabButton {
    private final boolean typing;

    public FinderButton(Panel panel, boolean typing) {
        super(panel, Component.literal(typing ? "Find a Quest" : "What's Next"),
                ItemIcon.getItemIcon(typing ? Items.SPYGLASS : Items.COMPASS));
        this.typing = typing;
    }

    @Override
    public void onClicked(MouseButton button) {
        playClickSound();
        QuestFinderScreen.open(typing);
    }
}
