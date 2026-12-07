package com.friendsoverhead;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

final class OverheadMessages
{
    private static final long LIFETIME_MS = 5_000;
    private final Map<String, Bubble> bubbles = new ConcurrentHashMap<>();

    static String nameKey(String name)
    {
        return name.replace('\u00a0', ' ').replace('_', ' ').replace('-', ' ').strip().toLowerCase(Locale.ROOT);
    }

    void add(ChatRelay.Entry entry)
    {
        long remaining = LIFETIME_MS - Math.max(0, entry.ageMs);
        if (remaining > 0)
        {
            bubbles.put(nameKey(entry.name),
                new Bubble(entry.text, entry.world, System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(remaining)));
        }
    }

    String get(String name, int world)
    {
        Bubble bubble = bubbles.get(nameKey(name));
        return bubble != null && bubble.world == world && bubble.expiresAt - System.nanoTime() > 0
            ? bubble.text : null;
    }

    boolean isEmpty()
    {
        return bubbles.isEmpty();
    }

    void expire()
    {
        long now = System.nanoTime();
        bubbles.values().removeIf(bubble -> bubble.expiresAt - now <= 0);
    }

    void clear()
    {
        bubbles.clear();
    }

    private static final class Bubble
    {
        final String text;
        final int world;
        final long expiresAt;

        Bubble(String text, int world, long expiresAt)
        {
            this.text = text;
            this.world = world;
            this.expiresAt = expiresAt;
        }
    }
}
