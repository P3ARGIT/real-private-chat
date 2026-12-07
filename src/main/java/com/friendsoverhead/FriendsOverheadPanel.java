package com.friendsoverhead;

import com.google.gson.Gson;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.ui.PluginPanel;
import okhttp3.Call;
import okhttp3.OkHttpClient;

final class FriendsOverheadPanel extends PluginPanel
{
    private final FriendsOverheadConfig config;
    private final OverheadMessages overhead;
    private final Client client;
    private final ClientThread clientThread;
    private final OkHttpClient http;
    private final Gson gson;
    private final JPasswordField invite = new JPasswordField();
    private final JButton connect = new JButton("Join");
    private final JTextArea log = new JTextArea(14, 16);
    private final JLabel status = new JLabel("Disconnected");
    private final JTextField message = new JTextField();
    private final JButton send = new JButton("Send");
    private final Deque<ChatRelay.Entry> history = new ArrayDeque<>();
    private final Set<String> blocked = new HashSet<>();
    private final Timer refresh = new Timer(1_000, event -> poll());

    private ChatRelay relay;
    private Call polling;
    private Call posting;
    private String instance;
    private String accountName;
    private String channel;
    private long cursor;
    private boolean online;
    private boolean sending;

    FriendsOverheadPanel(FriendsOverheadConfig config, OverheadMessages overhead, Client client,
        ClientThread clientThread, OkHttpClient http, Gson gson)
    {
        super(false);
        this.config = config;
        this.overhead = overhead;
        this.client = client;
        this.clientThread = clientThread;
        this.http = http;
        this.gson = gson;
        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        JLabel notice = new JLabel("<html><div style='width: 195px'>External chat. Unofficial and moderated by "
            + "your channel host. Joining shares your invite key with the configured relay. Sending shares your "
            + "display name, message and world with the relay and channel members.</div></html>");
        header.add(notice);
        JLabel inviteLabel = new JLabel("Invite key");
        inviteLabel.setLabelFor(invite);
        header.add(inviteLabel);
        header.add(invite);
        header.add(connect);
        add(header, BorderLayout.NORTH);

        log.setEditable(false);
        log.setLineWrap(true);
        log.setWrapStyleWord(true);
        add(new JScrollPane(log), BorderLayout.CENTER);

        JPanel composer = new JPanel();
        composer.setLayout(new BoxLayout(composer, BoxLayout.Y_AXIS));
        status.putClientProperty("html.disable", Boolean.TRUE);
        composer.add(status);
        JLabel messageLabel = new JLabel("Message (80 characters)");
        messageLabel.setLabelFor(message);
        composer.add(messageLabel);
        message.setMaximumSize(new Dimension(Integer.MAX_VALUE, message.getPreferredSize().height));
        composer.add(message);
        composer.add(send);
        add(composer, BorderLayout.SOUTH);

        connect.addActionListener(event -> toggleConnection());
        invite.addActionListener(event -> toggleConnection());
        send.addActionListener(event -> send());
        message.addActionListener(event -> send());
        setComposerEnabled(false);
        reloadBlockedNames();
    }

    private void toggleConnection()
    {
        if (relay != null)
        {
            disconnect("Disconnected");
            return;
        }
        char[] secret = invite.getPassword();
        String key = new String(secret).strip();
        Arrays.fill(secret, '\0');
        if (!key.matches("[a-f0-9]{64}"))
        {
            setStatus("Enter a valid invite key.");
            return;
        }

        try
        {
            relay = new ChatRelay(http, gson, config.relayUrl(), key);
        }
        catch (IllegalArgumentException ex)
        {
            setStatus(ex.getMessage());
            return;
        }
        invite.setText("");
        invite.setEnabled(false);
        connect.setText("Leave");
        setStatus("Connecting...");
        refresh.start();
        poll();
    }

    void disconnect(String reason)
    {
        refresh.stop();
        relay = null;
        if (polling != null) polling.cancel();
        if (posting != null) posting.cancel();
        polling = null;
        posting = null;
        instance = null;
        accountName = null;
        channel = null;
        cursor = 0;
        online = false;
        sending = false;
        overhead.clear();
        history.clear();
        renderLog();
        invite.setEnabled(true);
        message.setText("");
        connect.setText("Join");
        setComposerEnabled(false);
        setStatus(reason);
    }

