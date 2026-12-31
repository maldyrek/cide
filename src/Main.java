package com.cide.editor;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

public class Main extends Activity {
  static final int PURPLE = 0xff3b0a6e, PALE = 0xffe6d8a8, DARK = 0xff22083f, PAPER = 0xfff6ecc8;
  TextView status;
  static final int[] COL = {
    0xffd11a6b,
    0xff0077b6,
    0xffc2410c,
    0xff15803d,
    0xffa21caf,
    0xffb45309,
    0xff0f766e,
    0xff1d4ed8,
    0xffbe123c,
    0xff4d7c0f,
    0xff7e22ce,
    0xff0369a1
  };
  WebView engine;
  EditText code, file, stdin;
  TextView out;
  LinearLayout chips;
  boolean ready, busy;
  int ver;
  final ArrayList<String> funcs = new ArrayList<String>();
  final Set<Integer> bad = new HashSet<Integer>();
  final Handler h = new Handler();
  String pending = "", problems = "";
  final Runnable lint =
      new Runnable() {
        public void run() {
          send("lint", null);
        }
      };
  final Runnable complete =
      new Runnable() {
        public void run() {
          send("complete", null);
        }
      };

  int dp(int v) {
    return (int) (v * getResources().getDisplayMetrics().density);
  }

