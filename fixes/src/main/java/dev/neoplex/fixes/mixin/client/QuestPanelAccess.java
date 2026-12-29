package dev.neoplex.fixes.mixin.client;

import dev.ftb.mods.ftbquests.client.gui.quests.QuestPanel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = QuestPanel.class, remap = false)
public interface QuestPanelAccess {
    @Accessor("centerQuestY")
    double neoplex$centerY();

    @Accessor("questMinY")
    double neoplex$minY();
}
