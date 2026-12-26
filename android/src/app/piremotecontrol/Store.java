package app.piremotecontrol;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Saved connections. Kept in the app's private storage; the token never leaves the phone except to its own host. */
final class Store {
    static final class Conn {
        String id;
        String name;
        String base;   // https://host:port
        String token;
        String dev = ""; // stable id of the computer, sent as d= in the address; empty for older addresses

        String host() {
            Uri u = Uri.parse(base);
            return u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : "");
        }
    }

    private static final String PREFS = "connections";
    private static final String KEY = "list";

    private Store() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static List<Conn> all(Context c) {
        List<Conn> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Conn k = new Conn();
                k.id = o.getString("id");
                k.name = o.getString("name");
                k.base = o.getString("base");
                k.token = o.getString("token");
                k.dev = o.optString("dev", "");
                out.add(k);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static void save(Context c, List<Conn> list) {
        JSONArray a = new JSONArray();
        try {
            for (Conn k : list) {
                JSONObject o = new JSONObject();
                o.put("id", k.id);
                o.put("name", k.name);
                o.put("base", k.base);
                o.put("token", k.token);
                o.put("dev", k.dev);
                a.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString(KEY, a.toString()).apply();
    }

    static Conn get(Context c, String id) {
        for (Conn k : all(c)) if (k.id.equals(id)) return k;
        return null;
    }

    /** Adds the connection, or updates the saved one for the same computer (its address may have changed). */
    static Conn put(Context c, Conn n) {
        List<Conn> list = all(c);
        for (Conn k : list) {
            if (k.base.equals(n.base) || (n.dev.length() > 0 && n.dev.equals(k.dev))) {
                boolean hadOwnName = !k.name.equals(Uri.parse(k.base).getHost());
                k.base = n.base;
                k.token = n.token;
                k.dev = n.dev;
                if (!hadOwnName && n.name != null && n.name.length() > 0) k.name = n.name;
                save(c, list);
                return k;
            }
        }
        n.id = UUID.randomUUID().toString();
        list.add(n);
        save(c, list);
        return n;
    }

    static void rename(Context c, String id, String name) {
        List<Conn> list = all(c);
        for (Conn k : list) if (k.id.equals(id)) k.name = name;
        save(c, list);
    }

    static void remove(Context c, String id) {
        List<Conn> list = all(c);
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).id.equals(id)) list.remove(i);
        save(c, list);
    }

    /**
     * Reads the address that /remote prints: https://host:port/?t=TOKEN, or the same wrapped as
     * piremote://pair?url=... Returns null when it is not a usable address.
     */
    static Conn parse(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        try {
            Uri u = Uri.parse(s);
            if ("piremote".equals(u.getScheme())) {
                String inner = u.getQueryParameter("url");
                if (inner == null) return null;
                u = Uri.parse(inner);
            }
            String scheme = u.getScheme();
            String token = u.getQueryParameter("t");
            if (u.getHost() == null || token == null || token.length() < 16) return null;
            if (!"https".equals(scheme) && !"http".equals(scheme)) return null;
            Conn k = new Conn();
            k.base = scheme + "://" + u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : "");
            k.token = token;
            String dev = u.getQueryParameter("d");
            k.dev = dev == null ? "" : dev;
            String name = u.getQueryParameter("name");
            k.name = name != null && name.length() > 0 ? name : u.getHost();
            return k;
        } catch (Exception e) {
            return null;
        }
    }
}
