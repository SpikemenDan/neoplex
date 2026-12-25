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

    /** The party (Faction or Gang) colour: picked by its leader or a party admin, else one from its id. */
    public static int teamRgb(MinecraftServer server, UUID partyId) {
        var t = PPData.get(server).extra.getCompound("teamColors");
        String k = partyId.toString();
        return RGB[t.contains(k) ? Math.floorMod(t.getInt(k), RGB.length) : Math.floorMod(partyId.hashCode(), 11)];
    }

    /** The colour others see for this player's land when they hover it: their party's, else their own. */
    public static int shownRgb(MinecraftServer server, UUID owner) {
        var party = dev.neoplex.core.opac.Opac.api(server).getPartyManager().getPartyByMember(owner);
        return party == null ? rgb(server, owner) : teamRgb(server, party.getId());
    }

    /** May this player change their party's colour? The leader and party admins can, and server admins. */
    public static boolean canEditTeam(ServerPlayer p) {
        var party = dev.neoplex.core.opac.Opac.api(p.server).getPartyManager().getPartyByMember(p.getUUID());
        if (party == null) return false;
        if (p.hasPermissions(2) || party.getOwner().getUUID().equals(p.getUUID())) return true;
        var me = party.getMemberInfo(p.getUUID());
        String rank = me == null ? "" : me.getRank().name();
        return rank.equals("ADMIN") || rank.equals("MODERATOR");
    }

    /** "Faction" for Settlers, "Gang" for Drifters. */
    public static String teamWord(MinecraftServer server, UUID id) {
        var r = PPData.get(server).player(id);
        return r.status == dev.neoplex.core.data.Status.PLUNDERER ? "Gang" : "Faction";
    }

    public static Component setTeam(ServerPlayer p, String name) {
        var party = dev.neoplex.core.opac.Opac.api(p.server).getPartyManager().getPartyByMember(p.getUUID());
        String word = teamWord(p.server, p.getUUID()).toLowerCase(Locale.ROOT);
        if (party == null) return Component.literal("You aren't in a " + word + ". Make one in the parties menu of Open Parties and Claims.");
        if (!canEditTeam(p)) return Component.literal("Only your " + word + "'s leader can change its color.");
        String want = name.trim().replace('_', ' ');
        for (int i = 0; i < NAMES.length; i++) {
            if (!NAMES[i].equalsIgnoreCase(want)) continue;
            PPData d = PPData.get(p.server);
            var t = d.extra.getCompound("teamColors");
            t.putInt(party.getId().toString(), i);
            d.extra.put("teamColors", t);
            d.setDirty();
            return Component.literal("Your " + word + "'s land now shows in " + NAMES[i].toLowerCase(Locale.ROOT) + " on the map.");
        }
        return Component.literal("Pick one of: " + String.join(", ", NAMES) + ".");
    }

    private MapColors() {}
}