    void reloadBlockedNames()
    {
        blocked.clear();
        for (String name : config.blockedNames().split(","))
        {
            blocked.add(OverheadMessages.nameKey(name));
        }
        overhead.clear();
        renderLog();
    }

    private void poll()
    {
        overhead.expire();
        if (relay == null || polling != null) return;
        ChatRelay active = relay;
        polling = active.poll(instance, cursor, (code, batch) ->
        {
            if (relay != active) return;
            polling = null;
            if (code == 401)
            {
                disconnect("Invite rejected by relay.");
                return;
            }
            if (code != 200)
            {
                online = false;
                setComposerEnabled(false);
                setStatus("Relay unavailable. Retrying...");
                return;
            }
            boolean reconnected = !batch.instance.equals(instance);
            if (reconnected)
            {
                history.clear();
                overhead.clear();
            }
            instance = batch.instance;
            cursor = batch.cursor;
            channel = batch.channel;
            accountName = batch.name;
            boolean wasOnline = online;
            online = true;
            for (ChatRelay.Entry entry : batch.entries)
            {
                if (entry == null || entry.name == null || entry.text == null
                    || entry.name.length() > 12 || entry.text.codePointCount(0, entry.text.length()) > 80)
                {
                    continue;
                }
                history.addLast(entry);
                if (history.size() > 128) history.removeFirst();
                if (!blocked.contains(OverheadMessages.nameKey(entry.name))) overhead.add(entry);
            }
            if (reconnected || !batch.entries.isEmpty()) renderLog();
            if (!sending && !wasOnline)
            {
                setComposerEnabled(true);
                setStatus("Joined " + channel);
            }
        });
    }

    private void send()
    {
        if (!send.isEnabled() || relay == null) return;
        String text = message.getText().replaceAll("[\\p{C}\\p{Zl}\\p{Zp}]", " ").strip();
        if (text.isEmpty() || text.codePointCount(0, text.length()) > 80)
        {
            setStatus("Enter 1 to 80 characters.");
            return;
        }
        ChatRelay active = relay;
        String name = accountName;
        sending = true;
        setComposerEnabled(false);
        clientThread.invokeLater(() ->
        {
            Player player = client.getGameState() == GameState.LOGGED_IN ? client.getLocalPlayer() : null;
            String playerName = player == null ? null : player.getName();
            int world = client.getWorld();
            SwingUtilities.invokeLater(() ->
            {
                if (relay != active) return;
                if (playerName == null || !OverheadMessages.nameKey(playerName).equals(OverheadMessages.nameKey(name)))
                {
                    sending = false;
                    setComposerEnabled(online);
                    setStatus("Log in as " + name + " to send.");
                    return;
                }
                posting = active.send(text, world, (code, ignored) ->
                {
                    if (relay != active) return;
                    posting = null;
                    sending = false;
                    if (code == 401)
                    {
                        disconnect("Invite rejected by relay.");
                        return;
                    }
                    setComposerEnabled(online);
                    if (code == 201)
                    {
                        message.setText("");
                        setStatus("Joined " + channel);
                        poll();
                    }
                    else
                    {
                        setStatus(code == 429 ? "Wait a second before sending." : "Send unconfirmed. Check the log.");
                    }
                    message.requestFocusInWindow();
                });
            });
        });
    }

    private void renderLog()
    {
        StringBuilder lines = new StringBuilder();
        for (ChatRelay.Entry entry : history)
        {
            if (!blocked.contains(OverheadMessages.nameKey(entry.name)))
            {
                lines.append('#').append(entry.id).append(' ').append(entry.name)
                    .append(": ").append(entry.text).append('\n');
            }
        }
        log.setText(lines.toString());
        log.setCaretPosition(log.getDocument().getLength());
    }

    private void setComposerEnabled(boolean enabled)
    {
        message.setEnabled(enabled);
        message.setEditable(enabled);
        send.setEnabled(enabled);
    }

    private void setStatus(String text)
    {
        status.setText(text);
        status.setToolTipText(text);
    }
}
