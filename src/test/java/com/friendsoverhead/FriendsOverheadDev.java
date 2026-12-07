package com.friendsoverhead;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public final class FriendsOverheadDev
{
    public static void main(String[] args) throws Exception
    {
        ExternalPluginManager.loadBuiltin(FriendsOverheadPlugin.class);
        RuneLite.main(args);
    }
}
