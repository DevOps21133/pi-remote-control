package app.piremotecontrol;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** First screen: the saved connections with their live status. */
public class MainActivity extends Activity {
    private LinearLayout list;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final Map<String, Api.State> states = new HashMap<>();
    private boolean visible;

    private final Runnable poll = new Runnable() {
        public void run() {
            if (!visible) return;
            refreshStates();
            main.postDelayed(this, 6000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);

        TextView add = Ui.mono(this, "+", 26, Ui.VIOLET);
        add.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 10), Ui.dp(this, 2));
        add.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, AddActivity.class));
            }
        });
        root.addView(Ui.topBar(this, "\u03c0 remote control", false, add));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        list = Ui.column(this);
        list.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 24));
        scroll.addView(list);
        root.addView(scroll, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);
        Ui.fitSystemBars(root);
        handleLink(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        handleLink(i);
    }

    /** piremote://pair?url=... opened from a browser or another app. */
    private void handleLink(Intent i) {
        if (i == null || i.getData() == null) return;
        Store.Conn k = Store.parse(i.getData().toString());
        if (k == null) {
            Toast.makeText(this, "That link is not a Pi remote address", Toast.LENGTH_LONG).show();
            return;
        }
        Store.put(this, k);
        Toast.makeText(this, "Connection added", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        render();
        main.post(poll);
    }

    @Override
    protected void onPause() {
        super.onPause();
        visible = false;
        main.removeCallbacks(poll);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pool.shutdownNow();
    }

    private void refreshStates() {
        for (final Store.Conn k : Store.all(this)) {
            pool.execute(new Runnable() {
                public void run() {
                    final Api.State s = Api.state(k);
                    main.post(new Runnable() {
                        public void run() {
                            states.put(k.id, s);
                            if (s.name.length() > 0 && k.name.equals(android.net.Uri.parse(k.base).getHost())) Store.rename(MainActivity.this, k.id, s.name);
                            if (visible) render();
                        }
                    });
                }
            });
        }
    }

    private void render() {
        list.removeAllViews();
        List<Store.Conn> all = Store.all(this);
        if (all.isEmpty()) {
            list.addView(empty());
            return;
        }
        TextView head = Ui.mono(this, "CONNECTIONS", 11, Ui.DIM);
        head.setLetterSpacing(0.12f);
        head.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), 0, Ui.dp(this, 8));
        list.addView(head);
        for (Store.Conn k : all) list.addView(card(k));
    }

    private View empty() {
        LinearLayout box = Ui.column(this);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 70), Ui.dp(this, 20), 0);
        TextView pi = Ui.mono(this, "\u03c0", 64, Ui.VIOLET);
        pi.setGravity(Gravity.CENTER);
        box.addView(pi);
        TextView t = Ui.mono(this, "No connections yet", 18, Ui.TEXT);
        t.setTypeface(Ui.MONO, Typeface.BOLD);
        t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        t.setGravity(Gravity.CENTER);
        box.addView(t, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0));
        TextView how = Ui.text(this, "Type  /remote  in Pi on your computer,\nthen scan the code it shows.", 15, Ui.MUTED);
        how.setGravity(Gravity.CENTER);
        how.setLineSpacing(Ui.dp(this, 3), 1f);
        box.addView(how);
        TextView go = Ui.button(this, "Add a connection", true);
        LinearLayout.LayoutParams lp = Ui.lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0);
        lp.topMargin = Ui.dp(this, 26);
        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, AddActivity.class));
            }
        });
        box.addView(go, lp);
        return box;
    }

    private View card(final Store.Conn k) {
        Api.State s = states.get(k.id);
        LinearLayout card = Ui.row(this);
        card.setBackground(Ui.ripple(Ui.outline(Ui.PANEL, Ui.LINE, Ui.dp(this, 14), Ui.dp(this, 1))));
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 15), Ui.dp(this, 14), Ui.dp(this, 15));
        LinearLayout.LayoutParams clp = Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0);
        clp.bottomMargin = Ui.dp(this, 10);
        card.setLayoutParams(clp);

        int color = Ui.DIM;
        String status = "checking\u2026";
        if (s != null) {
            if (s.reachable && s.tokenOk) {
                color = s.busy ? Ui.YELLOW : Ui.GREEN;
                status = (s.busy ? "working" : "ready") + (s.model.length() > 0 ? "  \u00b7  " + shortModel(s.model) : "");
            } else if (s.reachable) {
                color = Ui.RED;
                status = "token rejected \u2014 scan again";
            } else {
                status = "offline";
            }
        }
        View dot = new View(this);
        dot.setBackground(Ui.box(color, Ui.dp(this, 6)));
        LinearLayout.LayoutParams dlp = Ui.lp(Ui.dp(this, 10), Ui.dp(this, 10), 0);
        dlp.rightMargin = Ui.dp(this, 14);
        card.addView(dot, dlp);

        LinearLayout mid = Ui.column(this);
        TextView name = Ui.mono(this, k.name, 16, Ui.TEXT);
        name.setTypeface(Ui.MONO, Typeface.BOLD);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mid.addView(name);
        TextView sub = Ui.mono(this, status, 12, s != null && s.reachable && !s.tokenOk ? Ui.RED : Ui.MUTED);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub.setPadding(0, Ui.dp(this, 3), 0, 0);
        mid.addView(sub);
        card.addView(mid, Ui.lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        TextView chevron = Ui.mono(this, "\u203a", 22, Ui.DIM);
        chevron.setPadding(Ui.dp(this, 8), 0, 0, Ui.dp(this, 3));
        card.addView(chevron);

        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, ChatActivity.class).putExtra("id", k.id));
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                menu(k);
                return true;
            }
        });
        return card;
    }

    static String shortModel(String model) {
        int slash = model.lastIndexOf('/');
        String m = slash >= 0 ? model.substring(slash + 1) : model;
        return m.length() > 26 ? m.substring(0, 25) + "\u2026" : m;
    }

    private void menu(final Store.Conn k) {
        new AlertDialog.Builder(this)
                .setTitle(k.name)
                .setItems(new String[]{"Rename", "Remove"}, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) rename(k);
                        else {
                            Store.remove(MainActivity.this, k.id);
                            render();
                        }
                    }
                })
                .show();
    }

    private void rename(final Store.Conn k) {
        final EditText in = new EditText(this);
        in.setText(k.name);
        in.setSingleLine(true);
        in.setSelection(k.name.length());
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        wrap.addView(in);
        new AlertDialog.Builder(this)
                .setTitle("Rename")
                .setView(wrap)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String n = in.getText().toString().trim();
                        if (n.length() > 0) Store.rename(MainActivity.this, k.id, n);
                        render();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
