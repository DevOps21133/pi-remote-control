package app.piremotecontrol;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Calls to the /remote extension: state, prompt, abort, and the live event stream. */
final class Api {
    static final class State {
        boolean reachable;
        boolean tokenOk;
        boolean busy;
        String model = "";
        String thinking = "";
        String name = "";
        String cwd = "";

        static State from(JSONObject o) {
            State s = new State();
            s.reachable = true;
            s.tokenOk = true;
            s.busy = o.optBoolean("busy");
            s.model = o.optString("model", "");
            s.thinking = o.optString("thinking", "");
            s.name = o.optString("name", "");
            s.cwd = o.optString("cwd", "");
            return s;
        }
    }

    interface Events {
        void onOpen();
        void onEvent(String event, JSONObject data);
        void onClosed(String reason);
    }

    private Api() {}

    private static HttpURLConnection open(Store.Conn c, String path, int readTimeoutMs) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(c.base + path).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(readTimeoutMs);
        h.setRequestProperty("X-Pi-Token", c.token);
        return h;
    }

    private static String readAll(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        char[] buf = new char[4096];
        int n;
        while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        return sb.toString();
    }

    /** Blocking; call from a worker thread. */
    static State state(Store.Conn c) {
        State s = new State();
        HttpURLConnection h = null;
        try {
            h = open(c, "/api/state", 8000);
            int code = h.getResponseCode();
            if (code == 200) return State.from(new JSONObject(readAll(h.getInputStream())));
            // 401 and 429 come from Pi itself; a gateway error means the relay is up but Pi is not.
            s.reachable = code == 401 || code == 429;
            s.tokenOk = false;
        } catch (Exception ignored) {
        } finally {
            if (h != null) h.disconnect();
        }
        return s;
    }

    /** Blocking; returns null on success or a short error text. */
    static String post(Store.Conn c, String path, JSONObject body) {
        HttpURLConnection h = null;
        try {
            h = open(c, path, 15000);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            OutputStream out = h.getOutputStream();
            out.write((body == null ? "{}" : body.toString()).getBytes(StandardCharsets.UTF_8));
            out.close();
            int code = h.getResponseCode();
            return code == 200 ? null : "Pi answered " + code;
        } catch (Exception e) {
            return "Not reachable";
        } finally {
            if (h != null) h.disconnect();
        }
    }

    /**
     * Follows the session with short repeated requests (they pass through every tunnel, unlike one long stream)
     * and blocks until the connection fails or the thread is interrupted.
     */
    static void stream(Store.Conn c, Events cb) {
        long after = -1;
        boolean open = false;
        while (!Thread.currentThread().isInterrupted()) {
            HttpURLConnection h = null;
            try {
                h = open(c, "/api/poll?after=" + after, 35000);
                int code = h.getResponseCode();
                if (code != 200) {
                    cb.onClosed(code == 401 ? "Token rejected. Scan the code from /remote again." : code == 429 ? "Locked for 15 minutes after wrong tokens." : "Pi is not running /remote");
                    return;
                }
                JSONObject d = new JSONObject(readAll(h.getInputStream()));
                if (!open) {
                    open = true;
                    cb.onOpen();
                }
                if (d.optBoolean("reset")) {
                    cb.onEvent("hello", d);
                } else {
                    org.json.JSONArray events = d.optJSONArray("events");
                    for (int i = 0; events != null && i < events.length(); i++) {
                        JSONObject e = events.getJSONObject(i);
                        JSONObject data = e.optJSONObject("data");
                        cb.onEvent(e.optString("event"), data == null ? new JSONObject() : data);
                    }
                }
                after = d.optLong("seq", after);
            } catch (Exception e) {
                cb.onClosed("Connection lost");
                return;
            } finally {
                if (h != null) h.disconnect();
            }
        }
    }
}
