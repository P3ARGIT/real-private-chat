package com.friendsoverhead;

import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import okhttp3.OkHttpClient;

@PluginDescriptor(
    name = "Real Private Chat",
    description = "Invite-only external chat for friends with a labeled overhead overlay",
    tags = {"chat", "friends", "overhead"},
    enabledByDefault = false
)
public final class FriendsOverheadPlugin extends Plugin
{
    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private ClientToolbar toolbar;
    @Inject private OverlayManager overlays;
    @Inject private FriendsOverheadConfig config;
    @Inject private OkHttpClient http;
    @Inject private Gson gson;

    private FriendsOverheadPanel panel;
    private FriendsOverheadOverlay overlay;
    private NavigationButton button;

    @Provides
    FriendsOverheadConfig provideConfig(ConfigManager manager)
    {
        return manager.getConfig(FriendsOverheadConfig.class);
    }

    @Override
    protected void startUp()
    {
        OverheadMessages messages = new OverheadMessages();
        panel = new FriendsOverheadPanel(config, messages, client, clientThread, http, gson);
        overlay = new FriendsOverheadOverlay(client, messages);
        button = NavigationButton.builder().tooltip("Real Private Chat").icon(chatIcon()).panel(panel).build();
        overlays.add(overlay);
        toolbar.addNavigation(button);
    }

    @Override
    protected void shutDown()
    {
        panel.disconnect("Disconnected");
        toolbar.removeNavigation(button);
        overlays.remove(overlay);
        panel = null;
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event)
    {
        if (!event.getGroup().equals("friendsoverhead")) return;
        SwingUtilities.invokeLater(() ->
        {
            if (panel == null) return;
            if (event.getKey().equals("blockedNames")) panel.reloadBlockedNames();
            if (event.getKey().equals("relayUrl")) panel.disconnect("Relay changed. Join again.");
        });
    }

    private static BufferedImage chatIcon()
    {
        BufferedImage icon = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = icon.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setColor(new Color(158, 238, 255));
        graphics.fillRoundRect(2, 4, 20, 14, 6, 6);
        graphics.fillPolygon(new int[]{6, 6, 12}, new int[]{16, 22, 16}, 3);
        graphics.setColor(new Color(25, 45, 54));
        for (int x = 6; x <= 16; x += 5)
        {
            graphics.fillOval(x, 10, 3, 3);
        }
        graphics.dispose();
        return icon;
    }
}
