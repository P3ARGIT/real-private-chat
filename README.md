# Real Private Chat

Real Private Chat is an invite-only chat plugin for RuneLite. Everyone in the same channel sees messages in the plugin sidebar, including friends on other worlds. When a sender is visible on the same world, their latest message also appears above their character for up to five seconds. The cyan `[FC]` prefix identifies external chat.

Each friend runs the plugin and joins the same relay channel. The plugin uses its own text field and a local RuneLite overlay. It works independently of the OSRS chat box and account mute status. Players using regular RuneLite or another client will only see native OSRS chat.

## Host a channel

1. Install Node.js 20 or newer. Run `node relay/new-invite.mjs` once for each friend. Send each person their own invite key privately. Keep the SHA-256 roster values for step 2.
2. Create `relay/rooms.json`. The top-level keys are channel names. In each channel, map each player's exact OSRS display name to their SHA-256 roster value. Replace the example values below with the generated 64-character hashes.

   ```json
   {
     "My Friends": {
       "Alice": "replace with Alice's SHA-256 value",
       "Bob": "replace with Bob's SHA-256 value"
     }
   }
   ```

3. Run `node relay/server.mjs` from the project directory. It listens at `http://127.0.0.1:8787` for local testing. To reach friends on other computers, run the relay on a shared host behind an HTTPS reverse proxy and give everyone its HTTPS URL. The proxy should forward `/v1/messages` and preserve the `Authorization` header. The relay binds to loopback by default. Keep invite keys and Authorization headers out of logs.

The channel host moderates the room. To revoke access, remove the member's roster entry and restart the relay. The relay assigns sender names from the roster, so verify names with your friends when issuing keys. Join requests send the invite key to the relay. Messages share the sender's roster name, world number and text with the relay and authenticated members of the same channel. The relay operator can read messages. The relay holds the last 128 messages per channel in memory and clears them on restart.

## Build and join from RuneLite

With JDK 17+ and `JAVA_HOME` configured, run the following from the project directory on Windows. Use `sh ./gradlew` on macOS or Linux.

```powershell
.\gradlew.bat build
.\gradlew.bat run
```

1. In the development client, open RuneLite settings, find **Real Private Chat** and enable it.
2. Set **Relay URL** to the host's address. The default works if the relay is running on your own computer.
3. Open the chat bubble icon in the sidebar. Enter your invite key and click **Join**.
4. Log in using the OSRS name assigned to your invite. Type in the plugin sidebar and press Enter or click **Send**. Stand near another channel member on the same world to see each other's overhead messages.
5. To hide a sender from your sidebar and overhead view, add their display name to **Blocked names** in the plugin settings. Separate multiple names with commas.

The `run` task uses an isolated RuneLite profile under `.runelite-dev`. If you use a Jagex Account, sign in through the [RuneLite developer client's Jagex Account panel](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts). The JAR under `build/libs` contains the compiled plugin for development. The stock RuneLite client installs third-party plugins via the Plugin Hub.

[RuneLite Plugin Hub information](https://github.com/runelite/runelite/wiki/Information-about-the-Plugin-Hub) · [Jagex third-party chat rules](https://legal.jagex.com/docs/rules/macro-and-client-features-not-permitted)
