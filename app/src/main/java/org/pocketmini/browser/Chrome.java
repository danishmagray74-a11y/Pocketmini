package org.pocketmini.browser;

import static android.view.Gravity.*;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

/** The softkeys always act on whichever layer is visible. */
abstract class Chrome extends Classic {
  LinearLayout root, top, bottom, pad, load, find;
  FrameLayout stage, pages, popup;
  Rail rail;
  TextView title, status, left, middle, right, count, progress, findCount;
  EditText match;
  View fill;
  long noticeId;
  String prefix = "";
  boolean full;
  SharedPreferences prefs;
  final ArrayDeque<Panel> stack = new ArrayDeque<>();

  abstract void update();

  abstract void menu();

  abstract void back();

  abstract void choose();

  abstract void navigate(int direction);

  abstract void shortcut(String key);

  abstract void findText(String query, int step);

  abstract void showTabs();

  abstract void address();

  abstract void toggleFull();

  void inflate() {
    prefs = getSharedPreferences("settings", MODE_PRIVATE);
    root = box(false);
    root.setBackgroundColor(WHITE);
    root.setGravity(TOP);
    root.setOnApplyWindowInsetsListener(
        (v, in) -> {
          int b = in.getSystemWindowInsetBottom();
          if (Build.VERSION.SDK_INT >= 30)
            b = Math.max(b, in.getInsets(WindowInsets.Type.ime()).bottom);
          v.setPadding(
              in.getSystemWindowInsetLeft(),
              in.getSystemWindowInsetTop(),
              in.getSystemWindowInsetRight(),
              b);
          return in;
        });
    setContentView(root);
    top = box(true);
    top.setBackground(ruby());
    title = label("Pocket Mini", 17, WHITE, true);
    title.setShadowLayer(1, 1, 1, 0xff550000);
    title.setPadding(dp(4), 0, dp(2), 0);
    title.setOnClickListener(v -> address());
    top.addView(title, weight());
    count = label("", 14, WHITE, true);
    count.setOnClickListener(v -> showTabs());
    top.addView(count, WRAP, MATCH);
    status = label("", 14, WHITE, false);
    status.setPadding(dp(4), 0, dp(4), 0);
    top.addView(status, WRAP, MATCH);
    ImageView logo = icon("p");
    GradientDrawable tag = gradient(0xffd0d0d0, WHITE, 0xfff9f9fa, 0xffc4c4c4);
    tag.setCornerRadii(new float[] {dp(13), dp(13), 0, 0, 0, 0, 0, 0});
    logo.setBackground(tag);
    logo.setPadding(dp(4), 1, dp(1), 1);
    logo.setOnClickListener(v -> showTabs());
    logo.setContentDescription("Tabs");
    top.addView(logo, dp(34), MATCH);
    root.addView(top, MATCH, dp(28));
    find = box(true);
    find.setBackground(steel());
    find.setPadding(dp(2), dp(2), dp(2), dp(2));
    match = field("", false);
    match.setHint("Find in page");
    match.addTextChangedListener(
        new TextWatcher() {
          public void onTextChanged(CharSequence s, int a, int b, int c) {
            findText(s.toString(), 0);
          }

          public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

          public void afterTextChanged(Editable e) {}
        });
    match.setOnEditorActionListener(
        (v, id, e) -> {
          findText("", 1);
          hideKeyboard();
          return true;
        });
    find.addView(match, weight());
    findCount = label("0/0", 14, INK, false);
    findCount.setGravity(CENTER);
    find.addView(findCount, dp(58), MATCH);
    find.addView(key("▲", false, () -> findText("", -1)), dp(38), MATCH);
    find.addView(key("▼", false, () -> findText("", 1)), dp(38), MATCH);
    find.addView(key("×", false, this::endFind), dp(38), MATCH);
    root.addView(find, MATCH, dp(38));
    find.setVisibility(View.GONE);
    stage = new FrameLayout(this);
    root.addView(stage, new LinearLayout.LayoutParams(MATCH, 0, 1));
    LinearLayout page = box(true);
    stage.addView(page, MATCH, MATCH);
    pages = new FrameLayout(this);
    page.addView(pages, weight());
    rail = new Rail();
    page.addView(rail, dp(7), MATCH);
    popup = new FrameLayout(this);
    stage.addView(popup, MATCH, MATCH);
    popup.setVisibility(View.GONE);
    popup.setOnClickListener(v -> pop());
    load = box(false);
    FrameLayout meter = new FrameLayout(this);
    meter.setBackground(steel());
    fill =
        new View(this) {
          final Paint stripe = new Paint();

          @Override
          protected void onDraw(Canvas c) {
            stripe.setColor(0x33ffffff);
            stripe.setStrokeWidth(dp(4));
            int pitch = dp(16), shift = (int) (SystemClock.uptimeMillis() / 110 % 8) * pitch / 8;
            for (int x = shift - pitch; x < getWidth() + getHeight(); x += pitch)
              c.drawLine(x, 0, x - getHeight(), getHeight(), stripe);
            if (isShown()) postInvalidateDelayed(110);
          }
        };
    fill.setBackground(gradient(0xff88c8ff, 0xff478cd7, 0xff2874ca));
    meter.addView(fill, 0, MATCH);
    progress = label("", 14, INK, true);
    progress.setGravity(CENTER);
    meter.addView(progress, MATCH, MATCH);
    load.addView(meter, MATCH, dp(23));
    root.addView(load, MATCH, WRAP);
    load.setVisibility(View.GONE);
    pad = box(true);
    pad.setBackgroundColor(GRAY);
    LinearLayout arrows = box(false), numbers = box(false);
    String[][] symbols = {{"", "▲", ""}, {"◀", "OK", "▶"}, {"", "▼", ""}};
    for (String[] row : symbols) {
      LinearLayout r = box(true);
      for (String s : row) {
        if (s.isEmpty()) r.addView(rule(0xffcacad0), weight());
        else
          r.addView(
              key(
                  s,
                  false,
                  () -> {
                    if (s.equals("OK") && !stack.isEmpty()) softLeft();
                    else if (s.equals("OK")) center();
                    else direction(s.equals("▲") ? 2 : s.equals("▼") ? 8 : s.equals("◀") ? 4 : 6);
                  }),
              weight());
      }
      arrows.addView(r, new LinearLayout.LayoutParams(MATCH, 0, 1));
    }
    for (String row : new String[] {"123", "456", "789", "*0#"}) {
      LinearLayout r = box(true);
      for (char ch : row.toCharArray())
        r.addView(key("" + ch, false, () -> number("" + ch)), weight());
      numbers.addView(r, new LinearLayout.LayoutParams(MATCH, 0, 1));
    }
    pad.addView(arrows, weight());
    pad.addView(rule(GRAY), 1, MATCH);
    pad.addView(numbers, weight());
    root.addView(pad, MATCH, dp(136));
    bottom = box(true);
    left = key("Menu", true, this::softLeft);
    middle = key("Edit", true, this::center);
    right = key("Exit", true, this::softRight);
    left.setGravity(START | CENTER_VERTICAL);
    left.setPadding(dp(6), 0, 0, 0);
    right.setGravity(END | CENTER_VERTICAL);
    right.setPadding(0, 0, dp(6), 0);
    for (TextView t : new TextView[] {left, middle, right}) bottom.addView(t, weight());
    root.addView(bottom, MATCH, dp(36));
    full = prefs.getBoolean("full", false);
    applyScreen();
    stage.addOnLayoutChangeListener(
        (v, l, t, r, b, ol, ot, or, ob) -> {
          if ((r - l != or - ol || b - t != ob - ot) && !stack.isEmpty()) panelSize(stack.peek());
        });
  }

