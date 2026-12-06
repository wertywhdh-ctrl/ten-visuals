package ru.method.crystallvisual.utils.client.discord.callbacks;

import com.sun.jna.Callback;
import ru.method.crystallvisual.utils.client.discord.utils.DiscordUser;

public interface JoinRequestCallback
extends Callback {
    public void apply(DiscordUser var1);
}

