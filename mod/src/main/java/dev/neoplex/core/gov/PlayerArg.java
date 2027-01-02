package dev.neoplex.core.gov;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.neoplex.core.data.PPData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.GameProfileArgument;

import java.util.UUID;

/** The "player" of a command that works on people who are away too: a name as typed, or the id the menu sends, so nobody else is meant by a like or changed name. */
public final class PlayerArg {
    public static GameProfile one(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        for (var n : c.getNodes()) {
            if (!n.getNode().getName().equals("player")) continue;
            String raw = n.getRange().get(c.getInput());
            if (raw.length() != 36) break;
            UUID id;
            try { id = UUID.fromString(raw); } catch (IllegalArgumentException e) { break; }
            var server = c.getSource().getServer();
            var online = server.getPlayerList().getPlayer(id);
            if (online != null) return online.getGameProfile();
            var r = PPData.get(server).players.get(id);
            if (r != null && r.lastName != null && !r.lastName.isEmpty()) return new GameProfile(id, r.lastName);
            var cache = server.getProfileCache();
            if (cache != null) {
                var opt = cache.get(id);
                if (opt.isPresent()) return opt.get();
            }
        }
        return GameProfileArgument.getGameProfiles(c, "player").iterator().next();
    }

    private PlayerArg() {}
}
