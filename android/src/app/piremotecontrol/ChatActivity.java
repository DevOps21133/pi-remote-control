package app.piremotecontrol;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** One Pi session: the live conversation, a text box, stop, and voice in and out. */
public class ChatActivity extends Activity {
    private static final String[] LANGS = {"", "en-US", "de-DE"};
    private static final String[] LANG_LABELS = {"auto", "EN", "DE"};

    private Store.Conn conn;
    private SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());

    private TextView status;
    private View dot;
    private ScrollView scroll;
    private LinearLayout log;
    private TextView heard;
    private EditText input;
    private TextView action;
    private android.widget.ImageView mic;
    private TextView emptyHint;
    private TextView speakPill, handsPill, langPill;

    private Thread streamThread;
    private volatile boolean started;
    private boolean online;
    private boolean busy;
    private int seen;
    private final Map<String, TextView> live = new HashMap<>();
    private final Map<String, StringBuilder> liveText = new HashMap<>();

    private boolean speak, hands;
    private int lang;
    private SpeechRecognizer recognizer;
    private boolean listening;
    private TextToSpeech tts;
    private boolean ttsReady;
    private final AtomicInteger speaking = new AtomicInteger();
    private final StringBuilder speakBuf = new StringBuilder();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        conn = Store.get(this, getIntent().getStringExtra("id"));
        if (conn == null) {
            finish();
            return;
        }
        prefs = getSharedPreferences("chat", MODE_PRIVATE);
        speak = prefs.getBoolean("speak", true);
        hands = prefs.getBoolean("hands", false);
        lang = Math.min(prefs.getInt("lang", 0), LANGS.length - 1);

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(header());

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        log = Ui.column(this);
        log.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 12));
        scroll.addView(log);
        root.addView(scroll, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        root.addView(footer());
        setContentView(root);
        Ui.fitSystemBars(root);
        applyToggles();

        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            public void onInit(int s) {
                ttsReady = s == TextToSpeech.SUCCESS;
                if (ttsReady) tts.setOnUtteranceProgressListener(ttsListener);
            }
        });
    }

    // ---------- layout ----------

    private View header() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.topBar(this, conn.name, true, null));
        LinearLayout line = Ui.row(this);
        line.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 16), Ui.dp(this, 10));
        dot = new View(this);
        dot.setBackground(Ui.box(Ui.DIM, Ui.dp(this, 5)));
        LinearLayout.LayoutParams dlp = Ui.lp(Ui.dp(this, 8), Ui.dp(this, 8), 0);
        dlp.rightMargin = Ui.dp(this, 10);
        line.addView(dot, dlp);
        status = Ui.mono(this, "connecting\u2026", 12, Ui.MUTED);
        status.setSingleLine(true);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        line.addView(status, Ui.lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        box.addView(line);
        View rule = new View(this);
        rule.setBackgroundColor(Ui.LINE);
        box.addView(rule, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 1), 0));
        return box;
    }

    private TextView pill(String label) {
        TextView t = Ui.mono(this, label, 12, Ui.MUTED);
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));
        LinearLayout.LayoutParams lp = Ui.lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0);
        lp.rightMargin = Ui.dp(this, 8);
        t.setLayoutParams(lp);
        return t;
    }

    private View footer() {
        LinearLayout box = Ui.column(this);
        box.setBackgroundColor(Ui.PANEL);
        View rule = new View(this);
        rule.setBackgroundColor(Ui.LINE);
        box.addView(rule, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 1), 0));

        LinearLayout pills = Ui.row(this);
        pills.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), 0);
        speakPill = pill("");
        speakPill.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                speak = !speak;
                if (!speak) stopSpeaking();
                saveToggles();
            }
        });
        handsPill = pill("");
        handsPill.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                hands = !hands;
                if (hands) speak = true;
                saveToggles();
                if (hands) maybeListenAgain();
            }
        });
        langPill = pill("");
        langPill.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                lang = (lang + 1) % LANGS.length;
                saveToggles();
            }
        });
        pills.addView(speakPill);
        pills.addView(handsPill);
        pills.addView(langPill);
        box.addView(pills);

        heard = Ui.text(this, "", 13, Ui.MUTED);
        heard.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), 0);
        heard.setVisibility(View.GONE);
        box.addView(heard);

        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.BOTTOM);
        row.setBaselineAligned(false);
        row.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));

        mic = new android.widget.ImageView(this);
        int mp = Ui.dp(this, 11);
        mic.setPadding(mp, mp, mp, mp);
        mic.setContentDescription("Speak");
        mic.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (listening) stopListening();
                else listen();
            }
        });
        row.addView(mic, Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48), 0));

        input = new EditText(this);
        input.setHint("Message Pi");
        input.setHintTextColor(Ui.DIM);
        input.setTextColor(Ui.TEXT);
        input.setTextSize(16);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMaxLines(5);
        input.setBackground(Ui.outline(Ui.BG, Ui.LINE, Ui.dp(this, 14), Ui.dp(this, 1)));
        input.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        LinearLayout.LayoutParams ilp = Ui.lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        ilp.leftMargin = Ui.dp(this, 8);
        ilp.rightMargin = Ui.dp(this, 8);
        row.addView(input, ilp);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable e) {
                updateAction();
            }
        });

        action = Ui.mono(this, "", 14, Ui.BG);
        action.setTypeface(Ui.MONO, Typeface.BOLD);
        action.setGravity(Gravity.CENTER);
        action.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (showStop()) abort();
                else send(input.getText().toString());
            }
        });
        row.addView(action, Ui.lp(Ui.dp(this, 68), Ui.dp(this, 48), 0));
        box.addView(row);
        return box;
    }

    private boolean showStop() {
        return busy && input.getText().toString().trim().isEmpty();
    }

    private void updateAction() {
        boolean stop = showStop();
        action.setText(stop ? "stop" : "send");
        action.setBackground(Ui.ripple(Ui.box(stop ? Ui.RED : Ui.VIOLET, Ui.dp(this, 14))));
        action.setAlpha(stop || !input.getText().toString().trim().isEmpty() ? 1f : 0.45f);
    }

    private void applyToggles() {
        style(speakPill, "read aloud", speak);
        style(handsPill, "hands-free", hands);
        style(langPill, "lang " + LANG_LABELS[lang], lang != 0);
        mic.setBackground(Ui.ripple(listening ? Ui.box(Ui.RED, Ui.dp(this, 24)) : Ui.outline(Ui.BG, Ui.VIOLET, Ui.dp(this, 24), Ui.dp(this, 1))));
        mic.setImageDrawable(new MicDrawable(listening ? Ui.BG : Ui.VIOLET));
        if (hands) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        updateAction();
    }

    private void style(TextView pill, String label, boolean on) {
        pill.setText(label);
        pill.setTextColor(on ? Ui.BG : Ui.MUTED);
        pill.setBackground(Ui.ripple(on ? Ui.box(Ui.GREEN, Ui.dp(this, 16)) : Ui.outline(Ui.PANEL, Ui.LINE, Ui.dp(this, 16), Ui.dp(this, 1))));
    }

    private void saveToggles() {
        prefs.edit().putBoolean("speak", speak).putBoolean("hands", hands).putInt("lang", lang).apply();
        applyToggles();
    }

    // ---------- conversation ----------

    private boolean atBottom() {
        return log.getHeight() - scroll.getScrollY() - scroll.getHeight() < Ui.dp(this, 120);
    }

    private void toBottom() {
        scroll.post(new Runnable() {
            public void run() {
                scroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    private TextView bubble(String kind) {
        if (emptyHint != null) {
            log.removeView(emptyHint);
            emptyHint = null;
        }
        final TextView t = new TextView(this);
        t.setTextIsSelectable(false);
        LinearLayout.LayoutParams lp = Ui.lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0);
        lp.topMargin = Ui.dp(this, 5);
        lp.bottomMargin = Ui.dp(this, 5);
        if ("user".equals(kind)) {
            t.setTextSize(16);
            t.setTextColor(Ui.TEXT);
            t.setBackground(Ui.box(Ui.USER_BG, Ui.dp(this, 16)));
            t.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
            lp.gravity = Gravity.END;
            lp.leftMargin = Ui.dp(this, 48);
        } else if ("assistant".equals(kind)) {
            t.setTextSize(16);
            t.setTextColor(Ui.TEXT);
            t.setLineSpacing(Ui.dp(this, 3), 1f);
            t.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
            t.setTextIsSelectable(true);
        } else if ("thinking".equals(kind)) {
            t.setTextSize(13);
            t.setTextColor(Ui.DIM);
            t.setTypeface(null, Typeface.ITALIC);
            t.setMaxLines(3);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(Ui.dp(this, 12), Ui.dp(this, 2), Ui.dp(this, 4), Ui.dp(this, 2));
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    t.setMaxLines(t.getMaxLines() == 3 ? Integer.MAX_VALUE : 3);
                }
            });
        } else if ("tool".equals(kind)) {
            t.setTextSize(12);
            t.setTypeface(Ui.MONO);
            t.setTextColor(Ui.MUTED);
            t.setMaxLines(3);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setBackground(Ui.box(Ui.TOOL_BG, Ui.dp(this, 8)));
            t.setPadding(Ui.dp(this, 10), Ui.dp(this, 7), Ui.dp(this, 10), Ui.dp(this, 7));
        } else {
            t.setTextSize(13);
            t.setTextColor(Ui.RED);
            t.setPadding(Ui.dp(this, 4), Ui.dp(this, 2), Ui.dp(this, 4), Ui.dp(this, 2));
        }
        log.addView(t, lp);
        return t;
    }

    private void setText(TextView t, String kind, String text) {
        if ("assistant".equals(kind)) t.setText(markdown(text));
        else if ("tool".equals(kind)) t.setText("\u25b8 " + text);
        else t.setText(text);
    }

    /** Small markdown subset: fenced code, inline code and bold. */
    private CharSequence markdown(String src) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        String[] lines = src.split("\n", -1);
        boolean code = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.trim().startsWith("```")) {
                code = !code;
                continue;
            }
            int start = out.length();
            if (code) {
                out.append(line);
                out.setSpan(new TypefaceSpan("monospace"), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new ForegroundColorSpan(Ui.GREEN), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else {
                inline(out, line);
            }
            if (i < lines.length - 1) out.append("\n");
        }
        return out;
    }

    private void inline(SpannableStringBuilder out, String line) {
        int i = 0;
        while (i < line.length()) {
            if (line.startsWith("**", i)) {
                int end = line.indexOf("**", i + 2);
                if (end > i) {
                    int s = out.length();
                    out.append(line, i + 2, end);
                    out.setSpan(new StyleSpan(Typeface.BOLD), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 2;
                    continue;
                }
            }
            if (line.charAt(i) == '`') {
                int end = line.indexOf('`', i + 1);
                if (end > i) {
                    int s = out.length();
                    out.append(line, i + 1, end);
                    out.setSpan(new TypefaceSpan("monospace"), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new ForegroundColorSpan(Ui.VIOLET), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 1;
                    continue;
                }
            }
            out.append(line.charAt(i));
            i++;
        }
    }

    private void addItem(JSONObject it) {
        int id = it.optInt("id");
        if (id <= seen) return;
        seen = id;
        String kind = it.optString("kind");
        String text = it.optString("text");
        boolean stick = atBottom();
        TextView t = live.remove(kind);
        liveText.remove(kind);
        if (t == null) t = bubble(kind);
        setText(t, kind, text);
        if (stick) toBottom();
    }

    private void onDelta(JSONObject d) {
        String kind = d.optString("kind");
        String text = d.optString("text");
        boolean stick = atBottom();
        TextView t = live.get(kind);
        if (t == null) {
            t = bubble(kind);
            live.put(kind, t);
            liveText.put(kind, new StringBuilder());
        }
        StringBuilder sb = liveText.get(kind);
        sb.append(text);
        setText(t, kind, sb.toString());
        if ("assistant".equals(kind)) {
            speakBuf.append(text);
            flushSpeech(false);
        }
        if (stick) toBottom();
    }

    private void setState(JSONObject s) {
        busy = s.optBoolean("busy");
        String model = MainActivity.shortModel(s.optString("model", ""));
        String thinking = s.optString("thinking", "");
        StringBuilder line = new StringBuilder(busy ? "working" : "ready");
        if (model.length() > 0) line.append("  \u00b7  ").append(model);
        if (thinking.length() > 0 && !"off".equals(thinking)) line.append("  \u00b7  thinking ").append(thinking);
        status.setText(line);
        dot.setBackground(Ui.box(busy ? Ui.YELLOW : Ui.GREEN, Ui.dp(this, 5)));
        updateAction();
        if (!busy) {
            flushSpeech(true);
            maybeListenAgain();
        }
    }

    private void handle(String event, JSONObject data) {
        if ("hello".equals(event)) {
            log.removeAllViews();
            emptyHint = null;
            live.clear();
            liveText.clear();
            seen = 0;
            JSONArray items = data.optJSONArray("items");
            if (items != null) for (int i = 0; i < items.length(); i++) addItem(items.optJSONObject(i));
            if (log.getChildCount() == 0) {
                emptyHint = Ui.text(this, "Connected. Say or type something.", 14, Ui.DIM);
                emptyHint.setPadding(Ui.dp(this, 4), Ui.dp(this, 10), 0, 0);
                log.addView(emptyHint);
            }
            JSONObject st = data.optJSONObject("state");
            if (st != null) setState(st);
            toBottom();
        } else if ("item".equals(event)) {
            addItem(data);
        } else if ("delta".equals(event)) {
            onDelta(data);
        } else if ("state".equals(event)) {
            setState(data);
        } else if ("stream_end".equals(event)) {
            live.clear();
            liveText.clear();
            flushSpeech(true);
        }
    }

    private void startStream() {
        started = true;
        streamThread = new Thread(new Runnable() {
            public void run() {
                while (started) {
                    Api.stream(conn, new Api.Events() {
                        public void onOpen() {
                            main.post(new Runnable() {
                                public void run() {
                                    online = true;
                                }
                            });
                        }

                        public void onEvent(final String event, final JSONObject data) {
                            main.post(new Runnable() {
                                public void run() {
                                    if (started) handle(event, data);
                                }
                            });
                        }

                        public void onClosed(final String reason) {
                            main.post(new Runnable() {
                                public void run() {
                                    if (!started) return;
                                    online = false;
                                    busy = false;
                                    status.setText(reason + "  \u00b7  retrying");
                                    dot.setBackground(Ui.box(Ui.DIM, Ui.dp(ChatActivity.this, 5)));
                                    updateAction();
                                }
                            });
                        }
                    });
                    try {
                        Thread.sleep(3000);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        });
        streamThread.start();
    }

    private void send(String raw) {
        final String text = raw.trim();
        if (text.isEmpty()) return;
        stopSpeaking();
        input.setText("");
        heard.setVisibility(View.GONE);
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                try {
                    err = Api.post(conn, "/api/prompt", new JSONObject().put("text", text));
                } catch (Exception e) {
                    err = "Could not send";
                }
                final String shown = err;
                main.post(new Runnable() {
                    public void run() {
                        if (shown == null) return;
                        TextView t = bubble("info");
                        t.setText(shown + " \u2014 your message was not delivered");
                        input.setText(text);
                        toBottom();
                    }
                });
            }
        }).start();
    }

    private void abort() {
        stopSpeaking();
        new Thread(new Runnable() {
            public void run() {
                Api.post(conn, "/api/abort", null);
            }
        }).start();
    }

    // ---------- voice out ----------

    private final UtteranceProgressListener ttsListener = new UtteranceProgressListener() {
        public void onStart(String id) {
        }

        public void onDone(String id) {
            if (speaking.decrementAndGet() <= 0) {
                speaking.set(0);
                main.post(new Runnable() {
                    public void run() {
                        maybeListenAgain();
                    }
                });
            }
        }

        public void onError(String id) {
            onDone(id);
        }
    };

    private void say(String text) {
        if (!speak || !ttsReady) return;
        String clean = text.replaceAll("(?s)```.*?```", " code block. ").replaceAll("[*_#`>|]", "").trim();
        if (clean.isEmpty()) return;
        if (lang != 0) tts.setLanguage(Locale.forLanguageTag(LANGS[lang]));
        speaking.incrementAndGet();
        tts.speak(clean, TextToSpeech.QUEUE_ADD, null, "pi" + System.nanoTime());
    }

    /** Speaks whole sentences as they arrive; with all=true also the unfinished rest. */
    private void flushSpeech(boolean all) {
        String s = speakBuf.toString();
        int cut = all ? s.length() : Math.max(Math.max(s.lastIndexOf(". "), s.lastIndexOf("\n")), Math.max(s.lastIndexOf("? "), s.lastIndexOf("! "))) + 1;
        // Never cut inside an open code fence: the block is replaced by two words once it is complete.
        if (!all && count(s.substring(0, Math.max(cut, 0)), "```") % 2 == 1) return;
        if (cut > 0) {
            say(s.substring(0, cut));
            speakBuf.delete(0, cut);
        }
    }

    private static int count(String s, String what) {
        int n = 0;
        for (int i = s.indexOf(what); i >= 0; i = s.indexOf(what, i + what.length())) n++;
        return n;
    }

    private void stopSpeaking() {
        speakBuf.setLength(0);
        speaking.set(0);
        if (ttsReady) tts.stop();
    }

    // ---------- voice in ----------

    private void listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            showHeard("This phone has no speech recognition service. Use the keyboard's microphone key.");
            return;
        }
        stopSpeaking();
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(recListener);
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        if (lang != 0) i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGS[lang]);
        listening = true;
        applyToggles();
        showHeard("Listening\u2026");
        recognizer.startListening(i);
    }

    private void stopListening() {
        if (recognizer != null) recognizer.stopListening();
    }

    private void showHeard(String s) {
        heard.setText(s);
        heard.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void maybeListenAgain() {
        if (!hands || !started || !online || busy || listening || speaking.get() > 0) return;
        main.postDelayed(new Runnable() {
            public void run() {
                if (hands && started && online && !busy && !listening && speaking.get() <= 0) listen();
            }
        }, 500);
    }

    private static String first(Bundle b) {
        ArrayList<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return l == null || l.isEmpty() ? "" : l.get(0);
    }

    private final RecognitionListener recListener = new RecognitionListener() {
        public void onReadyForSpeech(Bundle p) {
        }

        public void onBeginningOfSpeech() {
        }

        public void onRmsChanged(float v) {
        }

        public void onBufferReceived(byte[] b) {
        }

        public void onEndOfSpeech() {
        }

        public void onError(int code) {
            listening = false;
            applyToggles();
            boolean quiet = code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
            showHeard(quiet ? "" : code == SpeechRecognizer.ERROR_NETWORK || code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ? "Speech recognition needs a network connection" : "Could not hear that (" + code + ")");
            // In hands-free mode silence simply ends the round; tap the microphone to go on.
        }

        public void onResults(Bundle r) {
            listening = false;
            applyToggles();
            String text = first(r);
            showHeard("");
            if (!text.isEmpty()) send(text);
        }

        public void onPartialResults(Bundle r) {
            String text = first(r);
            if (!text.isEmpty()) showHeard(text);
        }

        public void onEvent(int t, Bundle p) {
        }
    };

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code == 2 && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) listen();
        else if (code == 2) showHeard("Microphone permission is needed for voice");
    }

    // ---------- lifecycle ----------

    @Override
    protected void onStart() {
        super.onStart();
        if (conn != null) startStream();
    }

    @Override
    protected void onStop() {
        super.onStop();
        started = false;
        if (streamThread != null) streamThread.interrupt();
        stopSpeaking();
        if (recognizer != null) recognizer.cancel();
        listening = false;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (recognizer != null) recognizer.destroy();
        if (tts != null) tts.shutdown();
    }
}