  GradientDrawable rect(int c) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(c);
    return g;
  }

  android.graphics.drawable.Drawable bevel(int c, boolean down) {
    android.graphics.drawable.LayerDrawable l =
        new android.graphics.drawable.LayerDrawable(
            new android.graphics.drawable.Drawable[] {
              rect(down ? 0xff12021f : 0xfffffbe8), rect(down ? 0xfffffbe8 : 0xff12021f), rect(c)
            });
    int d = dp(3);
    l.setLayerInset(1, d, d, 0, 0);
    l.setLayerInset(2, d, d, d, d);
    return l;
  }

  android.graphics.drawable.Drawable box(int c) {
    android.graphics.drawable.StateListDrawable s =
        new android.graphics.drawable.StateListDrawable();
    s.addState(new int[] {android.R.attr.state_pressed}, bevel(c, true));
    s.addState(new int[] {}, bevel(c, false));
    return s;
  }

  void framed(LinearLayout root, View v, int bg, float weight) {
    FrameLayout f = new FrameLayout(this);
    GradientDrawable g = rect(bg);
    g.setStroke(dp(3), PURPLE);
    f.setBackground(g);
    f.setPadding(dp(5), dp(5), dp(5), dp(5));
    f.addView(v);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, weight);
    p.setMargins(dp(5), dp(4), dp(5), dp(4));
    root.addView(f, p);
  }

  void status() {
    if (status == null || file == null) return;
    String t = code.getText().toString();
    int at = Math.max(0, code.getSelectionStart());
    String[] l = t.substring(0, at).split("\n", -1);
    status.setText(
        " Ln "
            + l.length
            + ", Col "
            + (l[l.length - 1].length() + 1)
            + "  │  "
            + (file.getText().toString().toLowerCase().endsWith(".c") ? "C99" : "C++20")
            + " / Clang");
  }

  TextView text(String s, int color, int size) {
    TextView t = new TextView(this);
    t.setTypeface(Typeface.MONOSPACE);
    t.setText(s);
    t.setTextColor(color);
    t.setTextSize(size);
    return t;
  }

  void chip(LinearLayout row, String s, int bg, int fg, View.OnClickListener c) {
    TextView t = text(s, fg, 14);
    t.setBackground(box(bg));
    t.setPadding(dp(14), dp(8), dp(14), dp(8));
    t.setOnClickListener(c);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
    p.setMargins(dp(4), dp(4), dp(4), dp(4));
    row.addView(t, p);
  }

  LinearLayout row(LinearLayout root) {
    HorizontalScrollView s = new HorizontalScrollView(this);
    LinearLayout r = new LinearLayout(this);
    s.addView(r);
    s.setBackgroundColor(PALE);
    root.addView(s);
    return r;
  }

  protected void onCreate(Bundle b) {
    super.onCreate(b);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(1);
    root.setBackgroundColor(PALE);
    LinearLayout head = new LinearLayout(this);
    head.setBackgroundColor(PURPLE);
    head.setPadding(dp(10), dp(8), dp(10), dp(8));
    head.setGravity(Gravity.CENTER_VERTICAL);
    ImageView icon = new ImageView(this);
    icon.setImageResource(getApplicationInfo().icon);
    head.addView(icon, dp(36), dp(36));
    TextView title = text("  C/C++ cIDE Editor", Color.WHITE, 19);
    title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
    head.addView(title);
    head.addView(new View(this), 0, 1);
    ((LinearLayout.LayoutParams) head.getChildAt(2).getLayoutParams()).weight = 1;
    icon(head, "📂", "Load");
    icon(head, "💡", "Suggest");
    TextView burger = text("☰  ", Color.WHITE, 24);
    burger.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            drawer();
          }
        });
    head.addView(burger, 0);
    title.setTextSize(15);
    root.addView(head);
    file = new EditText(this);
    file.setText("main.cpp");
    file.setSingleLine();
    file.setTextSize(14);
    root.addView(file);
    code =
        new EditText(this) {
          Paint p = new Paint(1);

          protected void onSelectionChanged(int a, int b) {
            super.onSelectionChanged(a, b);
            status();
          }

          protected void onDraw(Canvas c) {
            super.onDraw(c);
            Layout l = getLayout();
            if (l == null || !on("lines")) return;
            p.setTextSize(getTextSize() * 0.8f);
            p.setTypeface(Typeface.MONOSPACE);
            for (int i = 0; i < l.getLineCount(); i++) {
              p.setColor(bad.contains(i + 1) ? Color.RED : 0xff9a86c4);
              c.drawText(
                  (bad.contains(i + 1) ? "●" : "") + (i + 1),
                  getScrollX() + dp(2),
                  l.getLineBaseline(i) + getTotalPaddingTop(),
                  p);
            }
          }
        };
    code.setTypeface(Typeface.MONOSPACE);
    code.setTextSize(14);
    code.setTextColor(DARK);
    code.setGravity(Gravity.TOP);
    code.setBackgroundColor(PAPER);
    code.setPadding(dp(38), dp(6), dp(6), dp(6));
    code.setHorizontallyScrolling(true);
    code.setInputType(
        InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
    framed(root, code, PAPER, 3);
    codeBox = (View) code.getParent();
    chips = row(root);
    stdin = new EditText(this);
    stdin.setHint("Program input (stdin)");
    stdin.setTextSize(13);
    root.addView(stdin);
    ScrollView sv = new ScrollView(this);
    sv.setBackgroundColor(DARK);
    out = text("Loading compiler…", PALE, 13);
    out.setTypeface(Typeface.MONOSPACE);
    out.setPadding(dp(8), dp(8), dp(8), dp(8));
    out.setTextIsSelectable(true);
    sv.addView(out);
    framed(root, sv, DARK, 1.2f);
    status = text("", PAPER, 12);
    status.setBackground(bevel(0xff5b21b6, true));
    status.setPadding(dp(6), dp(5), dp(6), dp(5));
    root.addView(status);
    LinearLayout keys = row(root);
    for (final String k :
        new String[] {"Tab", "{", "}", "(", ")", ";", "#", "<", ">", "\"", "=", "&", "*", "[", "]"})
      chip(
          keys,
          k,
          PAPER,
          PURPLE,
          new View.OnClickListener() {
            public void onClick(View v) {
              int at = Math.max(0, code.getSelectionStart()),
                  to = Math.max(at, code.getSelectionEnd());
              code.getText().replace(at, to, k.equals("Tab") ? "    " : k);
            }
          });
    TextView foot = text("© 2026 MacroMag OS Developers Version: 1.7v", Color.WHITE, 11);
    foot.setGravity(Gravity.CENTER);
    foot.setBackgroundColor(PURPLE);
    foot.setPadding(0, dp(4), 0, dp(4));
    root.addView(foot);
    engine = new WebView(this);
    engine.getSettings().setJavaScriptEnabled(true);
    engine.addJavascriptInterface(this, "N");
    engine.setVisibility(View.INVISIBLE);
    root.addView(engine, 1, 1);
    FrameLayout f = new FrameLayout(this);
    f.setFitsSystemWindows(true);
    f.setBackgroundColor(PURPLE);
    f.addView(root);
    setContentView(f);
    frame = f;
    TextView fab = text("▶", DARK, 26);
    fab.setGravity(Gravity.CENTER);
    GradientDrawable o = rect(0xfff2c230);
    o.setShape(GradientDrawable.OVAL);
    o.setStroke(dp(3), PURPLE);
    fab.setBackground(o);
    fab.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            action("▶ Run");
          }
        });
    FrameLayout.LayoutParams fp =
        new FrameLayout.LayoutParams(dp(58), dp(58), Gravity.BOTTOM | Gravity.RIGHT);
    fp.setMargins(0, 0, dp(16), dp(110));
    f.addView(fab, fp);
    backHook();
    code.addTextChangedListener(
        new TextWatcher() {
          String typed = "";

          public void beforeTextChanged(CharSequence s, int a, int c, int d) {}

          public void onTextChanged(CharSequence s, int start, int before, int count) {
            typed = count == 1 ? s.subSequence(start, start + 1).toString() : "";
          }

          public void afterTextChanged(Editable e) {
            int at = code.getSelectionStart();
            ver++;
            bad.clear();
            chips.removeAllViews();
            if (on("indent") && typed.equals("\n") && at > 1) {
              typed = "";
              String t = e.toString();
              int ls = t.lastIndexOf('\n', at - 2) + 1;
              String prev = t.substring(ls, at - 1),
                  ind =
                      prev.substring(0, prev.length() - prev.replaceAll("^\\s+", "").length())
                          + (prev.trim().endsWith("{") ? "    " : "");
              if (ind.length() > 0) {
                e.insert(at, ind);
                return;
              }
            }
            paint(e);
            h.removeCallbacks(lint);
            if (on("live")) h.postDelayed(lint, 1200);
            h.removeCallbacks(complete);
            if (on("auto") && typed.matches("[\\w.>:]")) h.postDelayed(complete, 500);
          }
        });
    file.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int a, int c, int d) {}

          public void onTextChanged(CharSequence s, int a, int b, int c) {}

          public void afterTextChanged(Editable e) {
            status();
          }
        });
    engine.setWebViewClient(
        new WebViewClient() {
          public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            if (!"app.local".equals(r.getUrl().getHost())) return null;
            String p = r.getUrl().getPath().substring(1);
            String m =
                p.endsWith(".js")
                    ? "text/javascript"
                    : p.endsWith(".wasm")
                        ? "application/wasm"
                        : p.endsWith(".html") ? "text/html" : "application/octet-stream";
            try {
              return new WebResourceResponse(m, "UTF-8", getAssets().open(p));
            } catch (IOException e) {
              return new WebResourceResponse("text/plain", "UTF-8", null);
            }
          }
        });
    engine.loadUrl("https://app.local/engine.html");
    code.setText(
        getPreferences(0)
            .getString(
                "code",
                "#include <iostream>\n\n"
                    + "int main() {\n"
                    + "    std::cout << \"Hello\" << std::endl;\n"
                    + "    return 0;\n"
                    + "}\n"));
    file.setText(getPreferences(0).getString("name", "main.cpp"));
    apply();
  }

  protected void onPause() {
    super.onPause();
    getPreferences(0)
        .edit()
        .putString("code", code.getText().toString())
        .putString("name", file.getText().toString())
        .apply();
  }

  void color(Editable e, int a, int b, int c) {
    if (theme() == 2) c = (((c & 0xfefefe) >> 1) + 0x7f7f7f) | 0xff000000;
    e.setSpan(new ForegroundColorSpan(c), a, b, 33);
  }

  void paint(Editable e) {
    for (Object s : e.getSpans(0, e.length(), CharacterStyle.class))
      if (s instanceof ForegroundColorSpan || s instanceof BackgroundColorSpan) e.removeSpan(s);
    Matcher m =
        Pattern.compile(
                "(//.*|/\\*[\\s\\S]*?\\*/)|(\"(?:\\\\.|[^\"\\\\\n"
                    + "])*\"|'(?:\\\\.|[^'\\\\\n"
                    + "])*')|\\b(int|float|double|char|void|bool|long|auto|const|static|class|struct|public|private|return|if|else|for|while|do|switch|case|break|continue|new|delete|using|namespace|template|sizeof)\\b|\\b([A-Za-z_]\\w*)(?=\\s*\\()|(#\\w+)")
            .matcher(e);
    while (m.find()) {
      int c;
      if (m.group(1) != null) c = 0xff8a8a99;
      else if (m.group(2) != null) c = 0xff047857;
      else if (m.group(4) != null) {
        int i = funcs.indexOf(m.group(4));
        if (i < 0) {
          funcs.add(m.group(4));
          i = funcs.size() - 1;
        }
        c = COL[i % COL.length];
      } else c = PURPLE;
      color(e, m.start(), m.end(), c);
    }
  }

  String prefix() {
    Matcher m =
        Pattern.compile("\\w*$")
            .matcher(code.getText().subSequence(0, Math.max(0, code.getSelectionStart())));
    return m.find() ? m.group() : "";
  }

  void send(String type, String in) {
    if (!ready) return;
    try {
      String t = code.getText().toString();
      int at = Math.max(0, code.getSelectionStart()), ls = t.lastIndexOf('\n', at - 1) + 1;
      if (at == 0) ls = 0;
      String pre = prefix();
      JSONObject j =
          new JSONObject()
              .put("type", type)
              .put("src", t)
              .put("name", file.getText().toString())
              .put("v", ver)
              .put("stdin", in == null ? "" : in)
              .put("prefix", pre)
              .put("limit", getPreferences(0).getInt("limit", 10))
              .put("line", t.substring(0, ls).split("\n", -1).length)
              .put("col", t.substring(ls, at - pre.length()).getBytes("UTF-8").length + 1);
      engine.evaluateJavascript("req(" + j + ")", null);
    } catch (Exception x) {
      out.setText(x.toString());
    }
  }

  @JavascriptInterface
  public void ready() {
    h.post(
        new Runnable() {
          public void run() {
            ready = true;
            out.setText("Compiler ready.");
            send("lint", null);
          }
        });
  }

  @JavascriptInterface
  public void out(final String s) {
    h.post(
        new Runnable() {
          public void run() {
            out.setText(s);
          }
        });
  }

  @JavascriptInterface
  public void lint(final int v, final String json) {
    h.post(
        new Runnable() {
          public void run() {
            if (v != ver) return;
            try {
              JSONArray a = new JSONArray(json);
              Editable e = code.getText();
              String[] lines = e.toString().split("\n", -1);
              StringBuilder msg = new StringBuilder();
              bad.clear();
              for (int i = 0; i < a.length(); i++) {
                JSONArray d = a.getJSONArray(i);
                int ln = d.getInt(0), pos = 0;
                for (int k = 0; k < ln - 1 && k < lines.length; k++) pos += lines[k].length() + 1;
                int st = Math.min(e.length(), pos + d.getInt(1) - 1),
                    en = Math.min(e.length(), st + 1);
                boolean err = d.getString(2).equals("error");
                if (!err && !on("warn")) continue;
                if (err) bad.add(ln);
                e.setSpan(new BackgroundColorSpan(err ? 0x66ff0000 : 0x66ffaa00), st, en, 33);
                msg.append("Line ")
                    .append(ln)
                    .append(": ")
                    .append(d.getString(2))
                    .append(": ")
                    .append(d.getString(3))
                    .append('\n');
              }
              if (msg.length() > 0) out.setText(msg);
              else if (problems.length() > 0) out.setText("No problems.");
              problems = msg.toString();
              code.invalidate();
            } catch (JSONException x) {
            }
          }
        });
  }

  @JavascriptInterface
  public void hints(final int v, final String json) {
    h.post(
        new Runnable() {
          public void run() {
            if (v != ver) return;
            try {
              JSONArray a = new JSONArray(json);
              chips.removeAllViews();
              for (int i = 0; i < a.length(); i++) {
                final String n = a.getJSONArray(i).getString(0);
                chip(
                    chips,
                    a.getJSONArray(i).getString(1),
                    Color.WHITE,
                    DARK,
                    new View.OnClickListener() {
                      public void onClick(View x) {
                        int at = code.getSelectionStart();
                        code.getText().replace(at - prefix().length(), at, n);
                        chips.removeAllViews();
                      }
                    });
              }
            } catch (JSONException x) {
            }
          }
        });
  }

  void action(String n) {
    if (n.startsWith("▶")) {
      out.setText(ready ? "Compiling…" : "Compiler is still loading, try again shortly.");
      send("run", stdin.getText().toString());
    } else if (n.equals("Stop")) engine.evaluateJavascript("stop()", null);
    else if (n.equals("Suggest")) send("complete", null);
    else if (n.equals("New"))
      new AlertDialog.Builder(this)
          .setMessage("Start a new file?")
          .setNegativeButton("Cancel", null)
          .setPositiveButton(
              "New",
              new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                  file.setText("main.cpp");
                  code.setText("int main() {\n    return 0;\n}\n");
                }
              })
          .show();
    else if (n.equals("Load")) pick(Intent.ACTION_OPEN_DOCUMENT, 2, null);
    else if (n.equals("Save")) {
      String name = file.getText().toString().trim();
      if (!name.matches("(?i).*\\.(c|cpp|h|ino)")) name += ".c";
      pending = code.getText().toString();
      pick(Intent.ACTION_CREATE_DOCUMENT, 1, name);
    } else if (n.equals("Share"))
      startActivity(
          Intent.createChooser(
              new Intent(Intent.ACTION_SEND)
                  .setType("text/plain")
                  .putExtra(Intent.EXTRA_TEXT, code.getText().toString()),
              "Share code"));
    else if (n.equals("Clear console")) out.setText("");
    else if (n.equals("Go to line")) {
      final EditText q = new EditText(this);
      q.setInputType(InputType.TYPE_CLASS_NUMBER);
      new AlertDialog.Builder(this)
          .setTitle(n)
          .setView(q)
          .setPositiveButton(
              "Go",
              new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                  try {
                    int ln = Integer.parseInt(q.getText().toString()), pos = 0;
                    String[] l = code.getText().toString().split("\n", -1);
                    for (int i = 0; i < ln - 1 && i < l.length - 1; i++) pos += l[i].length() + 1;
                    code.requestFocus();
                    code.setSelection(pos);
                  } catch (NumberFormatException x) {
                  }
                }
              })
          .show();
    } else if (n.equals("Settings")) settings();
    else if (n.equals("Privacy policy"))
      info(
          n,
          "cIDE has no internet permission and collects no data. Your code stays on this device"
              + " unless you save or share it yourself.");
    else if (n.equals("Learn C")) learn();
    else if (n.equals("Full Console")) full(true);
    else if (n.startsWith("Export")) export();
    else if (n.startsWith("C Headers")) headers();
    else if (n.equals("Samples"))
      try {
        final JSONObject all = new JSONObject(read(getAssets().open("samples.json")));
        final String[] cats = keys(all);
        new AlertDialog.Builder(this)
            .setTitle("Samples")
            .setItems(
                cats,
                new DialogInterface.OnClickListener() {
                  public void onClick(DialogInterface d, int w) {
                    final JSONObject g = all.optJSONObject(cats[w]);
                    final String[] names = keys(g);
                    new AlertDialog.Builder(Main.this)
                        .setTitle(cats[w] + " (replaces editor text)")
                        .setItems(
                            names,
                            new DialogInterface.OnClickListener() {
                              public void onClick(DialogInterface d2, int i) {
                                JSONArray x = g.optJSONArray(names[i]);
                                file.setText(x.optString(0));
                                code.setText(x.optString(1));
                              }
                            })
                        .show();
                  }
                })
            .show();
      } catch (Exception x) {
        out.setText(x.toString());
      }
  }

  String read(InputStream in) throws IOException {
    ByteArrayOutputStream o = new ByteArrayOutputStream();
    byte[] b = new byte[8192];
    int n;
    while ((n = in.read(b)) > 0) {
      o.write(b, 0, n);
      if (o.size() > 1000000) throw new IOException("File too large");
    }
    in.close();
    return o.toString("UTF-8");
  }

  void pick(String a, int c, String name) {
    Intent i = new Intent(a);
    i.addCategory(Intent.CATEGORY_OPENABLE);
    i.setType(c == 1 ? "application/octet-stream" : "*/*");
    if (name != null) i.putExtra(Intent.EXTRA_TITLE, name);
    startActivityForResult(i, c);
  }

  protected void onActivityResult(int c, int res, Intent d) {
    if (res != RESULT_OK || d == null) return;
    try {
      if (c == 1) {
        OutputStream o = getContentResolver().openOutputStream(d.getData(), "wt");
        o.write(pending.getBytes("UTF-8"));
        o.close();
        out.setText("Saved.");
      } else {
        String t = read(getContentResolver().openInputStream(d.getData()));
        android.database.Cursor q =
            getContentResolver()
                .query(d.getData(), new String[] {"_display_name"}, null, null, null);
        if (q != null) {
          if (q.moveToFirst()) file.setText(q.getString(0));
          q.close();
        }
        code.setText(t);
      }
    } catch (Exception x) {
      out.setText("File error: " + x.getMessage());
    }
  }

  FrameLayout frame;
  View codeBox, panel;

  int theme() {
    return getPreferences(0).getInt("theme", 0);
  }

  boolean on(String k) {
    return getPreferences(0).getBoolean(k, true);
  }

  void icon(LinearLayout r, String glyph, final String n) {
    TextView t = text(glyph + "  ", Color.WHITE, 20);
    t.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            action(n);
          }
        });
    r.addView(t);
  }

  void apply() {
    int bg = new int[] {PAPER, Color.WHITE, 0xff1b1030}[theme()];
    code.setBackgroundColor(bg);
    code.setTextColor(theme() == 2 ? PALE : DARK);
    GradientDrawable g = rect(bg);
    g.setStroke(dp(3), PURPLE);
    codeBox.setBackground(g);
    code.setTextSize(getPreferences(0).getInt("font", 14));
    code.setPadding(dp(on("lines") ? 38 : 6), dp(6), dp(6), dp(6));
    paint(code.getText());
    if (on("awake")) getWindow().addFlags(128);
    else getWindow().clearFlags(128);
  }

  void close() {
    if (panel != null) frame.removeView(panel);
    panel = null;
  }

  void back() {
    if (panel != null) close();
    else if (isFull) full(false);
    else finish();
  }

  public void onBackPressed() {
    back();
  }

  void backHook() {
    if (Build.VERSION.SDK_INT < 33) return;
    try {
      Class<?> c = Class.forName("android.window.OnBackInvokedCallback");
      Object cb =
          java.lang.reflect.Proxy.newProxyInstance(
              c.getClassLoader(),
              new Class[] {c},
              new java.lang.reflect.InvocationHandler() {
                public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                  if (m.getName().equals("onBackInvoked")) back();
                  if (m.getName().equals("hashCode")) return 1;
                  if (m.getName().equals("equals")) return p == a[0];
                  return null;
                }
              });
      Object d = Activity.class.getMethod("getOnBackInvokedDispatcher").invoke(this);
      Class.forName("android.window.OnBackInvokedDispatcher")
          .getMethod("registerOnBackInvokedCallback", int.class, c)
          .invoke(d, 0, cb);
    } catch (Exception x) {
    }
  }

  TextView line(LinearLayout box, String s, int color, int size, View.OnClickListener c) {
    TextView t = text(s, color, size);
    t.setPadding(dp(18), dp(12), dp(18), dp(12));
    if (c != null) t.setOnClickListener(c);
    box.addView(t, -1, -2);
    return t;
  }

  LinearLayout sheet(int width) {
    close();
    FrameLayout shade = new FrameLayout(this);
    shade.setBackgroundColor(0x99000000);
    shade.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            close();
          }
        });
    ScrollView sv = new ScrollView(this);
    sv.setFillViewport(true);
    sv.setClickable(true);
    sv.setBackgroundColor(DARK);
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(1);
    sv.addView(l);
    shade.addView(sv, new FrameLayout.LayoutParams(width, -1));
    frame.addView(shade);
    panel = shade;
    return l;
  }

  void drawer() {
    LinearLayout l = sheet(dp(280));
    String t = code.getText().toString();
    int at = Math.max(0, code.getSelectionStart());
    String[] u = t.substring(0, at).split("\n", -1);
    line(
            l,
            file.getText()
                + "\n\nLine: "
                + u.length
                + "/"
                + t.split("\n", -1).length
                + "\nLine offset: "
                + u[u.length - 1].length(),
            Color.WHITE,
            16,
            null)
        .setBackgroundColor(PURPLE);
    String[][] menu = {
      {"File", "New", "Load", "Save", "Share", "Export / Copy Snippet"},
      {"Run", "▶ Run", "Stop", "Full Console", "Clear console"},
      {"Code", "Suggest", "Go to line", "Samples", "C Headers Reference"},
      {"Learn", "Learn C"},
      {"App", "Settings", "Privacy policy"}
    };
    for (String[] sec : menu) {
      line(l, "── " + sec[0] + " ──", 0xffc9a7ff, 13, null);
      for (int i = 1; i < sec.length; i++) {
        final String n = sec[i];
        line(
            l,
            "   " + n,
            PAPER,
            17,
            new View.OnClickListener() {
              public void onClick(View v) {
                close();
                action(n);
              }
            });
      }
    }
  }

  void info(String title, String body) {
    new AlertDialog.Builder(this)
        .setTitle(title)
        .setMessage(body)
        .setPositiveButton("OK", null)
        .show();
  }

  void settings() {
    LinearLayout l = sheet(-1);
    line(
            l,
            "←  Settings",
            Color.WHITE,
            22,
            new View.OnClickListener() {
              public void onClick(View v) {
                close();
              }
            })
        .setBackgroundColor(PURPLE);
    for (final String n :
        new String[] {
          "✎  Editor", "◐  Appearance", "⚙  System", "!  Code analysis", "ⓘ  About & Legal"
        })
      line(
          l,
          n,
          PAPER,
          19,
          new View.OnClickListener() {
            public void onClick(View v) {
              final SharedPreferences p = getPreferences(0);
              if (n.endsWith("Editor"))
                choose(
                    new String[] {
                      "Font size: " + p.getInt("font", 14),
                      flag("Auto indent", "indent"),
                      flag("Auto suggestions", "auto"),
                      flag("Line numbers", "lines")
                    },
                    new String[] {"font", "indent", "auto", "lines"});
              else if (n.endsWith("Appearance"))
                choose(
                    new String[] {
                      "Theme: " + new String[] {"Yellowed paper", "White", "Night"}[theme()]
                    },
                    new String[] {"theme"});
              else if (n.endsWith("System"))
                choose(
                    new String[] {
                      flag("Keep screen on", "awake"),
                      "Run time limit: " + p.getInt("limit", 10) + " s"
                    },
                    new String[] {"awake", "limit"});
              else if (n.endsWith("analysis"))
                choose(
                    new String[] {flag("Live error check", "live"), flag("Show warnings", "warn")},
                    new String[] {"live", "warn"});
              else
                info(
                    "About & Legal",
                    "C/C++ cIDE Editor 1.7v\n"
                        + "© 2026 MacroMag OS Developers\n\n"
                        + "Compiler: LLVM/Clang (Apache 2.0 with LLVM exceptions), via YoWASP\n"
                        + "browser_wasi_shim (MIT or Apache 2.0)\n"
                        + "Tux: Larry Ewing, lewing@isc.tamu.edu, and The GIMP");
            }
          });
  }

  String flag(String label, String k) {
    return (on(k) ? "☑ " : "☐ ") + label;
  }

  void choose(String[] labels, final String[] keys) {
    new AlertDialog.Builder(this)
        .setItems(
            labels,
            new DialogInterface.OnClickListener() {
              public void onClick(DialogInterface d, int w) {
                SharedPreferences p = getPreferences(0);
                SharedPreferences.Editor e = p.edit();
                String k = keys[w];
                if (k.equals("font")) e.putInt(k, p.getInt(k, 14) >= 22 ? 12 : p.getInt(k, 14) + 2);
                else if (k.equals("limit"))
                  e.putInt(k, p.getInt(k, 10) >= 30 ? 5 : p.getInt(k, 10) + 5);
                else if (k.equals("theme")) e.putInt(k, (theme() + 1) % 3);
                else e.putBoolean(k, !on(k));
                e.apply();
                apply();
              }
            })
        .show();
  }

  boolean isFull;

  String[] keys(JSONObject o) {
    ArrayList<String> k = new ArrayList<String>();
    for (Iterator<String> i = o.keys(); i.hasNext(); ) k.add(i.next());
    return k.toArray(new String[0]);
  }

  void full(boolean f) {
    isFull = f;
    ViewGroup root = (ViewGroup) frame.getChildAt(0);
    View console = (View) out.getParent().getParent();
    for (int i = 1; i < root.getChildCount() - 1; i++) {
      View v = root.getChildAt(i);
      if (v != console && v != engine && v != status) v.setVisibility(f ? View.GONE : View.VISIBLE);
    }
    if (f) {
      Toast.makeText(this, "Back closes the full console", 0).show();
      ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
          .hideSoftInputFromWindow(code.getWindowToken(), 0);
    }
  }

  void export() {
    int a = code.getSelectionStart(), b = code.getSelectionEnd();
    final String t =
        a != b
            ? code.getText().subSequence(Math.min(a, b), Math.max(a, b)).toString()
            : code.getText().toString();
    final String lang = file.getText().toString().endsWith(".c") ? "c" : "cpp";
    new AlertDialog.Builder(this)
        .setTitle("Export / Copy Snippet")
        .setItems(
            new String[] {
              "Copy plain code",
              "Copy for forum [code]",
              "Copy as Markdown",
              "Share (Pastebin app and others)"
            },
            new DialogInterface.OnClickListener() {
              public void onClick(DialogInterface d, int w) {
                String x =
                    w == 1
                        ? "[code=" + lang + "]\n" + t + "\n[/code]"
                        : w == 2 ? "```" + lang + "\n" + t + "\n```" : t;
                if (w == 3)
                  startActivity(
                      Intent.createChooser(
                          new Intent(Intent.ACTION_SEND)
                              .setType("text/plain")
                              .putExtra(Intent.EXTRA_TEXT, x),
                          "Share code"));
                else {
                  ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                      .setPrimaryClip(ClipData.newPlainText("code", x));
                  out.setText("Copied to clipboard.");
                }
              }
            })
        .show();
  }

  void headers() {
    final String[][] H = {
      {
        "stdio.h",
        "printf: formatted output\n"
            + "scanf: formatted input\n"
            + "fgets: read a line safely\n"
            + "puts: print a line\n"
            + "fopen / fclose: open and close files\n"
            + "fprintf / fscanf: formatted file I/O"
      },
      {
        "stdlib.h",
        "malloc / calloc / realloc / free: heap memory\n"
            + "atoi / strtol: text to number\n"
            + "rand / srand: pseudo-random numbers\n"
            + "qsort / bsearch: sort and search\n"
            + "exit: end the program"
      },
      {
        "string.h",
        "strlen: length\n"
            + "strcpy / strncpy: copy\n"
            + "strcat: join\n"
            + "strcmp: compare\n"
            + "strchr / strstr: find\n"
            + "memcpy / memset: copy or fill memory"
      },
      {
        "math.h",
        "sqrt: square root\n"
            + "pow: power\n"
            + "fabs: absolute value\n"
            + "sin / cos / tan: trigonometry (radians)\n"
            + "floor / ceil / round: rounding\n"
            + "log / exp: logarithm and exponent"
      },
      {"stdbool.h", "Has no functions. It defines bool, true and false for C99."}
    };
    String[] names = new String[H.length];
    for (int i = 0; i < H.length; i++) names[i] = H[i][0];
    new AlertDialog.Builder(this)
        .setTitle("C Headers Reference")
        .setItems(
            names,
            new DialogInterface.OnClickListener() {
              public void onClick(DialogInterface d, int w) {
                info(H[w][0], H[w][1]);
              }
            })
        .show();
  }

  void learn() {
    new AlertDialog.Builder(this)
        .setTitle("Language / Język")
        .setItems(
            new String[] {"English", "Polski"},
            new DialogInterface.OnClickListener() {
              public void onClick(DialogInterface d, int w) {
                chapters(w);
              }
            })
        .show();
  }

  String[] lessons;

  boolean done(int i) {
    return getPreferences(0).getBoolean("done_" + lessons[i].split("§")[0], false);
  }

  void chapters(final int lang) {
    try {
      lessons = read(getAssets().open("learn.txt")).trim().split("\n");
    } catch (IOException x) {
      out.setText(x.toString());
      return;
    }
    String[] names =
        (lang == 0
                ? "Basics and variables;Operators, conditions, loops;Functions, arrays,"
                      + " strings;Pointers, structures, memory;Files, preprocessor, tools"
                : "Podstawy i zmienne;Operatory, warunki, pętle;Funkcje, tablice, napisy;Wskaźniki,"
                      + " struktury, pamięć;Pliki, preprocesor, narzędzia")
            .split(";");
    String[] items = new String[6];
    int all = 0;
    for (int c = 0; c < 5; c++) {
      int n = 0, d = 0;
      for (int i = 0; i < lessons.length; i++)
        if (lessons[i].endsWith("§" + c)) {
          n++;
          if (done(i)) d++;
        }
      all += d;
      items[c + 1] = names[c] + "  (" + d + "/" + n + ")";
    }
    items[0] =
        (lang == 0 ? "🔍 Search all lessons" : "🔍 Szukaj we wszystkich")
            + "  (✓ "
            + all
            + "/"
            + lessons.length
            + ")";
    new AlertDialog.Builder(this)
        .setTitle(lang == 0 ? "Learn C" : "Nauka C")
        .setItems(
            items,
            new DialogInterface.OnClickListener() {
              public void onClick(DialogInterface d, int w) {
                list(lang, w - 1);
              }
            })
        .show();
  }

  void list(final int lang, final int cat) {
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    final EditText q = new EditText(this);
    q.setSingleLine();
    q.setHint(lang == 0 ? "Search: while, fopen…" : "Szukaj: while, fopen…");
    box.addView(q);
    ListView view = new ListView(this);
    box.addView(view, -1, dp(380));
    final ArrayList<Integer> ids = new ArrayList<Integer>();
    final ArrayAdapter<String> ad =
        new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1);
    view.setAdapter(ad);
    final Runnable filter =
        new Runnable() {
          public void run() {
            String k = q.getText().toString().toLowerCase().trim();
            ids.clear();
            ad.clear();
            for (int pass = 0; pass < 2; pass++)
              for (int i = 0; i < lessons.length; i++) {
                String[] r = lessons[i].split("§");
                if (cat >= 0 && !r[5].equals("" + cat)) continue;
                boolean title = (r[0] + " " + r[1]).toLowerCase().contains(k),
                    body = (r[2] + " " + r[3] + " " + r[4]).toLowerCase().contains(k);
                if (pass == 0 ? title : !title && body) {
                  ids.add(i);
                  ad.add((done(i) ? "✓ " : "") + (i + 1) + ". " + r[lang]);
                }
              }
          }
        };
    filter.run();
    q.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int a, int c, int d) {}

          public void onTextChanged(CharSequence s, int a, int b, int c) {}

          public void afterTextChanged(Editable e) {
            filter.run();
          }
        });
    final AlertDialog dlg =
        new AlertDialog.Builder(this)
            .setView(box)
            .setNegativeButton(
                lang == 0 ? "Categories" : "Działy",
                new DialogInterface.OnClickListener() {
                  public void onClick(DialogInterface d, int w) {
                    chapters(lang);
                  }
                })
            .create();
    view.setOnItemClickListener(
        new AdapterView.OnItemClickListener() {
          public void onItemClick(AdapterView<?> a, View v, int pos, long id) {
            dlg.dismiss();
            chapter(ids.get(pos), lang, cat);
          }
        });
    dlg.show();
  }

  void chapter(final int i, final int lang, final int cat) {
    final String[] r = lessons[i].split("§");
    final String src =
        r[4].startsWith("!")
            ? r[4].substring(1)
                    .replace("\\n#", "\n#")
                    .replace("\\nint ", "\nint ")
                    .replace("\\nvoid ", "\nvoid ")
                + "\n"
            : "#include <stdio.h>\n\nint main(void) {\n    " + r[4] + "\n    return 0;\n}\n";
    CheckBox check = new CheckBox(this);
    check.setText(lang == 0 ? "Completed" : "Ukończone");
    check.setChecked(done(i));
    check.setOnCheckedChangeListener(
        new CompoundButton.OnCheckedChangeListener() {
          public void onCheckedChanged(CompoundButton b, boolean on) {
            getPreferences(0).edit().putBoolean("done_" + r[0], on).apply();
          }
        });
    AlertDialog.Builder b =
        new AlertDialog.Builder(this)
            .setTitle((i + 1) + "/" + lessons.length + "  " + r[lang])
            .setMessage(r[2 + lang] + "\n\n" + src)
            .setView(check)
            .setNegativeButton(
                lang == 0 ? "List" : "Lista",
                new DialogInterface.OnClickListener() {
                  public void onClick(DialogInterface d, int w) {
                    list(lang, cat);
                  }
                })
            .setNeutralButton(
                lang == 0 ? "Try in editor" : "Do edytora",
                new DialogInterface.OnClickListener() {
                  public void onClick(DialogInterface d, int w) {
                    file.setText("main.c");
                    code.setText(src);
                  }
                });
    int next = i + 1;
    while (next < lessons.length && cat >= 0 && !lessons[next].endsWith("§" + cat)) next++;
    final int n = next;
    if (n < lessons.length)
      b.setPositiveButton(
          lang == 0 ? "Next" : "Dalej",
          new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
              chapter(n, lang, cat);
            }
          });
    b.show();
  }
}
