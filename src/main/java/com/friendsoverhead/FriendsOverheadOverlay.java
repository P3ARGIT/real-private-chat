package com.friendsoverhead;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

final class FriendsOverheadOverlay extends Overlay
{
    private static final Color CHAT_COLOR = new Color(158, 238, 255);
    private static final Font FONT = new Font(Font.DIALOG, Font.BOLD, 12);
    private final Client client;
    private final OverheadMessages messages;

    FriendsOverheadOverlay(Client client, OverheadMessages messages)
    {
        this.client = client;
        this.messages = messages;
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.UNDER_WIDGETS);
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        if (messages.isEmpty() || client.getGameState() != GameState.LOGGED_IN) return null;
        Player localPlayer = client.getLocalPlayer();
        if (localPlayer == null) return null;
        int world = client.getWorld();
        WorldView view = localPlayer.getWorldView();
        drawPlayer(graphics, localPlayer, world);
        if (view != null)
        {
            for (Player player : view.players())
            {
                if (player != localPlayer) drawPlayer(graphics, player, world);
            }
        }
        return null;
    }

    private void drawPlayer(Graphics2D graphics, Player player, int world)
    {
        String name = player.getName();
        String text = name == null ? null : messages.get(name, world);
        if (text == null) return;
        int height = player.getLogicalHeight() + (player.getOverheadText() == null ? 28 : 55);
        Point anchor = player.getCanvasTextLocation(graphics, "", height);
        if (anchor == null) return;

        AttributedString label = new AttributedString("[FC] " + text);
        label.addAttribute(TextAttribute.FONT, FONT);
        LineBreakMeasurer measurer = new LineBreakMeasurer(label.getIterator(), graphics.getFontRenderContext());
        List<TextLayout> lines = new ArrayList<>();
        while (measurer.getPosition() < label.getIterator().getEndIndex())
        {
            lines.add(measurer.nextLayout(230));
        }
        Graphics2D layer = (Graphics2D) graphics.create();
        try
        {
            float y = anchor.getY();
            for (int index = lines.size() - 1; index >= 0; index--)
            {
                TextLayout line = lines.get(index);
                float x = anchor.getX() - line.getAdvance() / 2;
                layer.setColor(Color.BLACK);
                line.draw(layer, x + 1, y + 1);
                layer.setColor(CHAT_COLOR);
                line.draw(layer, x, y);
                y -= line.getAscent() + line.getDescent() + 1;
            }
        }
        finally
        {
            layer.dispose();
        }
    }
}
