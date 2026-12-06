package ru.method.crystallvisual.utils.client.discord.callbacks;

import com.sun.jna.Callback;

public interface ErroredCallback
extends Callback {
    public void apply(int var1, String var2);
}

