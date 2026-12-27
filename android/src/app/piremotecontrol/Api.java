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
import java.util.ArrayList;
import java.util.List;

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

    static final class Event {
        final String name;
        final JSONObject data;

        Event(String name, JSONObject data) {
            this.name = name;
            this.data = data;
        }
    }

    interface Events {
        void onOpen();

        /** One answer of Pi: its events in order, and the place in Pi's list they reach up to. */
        void onEvents(List<Event> events, long seq);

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

    /** What Pi is doing now, or null when it cannot be asked. */
    private static JSONObject stateJson(Store.Conn c) {
        HttpURLConnection h = null;
        try {
            h = open(c, "/api/state", 8000);
            if (h.getResponseCode() != 200) return null;
            InputStream in = h.getInputStream();
            try {
                return new JSONObject(readAll(in));
            } finally {
                in.close();
            }
        } catch (Exception e) {
            if (h != null) h.disconnect();
            return null;
        }
    }

    /**
     * Follows the session with short repeated requests (they pass through every tunnel, unlike one long stream)
     * and blocks until the connection is lost or the thread is interrupted. after[0] is the place in Pi's list of
     * events to go on from (-1: load everything); it moves forward with every answer, so a caller that comes back
     * with the same array goes on where it stopped and nothing is loaded twice.
     */
    static void stream(Store.Conn c, long[] after, Events cb) {
        boolean open = false;
        int failures = 0;
        while (!Thread.currentThread().isInterrupted()) {
            HttpURLConnection h = null;
            boolean refused = false;
            try {
                h = open(c, "/api/poll?after=" + after[0], 35000);
                int code = h.getResponseCode();
                if (code == 401 || code == 429) {
                    h.disconnect();
                    cb.onClosed(code == 401 ? "Token rejected. Scan the code from /remote again." : "Locked for 15 minutes after wrong tokens.");
                    return;
                }
                if (code != 200) {
                    refused = true;
                    throw new java.io.IOException("status " + code);
                }
                JSONObject d;
                InputStream in = h.getInputStream();
                try {
                    d = new JSONObject(readAll(in));
                } finally {
                    in.close(); // closed, not disconnected: the connection is kept for the next request
                }
                failures = 0;
                List<Event> events = new ArrayList<>();
                boolean reset = d.optBoolean("reset");
                if (reset) {
                    events.add(new Event("hello", d));
                } else {
                    org.json.JSONArray list = d.optJSONArray("events");
                    for (int i = 0; list != null && i < list.length(); i++) {
                        JSONObject e = list.getJSONObject(i);
                        JSONObject data = e.optJSONObject("data");
                        events.add(new Event(e.optString("event"), data == null ? new JSONObject() : data));
                    }
                }
                if (!open) {
                    open = true;
                    cb.onOpen();
                    // Going on after a break: the header may be out of date, so ask what Pi is doing now.
                    JSONObject now = reset ? null : stateJson(c);
                    if (now != null) events.add(new Event("state", now));
                }
                after[0] = d.optLong("seq", after[0]);
                if (!events.isEmpty()) cb.onEvents(events, after[0]);
            } catch (Exception e) {
                if (h != null) h.disconnect();
                if (Thread.currentThread().isInterrupted()) return;
                // One failed request is not a lost connection: phones change networks and tunnels hiccup.
                if (++failures >= 3) {
                    cb.onClosed(refused ? "Pi is not running /remote" : "Connection lost");
                    return;
                }
                try {
                    Thread.sleep(500L * failures);
                } catch (InterruptedException stop) {
                    return;
                }
            }
        }
    }
}
