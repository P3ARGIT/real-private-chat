package com.friendsoverhead;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("friendsoverhead")
public interface FriendsOverheadConfig extends Config
{
    @ConfigItem(keyName = "relayUrl", name = "Relay URL", position = 0,
        description = "Joining sends your invite key to this relay. Sending a message also shares your chat text and world with the relay and channel members.",
        warning = "Use a relay you trust. Its operator can read your display name, world and messages.")
    default String relayUrl()
    {
        return "http://127.0.0.1:8787";
    }

    @ConfigItem(keyName = "blockedNames", name = "Blocked names", position = 1,
        description = "Comma-separated display names to hide from your channel log and overhead view.")
    default String blockedNames()
    {
        return "";
    }
}
