package app.piremotecontrol;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Add a connection: scan the code that /remote shows, or paste its address. */
public class AddActivity extends Activity {
    private static final int SCAN = 1;
    private EditText link;
    private EditText name;
    private TextView error;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(Ui.topBar(this, "Add a connection", true, null));

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = Ui.column(this);
        int p = Ui.dp(this, 20);
        body.setPadding(p, Ui.dp(this, 8), p, p);
        scroll.addView(body);
        root.addView(scroll, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        body.addView(step("1", "On your computer, type  /remote  in Pi."));
        body.addView(step("2", "Scan the code it shows."));

        TextView scan = Ui.button(this, "Scan code", true);
        LinearLayout.LayoutParams slp = Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0);
        slp.topMargin = Ui.dp(this, 14);
        scan.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivityForResult(new Intent(AddActivity.this, ScanActivity.class), SCAN);
            }
        });
        body.addView(scan, slp);

        TextView or = Ui.mono(this, "OR PASTE THE ADDRESS", 11, Ui.DIM);
        or.setLetterSpacing(0.12f);
        or.setPadding(Ui.dp(this, 2), Ui.dp(this, 30), 0, Ui.dp(this, 8));
        body.addView(or);

        link = field("https://\u2026/?t=\u2026", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        body.addView(link);

        TextView paste = Ui.button(this, "Paste from clipboard", false);
        LinearLayout.LayoutParams plp = Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0);
        plp.topMargin = Ui.dp(this, 10);
        paste.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData d = cm == null ? null : cm.getPrimaryClip();
                if (d != null && d.getItemCount() > 0 && d.getItemAt(0).getText() != null) link.setText(d.getItemAt(0).getText().toString().trim());
            }
        });
        body.addView(paste, plp);

        TextView nl = Ui.mono(this, "NAME (OPTIONAL)", 11, Ui.DIM);
        nl.setLetterSpacing(0.12f);
        nl.setPadding(Ui.dp(this, 2), Ui.dp(this, 22), 0, Ui.dp(this, 8));
        body.addView(nl);
        name = field("My computer", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        body.addView(name);

        error = Ui.text(this, "", 14, Ui.RED);
        error.setPadding(Ui.dp(this, 2), Ui.dp(this, 12), 0, 0);
        body.addView(error);

        TextView save = Ui.button(this, "Add", true);
        LinearLayout.LayoutParams alp = Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0);
        alp.topMargin = Ui.dp(this, 14);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                add(link.getText().toString());
            }
        });
        body.addView(save, alp);

        setContentView(root);
        Ui.fitSystemBars(root);
    }

    private View step(String n, String text) {
        LinearLayout r = Ui.row(this);
        r.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        TextView num = Ui.mono(this, n, 13, Ui.BG);
        num.setGravity(android.view.Gravity.CENTER);
        num.setBackground(Ui.box(Ui.VIOLET, Ui.dp(this, 12)));
        LinearLayout.LayoutParams lp = Ui.lp(Ui.dp(this, 24), Ui.dp(this, 24), 0);
        lp.rightMargin = Ui.dp(this, 12);
        r.addView(num, lp);
        r.addView(Ui.text(this, text, 16, Ui.TEXT), Ui.lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        return r;
    }

    private EditText field(String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(Ui.DIM);
        e.setTextColor(Ui.TEXT);
        e.setTextSize(15);
        e.setTypeface(Ui.MONO);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setBackground(Ui.outline(Ui.PANEL, Ui.LINE, Ui.dp(this, 12), Ui.dp(this, 1)));
        e.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        return e;
    }

    private void add(String raw) {
        Store.Conn k = Store.parse(raw);
        if (k == null) {
            error.setText("That is not a Pi remote address. It looks like https://\u2026/?t=\u2026");
            return;
        }
        String n = name.getText().toString().trim();
        if (n.length() > 0) k.name = n;
        Store.Conn saved = Store.put(this, k);
        startActivity(new Intent(this, ChatActivity.class).putExtra("id", saved.id));
        finish();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == SCAN && res == RESULT_OK && data != null) add(data.getStringExtra("text"));
    }
}
