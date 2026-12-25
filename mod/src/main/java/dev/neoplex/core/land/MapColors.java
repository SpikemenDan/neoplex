package dev.neoplex.core.land;

import dev.neoplex.core.data.PPData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;
import java.util.UUID;

/** Each player's colour on the Land map. Everyone starts with one picked from their id and can choose another. */
public final class MapColors {
    public static final String[] NAMES = {"Red", "Orange", "Yellow", "Lime", "Green", "Cyan", "Blue", "Purple", "Magenta", "Pink", "Brown", "Gray", "Light Gray", "Black"};
    public static final int[] RGB = {0xB02E26, 0xF9801D, 0xFED83D, 0x80C71F, 0x5E7C16, 0x169C9C, 0x3C44AA, 0x8932B8, 0xC74EBD, 0xF38BAA, 0x835432, 0x474F52, 0x9D9D97, 0x1D1D21};
    /** Government land always shows in this colour, which no player can pick. */
    public static final int GOVERNMENT = 0x5FA8E8;

    public static int index(MinecraftServer server, UUID id) {
        var t = PPData.get(server).extra.getCompound("mapColors");
        String k = id.toString();
        if (t.contains(k)) return Math.floorMod(t.getInt(k), RGB.length);
        return Math.floorMod(id.hashCode(), 11); // starts on a bright colour, never grey or black
    }

    public static int rgb(MinecraftServer server, UUID id) { return RGB[index(server, id)]; }

    public static Component set(ServerPlayer p, String name) {
        String want = name.trim().replace('_', ' ');
        for (int i = 0; i < NAMES.length; i++) {
            if (!NAMES[i].equalsIgnoreCase(want)) continue;
            PPData d = PPData.get(p.server);
            var t = d.extra.getCompound("mapColors");
            t.putInt(p.getUUID().toString(), i);
            d.extra.put("mapColors", t);
            d.setDirty();
            return Component.literal("Your land now shows in " + NAMES[i].toLowerCase(Locale.ROOT) + " on the map.");
        }
        return Component.literal("Pick one of: " + String.join(", ", NAMES) + ".");
    }

    private MapColors() {}
}
