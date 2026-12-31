package dev.neoplex.core.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.neoplex.core.NeoplexCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Shows the installed Neoplex pack version (from the launcher state file, falling back to Neoplex Core) on the main menu. */
@EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
public final class TitleVersion {
    private static final int COLOR = 0xFFE8C574;
    private static String label;

    @SubscribeEvent
    public static void render(ScreenEvent.Render.Post e) {
        if (!(e.getScreen() instanceof TitleScreen)) return;
        String text = label();
        if (text.isEmpty()) return;
        e.getGuiGraphics().drawString(Minecraft.getInstance().font, text, 4, 4, COLOR, true);
    }

    private static String label() {
        if (label != null) return label;
        Path dir = Minecraft.getInstance().gameDirectory.toPath();
        String beta = readVersion(dir.resolve("neoplex-launcher-beta.json"));
        if (beta != null) return label = "Neoplex Beta " + beta;
        String live = readVersion(dir.resolve("neoplex-launcher.json"));
        if (live != null) return label = "Neoplex " + live;
        String core = ModList.get().getModContainerById(NeoplexCore.MOD_ID)
                .map(c -> c.getModInfo().getVersion().toString()).orElse("");
        return label = core.isEmpty() ? "" : "Neoplex Core " + core;
    }

    private static String readVersion(Path file) {
        try {
            if (!Files.isRegularFile(file)) return null;
            JsonObject obj = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonElement v = obj.get("version");
            if (v == null || !v.isJsonPrimitive()) return null;
            String s = v.getAsString().trim();
            return s.isEmpty() ? null : s;
        } catch (Exception ignored) {
            return null;
        }
    }

    private TitleVersion() {}
}
