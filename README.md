# Pi Remote Control

Control a running [Pi](https://pi.dev) session from your phone. Type `/remote` in Pi, scan the code with the Android app, and chat with your agent from anywhere, by text or by voice.

**Download and step-by-step guide: https://devops21133.github.io/pi-remote-control/**

> **New in 1.2.0:** the chat follows a long answer while Pi writes it and stays smooth however long it gets; scroll up to read and it waits for you; a short network break no longer reloads the conversation. [Changelog](CHANGELOG.md)
>
> **Want Pi to have a web browser too?** [Turbo Pi](https://devops21133.github.io/turbo-pi/) is this remote control plus a browser the model drives itself, in one package.

<p>
  <img src="screenshots/list.png" width="230" alt="Connections">
  <img src="screenshots/chat.png" width="230" alt="Chat">
  <img src="screenshots/add.png" width="230" alt="Add a connection">
</p>

## What you need

1. **Pi**, the terminal coding agent, version 1.12 or newer: `npm install -g @earendil-works/pi-coding-agent`
2. **This extension**, which adds the `/remote` command to Pi
3. **The Android app** (Android 8 or newer)

## Set up

```bash
# 1. add the /remote command to Pi
pi install git:github.com/DevOps21133/pi-remote-control
```

2. Install the app: download [`pi-remote-control.apk`](https://devops21133.github.io/pi-remote-control/pi-remote-control.apk) on your phone and open it. Android asks once to allow installing from this source.
3. Start `pi` and type `/remote`. A QR code appears above the input line.
4. In the app tap **Add a connection**, then **Scan code**, and point the camera at the code.

That's it. The computer stays in the app's list; whenever Pi runs with `/remote` on it shows a green dot.

## How it connects

No server, no account, no router setup. On first use `/remote` fetches [`cloudflared`](https://github.com/cloudflare/cloudflared) from Cloudflare's GitHub releases (about 40 MB, checked against the published checksum) and opens a free quick tunnel from your computer. The QR code carries that address and a 48-character access token.

- The address changes each time `/remote` starts, so scan the new code once per session. The app updates the saved computer; it does not add a second entry.
- macOS: install `cloudflared` yourself (`brew install cloudflared`). Windows is in the code but untested.

| Command | What it does |
|---|---|
| `/remote` | start and show the code |
| `/remote status` | show the code again |
| `/remote hide` | hide the code (it also hides when a phone connects) |
| `/remote stop` | end remote control and close the tunnel |
| `/remote lan` | local network only, plain http |
| `/remote tailscale` | https through Tailscale serve (untested) |

### A fixed address with your own relay

If you have a server, `~/.pi/agent/remote.json` gives you an address that never changes:

```json
{ "name": "workstation", "sshHost": "my-server", "port": 18770, "publicUrl": "https://remote.example.com" }
```

Pi then runs `ssh -N -R 127.0.0.1:18770:127.0.0.1:8770 my-server`, and your server must pass `publicUrl` on to `127.0.0.1:18770` over https (for example with nginx `proxy_pass`, buffering off).

## In the app

- **Connections:** every saved computer with live status (ready, working, offline) and its model. Long-press to rename or remove.
- **Chat:** the live session, streamed. Thinking and tool calls are shown small. **stop** interrupts Pi.
- **Voice:** the microphone sends what you say. **read aloud** speaks the answers, **hands-free** listens again after each answer.
- No phone? The address from `/remote` also opens as a page in any browser.

## Security

Anyone with the address and token can type into your Pi session, and Pi can run commands on your computer. Treat the QR code like a password.

- The token is created on first use and stored in `~/.pi/agent/remote-token`. Delete the file to get a new one.
- Eight wrong tokens from one address lock it out for 15 minutes.
- With the quick tunnel, traffic passes through Cloudflare. A quick tunnel is a free service without guarantees.
- Voice recognition uses the speech service of your phone, which may send audio to its provider. Your model and your session stay on your computer.
- `/remote stop`, or closing Pi, closes the tunnel.

## Build the app yourself

Plain Java, no Gradle, no AndroidX. Needs JDK 17 and the Android SDK (platform 35, build-tools).

```bash
keytool -genkeypair -keystore keys/release.jks -alias release -keyalg RSA -keysize 4096 -validity 10000
echo 'your-keystore-password' > keys/release.pass
JAVA_HOME=/path/to/jdk ANDROID_SDK=/path/to/sdk android/build.sh
```

## Credits

This is an independent community project. It is not made or endorsed by the Pi team.

- **[Pi](https://github.com/earendil-works/pi)** by Mario Zechner and the team at Earendil is the agent this controls; its extension API is what makes this possible. Site: [pi.dev](https://pi.dev)
- [ZXing](https://github.com/zxing/zxing) (Apache 2.0) reads the QR code in the app; `android/libs/core-3.6.0.jar` is its unmodified core library.
- [cloudflared](https://github.com/cloudflare/cloudflared) (Apache 2.0) provides the tunnel.

MIT license.
