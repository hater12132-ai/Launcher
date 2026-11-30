package com.microsoft.playfab.utilities.multiplayer;

/**
 * Stub so libPlayFabMultiplayer.so JNI_OnLoad can FindClass this type
 * when running outside com.mojang.minecraftpe. Real MC ships the full class;
 * native RegisterNatives will attach methods onto this empty shell.
 */
public class AndroidJniHelperMultiplayer {
    private AndroidJniHelperMultiplayer() {}
}