  void applyScreen() {
    boolean padOn = prefs.getBoolean("pad", false);
    pad.setVisibility(padOn ? View.VISIBLE : View.GONE);
    boolean landscape = getResources().getConfiguration().orientation == 2;
    pad.getLayoutParams().height = dp(landscape ? 104 : 136);
    top.setVisibility(full ? View.GONE : View.VISIBLE);
    if (Build.VERSION.SDK_INT >= 30) {
      WindowInsetsController w = getWindow().getInsetsController();
      if (w != null) {
        w.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        if (full) w.hide(WindowInsets.Type.systemBars());
        else w.show(WindowInsets.Type.systemBars());
      }
    } else getWindow().getDecorView().setSystemUiVisibility(full ? 5894 : 0);
  }

  void loading(int percent, String msg) {
    load.setVisibility(percent >= 100 ? View.GONE : View.VISIBLE);
    if (percent < 100) {
      fill.getLayoutParams().width = Math.max(dp(2), root.getWidth() * percent / 100);
      fill.requestLayout();
      progress.setText(msg);
    }
  }

  TextView toast;

  void note(String s) {
    long token = ++noticeId;
    if (toast == null) {
      toast = label("", 15, WHITE, true);
      toast.setBackgroundColor(0xff18376c);
      toast.setPadding(dp(6), dp(4), dp(6), dp(4));
      toast.setSingleLine(false);
      toast.setGravity(CENTER);
      stage.addView(toast, new FrameLayout.LayoutParams(MATCH, WRAP, BOTTOM));
    }
    toast.setVisibility(View.VISIBLE);
    toast.setText(s);
    stage.postDelayed(
        () -> {
          if (token == noticeId) {
            toast.setVisibility(View.GONE);
            prefix = "";
          }
        },
        2200);
  }

