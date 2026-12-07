package com.friendsoverhead;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import javax.swing.SwingUtilities;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

final class ChatRelay
{
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final int MAX_RESPONSE = 256 * 1024;
    private final OkHttpClient http;
    private final Gson gson;
    private final HttpUrl endpoint;
    private final String token;

    ChatRelay(OkHttpClient http, Gson gson, String address, String token)
    {
        HttpUrl url = HttpUrl.parse(address.trim());
        if (url == null || !url.username().isEmpty() || !url.password().isEmpty()
            || url.query() != null || url.fragment() != null
            || (!url.isHttps() && !url.host().equals("127.0.0.1") && !url.host().equals("::1")))
        {
            throw new IllegalArgumentException("Use an HTTPS relay URL or local loopback HTTP.");
        }
        endpoint = url.newBuilder().addPathSegments("v1/messages").build();
        this.token = token;
        this.gson = gson;
        this.http = http.newBuilder().cookieJar(CookieJar.NO_COOKIES)
            .followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false).callTimeout(5, TimeUnit.SECONDS).build();
    }

    Call poll(String instance, long cursor, BiConsumer<Integer, Batch> callback)
    {
        HttpUrl.Builder url = endpoint.newBuilder();
        if (instance != null)
        {
            url.addQueryParameter("instance", instance).addQueryParameter("after", Long.toString(cursor));
        }
        return dispatch(request(url.build()).build(), true, callback);
    }

    Call send(String text, int world, BiConsumer<Integer, Batch> callback)
    {
        String json = gson.toJson(new OutgoingMessage(text, world));
        return dispatch(request(endpoint).post(RequestBody.create(JSON, json)).build(), false, callback);
    }

    private Request.Builder request(HttpUrl url)
    {
        return new Request.Builder().url(url).header("Authorization", "Bearer " + token)
            .header("Accept", "application/json").cacheControl(okhttp3.CacheControl.FORCE_NETWORK);
    }

    private Call dispatch(Request request, boolean poll, BiConsumer<Integer, Batch> callback)
    {
        Call call = http.newCall(request);
        call.enqueue(new Callback()
        {
            @Override
            public void onFailure(Call call, IOException exception)
            {
                deliver(0, null);
            }

            @Override
            public void onResponse(Call call, Response response)
            {
                try (Response reply = response)
                {
                    if (!poll || reply.code() != 200)
                    {
                        deliver(reply.code(), null);
                        return;
                    }
                    try (okhttp3.ResponseBody body = reply.peekBody(MAX_RESPONSE + 1L))
                    {
                        Batch batch = body.contentLength() <= MAX_RESPONSE ? gson.fromJson(body.string(), Batch.class) : null;
                        if (batch == null || batch.instance == null || batch.channel == null
                            || batch.name == null || batch.entries == null)
                        {
                            deliver(0, null);
                            return;
                        }
                        deliver(200, batch);
                    }
                }
                catch (IOException | JsonParseException exception)
                {
                    deliver(0, null);
                }
            }

            private void deliver(int status, Batch batch)
            {
                SwingUtilities.invokeLater(() -> callback.accept(status, batch));
            }
        });
        return call;
    }

    static final class Batch
    {
        String instance;
        String channel;
        String name;
        long cursor;
        List<Entry> entries;
    }

    static final class Entry
    {
        String name;
        String text;
        int world;
        long id;
        long ageMs;
    }

    private static final class OutgoingMessage
    {
        final String text;
        final int world;

        OutgoingMessage(String text, int world)
        {
            this.text = text;
            this.world = world;
        }
    }
}
