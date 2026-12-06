package ru.method.crystallvisual.utils.client.discord;

import ru.method.crystallvisual.CrystallVisual;
import ru.method.crystallvisual.utils.client.discord.DiscordManager;

public final class DiscordRichPresenceUtil {
    private DiscordRichPresenceUtil() {
    }

    public static void discordrpc() {
        CrystallVisual crystallVisual = CrystallVisual.getInstance();
        if (crystallVisual == null) {
            return;
        }
        DiscordManager discordManager = crystallVisual.getDiscordManager();
        if (discordManager == null) {
            return;
        }
        discordManager.init();
        discordManager.forcePresenceReplace();
    }

    public static void shutdownDiscord() {
        CrystallVisual crystallVisual = CrystallVisual.getInstance();
        if (crystallVisual == null) {
            return;
        }
        DiscordManager discordManager = crystallVisual.getDiscordManager();
        if (discordManager == null) {
            return;
        }
        discordManager.stopRPC();
    }
}