  void startFind() {
    dismiss();
    find.setVisibility(View.VISIBLE);
    match.selectAll();
    keyboard(match);
  }

  void endFind() {
    if (find.getVisibility() != View.VISIBLE) return;
    match.setText("");
    match.clearFocus();
    hideKeyboard();
    find.setVisibility(View.GONE);
  }

  void keyboard(EditText e) {
    e.requestFocus();
    e.post(() -> getSystemService(InputMethodManager.class).showSoftInput(e, 0));
  }

  void hideKeyboard() {
    getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
  }

  EditText field(String value, boolean url) {
    EditText e = new EditText(this);
    e.setSingleLine();
    e.setTextColor(INK);
    e.setTextSize(16);
    e.setHintTextColor(GRAY);
    e.setInputType(
        InputType.TYPE_CLASS_TEXT
            | (url ? InputType.TYPE_TEXT_VARIATION_URI : InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
    e.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    GradientDrawable d = gradient(0xffd5d5dc, WHITE, WHITE, WHITE, WHITE);
    d.setStroke(dp(1), 0xff686876);
    e.setBackground(d);
    e.setPadding(dp(4), 0, dp(4), 0);
    e.setText(value);
    return e;
  }

  class Option {
    String glyph, name, extra;
    Runnable run;

    Option(String g, String n, String x, Runnable r) {
      glyph = g;
      name = n;
      extra = x;
      run = r;
    }
  }

  Option opt(String g, String n, Runnable r) {
    return new Option(g, n, "", r);
  }

  Option opt(String g, String n, String x, Runnable r) {
    return new Option(g, n, x, r);
  }

  class Panel {
    LinearLayout frame = box(false), items = box(false);
    ScrollView scroll = new ScrollView(Chrome.this);
    List<Option> options = new ArrayList<>();
    String caption, verb = "Select";
    int cursor;
    Runnable submit;
    EditText first;
    boolean wide;

    Panel(String title, boolean width) {
      caption = title;
      wide = width;
      frame.setGravity(TOP);
      frame.setBackgroundColor(0xff4b4b56);
      frame.setPadding(1, 1, 1, 1);
      frame.setClickable(true);
      TextView t = label(title, 16, WHITE, true);
      t.setPadding(dp(5), 0, 0, 0);
      t.setBackground(ruby());
      frame.addView(t, MATCH, dp(28));
      items.setGravity(TOP);
      items.setBackgroundColor(0xfff4f4f6);
      scroll.addView(items, MATCH, WRAP);
      frame.addView(scroll, MATCH, WRAP);
    }

    void drawRows() {
      items.removeAllViews();
      cursor = Math.max(0, Math.min(cursor, options.size() - 1));
      for (int i = 0; i < options.size(); i++) {
        int at = i;
        Option o = options.get(i);
        LinearLayout row = box(true);
        row.setPadding(dp(5), 0, dp(6), 0);
        row.addView(icon(o.glyph), dp(19), dp(19));
        TextView text = label(o.name, 16, INK, false);
        text.setPadding(dp(6), 0, dp(4), 0);
        row.addView(text, weight());
        TextView meta = label(o.extra, 14, GRAY, false);
        meta.setMaxWidth(dp(112));
        row.addView(meta, WRAP, MATCH);
        row.setOnClickListener(
            v -> {
              cursor = at;
              select();
            });
        items.addView(row, MATCH, dp(35));
        paint(at);
      }
    }

    void paint(int at) {
      LinearLayout row = (LinearLayout) items.getChildAt(at);
      if (row == null) return;
      boolean on = cursor == at;
      row.setBackground(on ? hilite() : steel());
      ((TextView) row.getChildAt(1)).setTextColor(on ? WHITE : INK);
      ((TextView) row.getChildAt(2)).setTextColor(on ? WHITE : GRAY);
    }

    void move(int delta) {
      if (options.isEmpty()) {
        scroll.smoothScrollBy(0, dp(60) * delta);
        return;
      }
      int prev = cursor;
      cursor = (cursor + delta + options.size()) % options.size();
      paint(prev);
      paint(cursor);
      View v = items.getChildAt(cursor);
      if (v.getTop() < scroll.getScrollY()) scroll.scrollTo(0, v.getTop());
      else if (v.getBottom() > scroll.getScrollY() + scroll.getHeight())
        scroll.scrollTo(0, v.getBottom() - scroll.getHeight());
    }

    void select() {
      if (submit != null) submit.run();
      else if (!options.isEmpty()) options.get(cursor).run.run();
    }

    void body(String msg) {
      TextView t = label(msg, 16, INK, false);
      t.setSingleLine(false);
      t.setPadding(dp(8), dp(6), dp(8), dp(6));
      items.addView(t, MATCH, WRAP);
    }

    EditText addField(String hint, String content, boolean url) {
      EditText e = field(content, url);
      e.setHint(hint);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(39));
      lp.setMargins(dp(5), dp(4), dp(5), dp(4));
      items.addView(e, lp);
      if (first == null) first = e;
      e.setOnEditorActionListener(
          (v, id, event) -> {
            select();
            return true;
          });
      return e;
    }

    void actions(String name, Runnable ok) {
      verb = name;
      submit = ok;
      LinearLayout buttons = box(true);
      buttons.addView(key(name, false, ok), weight());
      buttons.addView(key("Cancel", false, Chrome.this::pop), weight());
      items.addView(buttons, MATCH, dp(38));
    }
  }

  void panelSize(Panel p) {
    int max = dp(p.wide ? 470 : 302);
    int w = stage.getWidth();
    int h = stage.getHeight();
    int width =
        w == 0
            ? max
            : Math.min(max, p.wide ? w - dp(6) : Math.max(w * 4 / 5, Math.min(dp(256), w)));
    p.frame.setLayoutParams(
        new FrameLayout.LayoutParams(width, WRAP, p.wide ? CENTER : BOTTOM | START));
    if (h > 0) p.scroll.setMinimumHeight(0);
  }

  void show(Panel p) {
    stack.push(p);
    present();
  }

  void present() {
    popup.removeAllViews();
    if (stack.isEmpty()) {
      popup.setVisibility(View.GONE);
      update();
      return;
    }
    Panel p = stack.peek();
    popup.setVisibility(View.VISIBLE);
    popup.setBackgroundColor(p.wide ? 0x49000000 : 0x11000000);
    popup.addView(p.frame);
    panelSize(p);
    if (p.first != null) {
      p.first.selectAll();
      keyboard(p.first);
    }
    left.setText(p.verb);
    middle.setText(p.first != null ? "Clear" : "");
    right.setText(R.string.back);
  }

  void list(String title, boolean wide, List<Option> items) {
    Panel p = new Panel(title, wide);
    p.options = items;
    p.drawRows();
    show(p);
  }

  void list(String title, Option... items) {
    list(title, false, Arrays.asList(items));
  }

  void pop() {
    if (stack.isEmpty()) return;
    if (stack.pop().first != null) hideKeyboard();
    present();
  }

  void dismiss() {
    if (!stack.isEmpty()) {
      hideKeyboard();
      stack.clear();
      present();
    }
  }

  void info(String title, String body) {
    Panel p = new Panel(title, true);
    p.body(body);
    p.submit = this::pop;
    p.verb = "OK";
    p.items.addView(key("OK", false, this::pop), MATCH, dp(36));
    show(p);
  }

  void confirm(String title, String msg, String ok, Runnable yes) {
    Panel p = new Panel(title, true);
    p.body(msg);
    p.actions(
        ok,
        () -> {
          pop();
          yes.run();
        });
    show(p);
  }

  void softLeft() {
    if (stack.isEmpty()) menu();
    else stack.peek().select();
  }

  void softRight() {
    if (stack.isEmpty()) back();
    else pop();
  }

  void center() {
    if (stack.isEmpty()) choose();
    else if (stack.peek().first != null) {
      EditText e =
          getCurrentFocus() instanceof EditText ? (EditText) getCurrentFocus() : stack.peek().first;
      e.setText("");
    } else stack.peek().select();
  }

  void direction(int d) {
    if (getCurrentFocus() instanceof EditText) {
      EditText edit = (EditText) getCurrentFocus();
      if (d == 4 || d == 6)
        edit.setSelection(
            Math.max(0, Math.min(edit.length(), edit.getSelectionEnd() + (d == 4 ? -1 : 1))));
      else {
        View next = edit.focusSearch(d == 2 ? View.FOCUS_UP : View.FOCUS_DOWN);
        if (next instanceof EditText) next.requestFocus();
      }
    } else if (stack.isEmpty()) navigate(d);
    else if (d == 4) pop();
    else if (d == 6) stack.peek().select();
    else stack.peek().move(d == 2 ? -1 : 1);
  }

  void number(String s) {
    if (getCurrentFocus() instanceof EditText) {
      EditText e = (EditText) getCurrentFocus();
      int a = e.getSelectionStart(), b = e.getSelectionEnd();
      if (a >= 0 && b >= 0) e.getText().replace(Math.min(a, b), Math.max(a, b), s);
      return;
    }
    if (prefix.isEmpty() && (s.equals("#") || s.equals("*"))) {
      prefix = s;
      note(s + "  …");
      return;
    }
    String k = prefix + s;
    prefix = "";
    if (toast != null) toast.setVisibility(View.GONE);
    if (!stack.isEmpty() && k.length() == 1 && "123456789".contains(k)) {
      Panel p = stack.peek();
      int i = Integer.parseInt(k) - 1;
      if (i < p.options.size()) {
        p.cursor = i;
        p.select();
      }
      return;
    }
    shortcut(k);
  }

  boolean editing() {
    return getCurrentFocus() instanceof EditText;
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent e) {
    if (e.getAction() != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(e);
    int k = e.getKeyCode();
    if (k == KeyEvent.KEYCODE_SOFT_LEFT || k == KeyEvent.KEYCODE_MENU) {
      softLeft();
      return true;
    }
    if (k == KeyEvent.KEYCODE_SOFT_RIGHT || k == KeyEvent.KEYCODE_ESCAPE) {
      softRight();
      return true;
    }
    if (getCurrentFocus() instanceof EditText
        && !stack.isEmpty()
        && k == KeyEvent.KEYCODE_DPAD_CENTER) {
      stack.peek().select();
      return true;
    }
    if (editing()) return super.dispatchKeyEvent(e);
    switch (k) {
      case KeyEvent.KEYCODE_DPAD_UP:
        direction(2);
        break;
      case KeyEvent.KEYCODE_DPAD_DOWN:
        direction(8);
        break;
      case KeyEvent.KEYCODE_DPAD_LEFT:
        direction(4);
        break;
      case KeyEvent.KEYCODE_DPAD_RIGHT:
        direction(6);
        break;
      case KeyEvent.KEYCODE_ENTER:
      case KeyEvent.KEYCODE_DPAD_CENTER:
        center();
        break;
      case KeyEvent.KEYCODE_STAR:
        number("*");
        break;
      case KeyEvent.KEYCODE_POUND:
        number("#");
        break;
      default:
        char ch = (char) e.getUnicodeChar();
        if (ch == '#' || ch == '*' || ch >= '0' && ch <= '9') number("" + ch);
        else return super.dispatchKeyEvent(e);
    }
    return true;
  }
}
