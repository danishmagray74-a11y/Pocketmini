package org.pocketmini.browser;

import static android.view.Gravity.*;
import static org.pocketmini.browser.Library.*;

import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.res.*;
import android.graphics.drawable.*;
import android.net.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class Browser extends Tools {
  ScrollView startPage;
  LinearLayout links;
  int selected;
  final ArrayList<View> rows = new ArrayList<>();
  final ArrayList<Runnable> actions = new ArrayList<>();
  final ArrayList<String> verbs = new ArrayList<>();
  final String[] engines = {"Google", "DuckDuckGo", "Wikipedia"};
  final String[] enginesUrl = {
    "https://www.google.com/search?q=",
    "https://duckduckgo.com/?q=",
    "https://en.wikipedia.org/wiki/Special:Search?search="
  };

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    db = new Library(this);
    inflate();
    String s = getIntent().getDataString();
    if (state != null) {
      ArrayList<String> urls = state.getStringArrayList("tabs");
      if (urls != null)
        for (String u : urls) {
          Tab t = new Tab();
          tabs.add(t);
          t.url = u;
        }
      if (!tabs.isEmpty()) {
        switchTo(tabs.get(state.getInt("current")));
        if (web(tab.url)) open(tab.url, false, false);
      }
    }
    if (tabs.isEmpty()) newTab(web(s) ? s : "");
    if (Build.VERSION.SDK_INT >= 33)
      getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::onBackPressed);
  }

  @Override
  protected void onSaveInstanceState(Bundle state) {
    super.onSaveInstanceState(state);
    ArrayList<String> urls = new ArrayList<>();
    for (Tab t : tabs) urls.add(t.archive.isEmpty() && !t.reader ? t.location() : "");
    state.putStringArrayList("tabs", urls);
    state.putInt("current", tabs.indexOf(tab));
  }

  @Override
  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    setIntent(i);
    if (web(i.getDataString())) newTab(i.getDataString());
  }

  @Override
  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    applyScreen();
  }

  @Override
  void update() {
    if (tab == null) return;
    boolean start = tab.start;
    String host = web(tab.url) ? Uri.parse(tab.url).getHost() : "";
    String head = tab.caption();
    if (!start) {
      if (!tab.archive.isEmpty()) head = "[Offline] " + head;
      else if (tab.reader) head = "[Reader] " + host;
      else if (!tab.error.isEmpty()) head = "Error · " + host;
      else
        head =
            (tab.url.startsWith("http:") ? "HTTP · " : "")
                + host
                + (head.equals(tab.url) ? "" : "  |  " + head);
    }
    title.setText(head);
    count.setText(tabs.size() > 1 ? "  " + (tabs.indexOf(tab) + 1) + "/" + tabs.size() + "  " : "");
    status.setText(pref("low") ? "Low" : tab.desktop && !start ? "PC" : "");
    if (stack.isEmpty()) {
      left.setText(R.string.menu);
      if (start) {
        middle.setText(selected < verbs.size() ? verbs.get(selected) : "Edit");
        right.setText(tab.view != null ? "Back" : tabs.size() > 1 ? "Close" : "Exit");
      } else {
        middle.setText(
            tab.overview
                ? "Zoom"
                : tab.pointer != null && tab.pointer.getVisibility() == View.VISIBLE
                    ? "Select"
                    : "Page");
        right.setText(tab.loading ? "Stop" : "Back");
      }
    }
    int p = tab.progress;
    loading(
        start || !tab.loading ? 100 : p,
        (p < 12 ? "Connecting" : p < 80 ? "Loading" : "Processing") + "…  " + p + "%");
  }

  void row(View v, String verb, Runnable run, int height) {
    int i = rows.size();
    rows.add(v);
    verbs.add(verb);
    actions.add(run);
    v.setOnClickListener(
        view -> {
          highlight(i);
          run.run();
        });
    links.addView(v, MATCH, dp(height));
  }

  void section(String text, String glyph, Runnable action) {
    LinearLayout line = box(true);
    line.setPadding(dp(5), 0, dp(5), 0);
    TextView t = label(text, 17, BLUE, true);
    line.addView(t, weight());
    line.addView(icon(glyph), dp(18), dp(18));
    row(line, "Open", action, 31);
  }

  void entry(String prefix, String glyph, String text, Runnable go, Runnable hold) {
    LinearLayout l = box(true);
    TextView n = label(prefix, 17, 0xff787878, false);
    n.setGravity(END | CENTER_VERTICAL);
    n.setPadding(0, 0, dp(4), 0);
    l.addView(n, dp(27), MATCH);
    l.addView(icon(glyph), dp(19), dp(19));
    TextView name = label(text, 17, BLUE, false);
    name.setPadding(dp(5), 0, dp(4), 0);
    l.addView(name, weight());
    row(l, glyph.equals("plus") ? "Add" : "Open", go, 30);
    if (hold != null)
      l.setOnLongClickListener(
          v -> {
            hold.run();
            return true;
          });
  }

  void input(boolean url) {
    LinearLayout outer = box(true);
    outer.setPadding(dp(5), dp(3), dp(5), dp(3));
    LinearLayout inner = box(true);
    inner.setPadding(dp(3), 0, dp(3), 0);
    outer.addView(inner, MATCH, MATCH);
    int engine = prefs.getInt("engine", 0);
    inner.addView(
        icon(url ? "www" : engine == 0 ? "google" : engine == 1 ? "find" : "wiki"), dp(20), dp(20));
    TextView t = label(url ? "www." : engines[engine], 18, 0xff82828a, false);
    t.setPadding(dp(4), 0, 0, 0);
    inner.addView(t, weight());
    if (!url) {
      ImageView arrow = icon("arrow");
      arrow.setPadding(dp(6), dp(4), dp(6), dp(4));
      arrow.setContentDescription("Search engines");
      arrow.setOnClickListener(v -> selectEngine());
      inner.addView(arrow, dp(34), MATCH);
    }
    row(outer, "Edit", url ? this::address : this::search, 42);
  }

  void paint(int i) {
    if (i >= rows.size()) return;
    LinearLayout l = (LinearLayout) rows.get(i);
    boolean on = i == selected;
    if (i < 2) {
      GradientDrawable field =
          gradient(
              on ? 0xffcbcee9 : 0xffcccccf,
              on ? 0xffeaeaff : WHITE,
              on ? 0xfff1f1ff : WHITE,
              on ? 0xffe7e8ff : WHITE);
      field.setStroke(on ? dp(2) : 1, on ? 0xff666de5 : 0xff808084);
      l.getChildAt(0).setBackground(field);
      l.setBackground(steel());
      return;
    }
    boolean header = l.getChildCount() == 2;
    l.setBackground(on ? hilite() : header ? steel() : new ColorDrawable(WHITE));
    TextView t = (TextView) l.getChildAt(header ? 0 : 2);
    t.setTextColor(on ? WHITE : BLUE);
    if (!header) ((TextView) l.getChildAt(0)).setTextColor(on ? WHITE : 0xff767676);
  }

  void highlight(int i) {
    int old = selected;
    selected = i;
    paint(old);
    paint(i);
    update();
    View v = rows.get(i);
    int y = startPage.getScrollY();
    if (v.getTop() < y) startPage.smoothScrollTo(0, v.getTop());
    else if (v.getBottom() > y + startPage.getHeight())
      startPage.smoothScrollTo(0, v.getBottom() - startPage.getHeight());
  }

  @Override
  void home() {
    dismiss();
    endFind();
    hideKeyboard();
    tab.start = true;
    if (tab.view != null) tab.view.onPause();
    pages.removeAllViews();
    rows.clear();
    verbs.clear();
    actions.clear();
    selected = 0;
    startPage = new ScrollView(this);
    startPage.setVerticalScrollBarEnabled(false);
    startPage.setOverScrollMode(View.OVER_SCROLL_NEVER);
    links = box(false);
    links.setGravity(TOP);
    startPage.addView(links, MATCH, WRAP);
    pages.addView(startPage, MATCH, MATCH);
    input(true);
    input(false);
    section("Bookmarks...", "star", () -> library(MARK));
    entry(
        "",
        "feed",
        "News feeds",
        () ->
            list(
                "News feeds",
                opt("feed", "BBC News", () -> open("https://www.bbc.com/news")),
                opt("feed", "Hacker News", () -> open("https://news.ycombinator.com/")),
                opt("feed", "Wikinews", () -> open("https://en.wikinews.org/"))),
        null);
    for (Item item : db.list(DIAL)) {
      Runnable edit = () -> edit(item);
      entry(
          item.id + ".",
          siteIcon(item.url),
          item.url.isEmpty() ? "Add Speed Dial" : item.name,
          item.url.isEmpty() ? edit : () -> open(item.url),
          edit);
    }
    section("History...", "time", () -> library(VISIT));
    int num = 0;
    for (Item item : db.list(VISIT)) {
      if (num++ >= 3) break;
      entry("", siteIcon(item.url), item.name, () -> open(item.url), () -> itemActions(item));
    }
    section("Saved Pages...", "save", () -> library(SAVED));
    section("Downloads...", "down", this::downloads);
    section("Tools...", "tool", this::tools);
    for (int i = 0; i < rows.size(); i++) paint(i);
    Runnable adjust =
        () -> {
          if (tab.start)
            rail.update(startPage.getScrollY(), startPage.getHeight(), links.getHeight());
        };
    startPage.setOnScrollChangeListener((v, x, y, px, py) -> adjust.run());
    startPage.addOnLayoutChangeListener((v, l, t, r, b, pl, pt, pr, pb) -> adjust.run());
    startPage.post(adjust);
    update();
  }

  @Override
  void reloadHome() {
    if (tab.start) {
      int i = selected;
      home();
      highlight(Math.min(i, rows.size() - 1));
    }
  }

  void selectEngine() {
    List<Option> all = new ArrayList<>();
    for (int i = 0; i < engines.length; i++) {
      int n = i;
      all.add(
          opt(
              i == 0 ? "google" : i == 1 ? "find" : "wiki",
              engines[i],
              () -> {
                prefs.edit().putInt("engine", n).apply();
                dismiss();
                reloadHome();
                highlight(1);
              }));
    }
    list("Search with", false, all);
  }

  @Override
  void address() {
    inputUrl(false);
  }

  void search() {
    inputUrl(true);
  }

  void inputUrl(boolean search) {
    Panel p =
        new Panel(
            search ? "Search · " + engines[prefs.getInt("engine", 0)] : "Enter address", true);
    EditText e = p.addField(search ? "Search" : "www.", search ? "" : tab.location(), !search);
    p.actions(
        search ? "Search" : "Go",
        () -> {
          String s = e.getText().toString().trim();
          if (s.isEmpty()) {
            e.setError("Enter text");
            return;
          }
          open(search ? enginesUrl[prefs.getInt("engine", 0)] + Uri.encode(s) : Library.address(s));
        });
    if (!search) {
      ArrayList<Item> suggestions = new ArrayList<>(db.list(VISIT));
      suggestions.addAll(db.list(MARK));
      LinearLayout matches = box(false);
      p.items.addView(matches, MATCH, WRAP);
      Runnable display =
          () -> {
            matches.removeAllViews();
            String q = e.getText().toString().toLowerCase(Locale.ROOT);
            for (Item r : suggestions) {
              if (!(r.url + " " + r.name).toLowerCase(Locale.ROOT).contains(q)) continue;
              TextView line = label(r.url, 15, BLUE, false);
              line.setPadding(dp(6), 0, dp(6), 0);
              line.setOnClickListener(v -> open(r.url));
              matches.addView(line, MATCH, dp(33));
              if (matches.getChildCount() == 4) break;
            }
          };
      e.addTextChangedListener(
          new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

            public void onTextChanged(CharSequence s, int a, int b, int c) {
              display.run();
            }

            public void afterTextChanged(Editable s) {}
          });
      display.run();
    }
    show(p);
  }

  @Override
  void menu() {
    List<Option> a = new ArrayList<>();
    a.add(opt("www", "Enter address", "#1", this::address));
    a.add(opt("google", "Search", "#2", this::search));
    if (browsing()) {
      a.add(opt("home", "Start Page", "#0", this::home));
      a.add(opt("globe", "Page", "▶", this::pageOptions));
    }
    a.add(opt("star", "Bookmarks", "#3", () -> library(MARK)));
    a.add(opt("time", "History", "#5", () -> library(VISIT)));
    a.add(opt("save", "Saved Pages", "#4", () -> library(SAVED)));
    a.add(opt("tabs", "Tabs (" + tabs.size() + ")", "▶", this::showTabs));
    a.add(opt("tool", "Tools", "▶", this::tools));
    a.add(opt("help", "Help", "*0", this::help));
    a.add(opt("exit", "Exit", this::exit));
    list("Menu", false, a);
  }

  @Override
  void pageOptions() {
    if (!browsing()) return;
    List<Option> a = new ArrayList<>();
    a.add(
        opt(
            "www",
            "Page information",
            () ->
                info(
                    "Page information",
                    tab.caption()
                        + "\n\n"
                        + tab.url
                        + "\n\n"
                        + (!tab.error.isEmpty()
                            ? tab.error
                            : tab.reader
                                ? "Compressed reader via " + prefs.getString("endpoint", "")
                                : !tab.archive.isEmpty()
                                    ? "Offline archive"
                                    : tab.url.startsWith("https:")
                                        ? "HTTPS · Android certificate checks"
                                        : "HTTP · Unencrypted connection"))));
    if (tab.loading)
      a.add(
          opt(
              "remove",
              "Stop",
              () -> {
                dismiss();
                stop();
              }));
    else
      a.add(
          opt(
              "globe",
              "Reload",
              "#7",
              () -> {
                dismiss();
                refresh();
              }));
    if (tab.reader || !tab.archive.isEmpty())
      a.add(opt("globe", "Open direct", () -> open(tab.url, false, false)));
    if (!tab.reader && tab.view.canGoForward())
      a.add(
          opt(
              "next",
              "Forward",
              () -> {
                dismiss();
                tab.view.goForward();
              }));
    a.add(opt("plus", "Add bookmark", "#6", this::addMark));
    a.add(opt("star", "Add to Speed Dial", () -> dials(true)));
    if (tab.archive.isEmpty() && !tab.reader) a.add(opt("save", "Save page", this::save));
    a.add(opt("find", "Find in page", "#8", this::startFind));
    a.add(opt("find", "Zoom", "▶", this::zoomMenu));
    a.add(opt("tabs", tab.desktop ? "Mobile view" : "Desktop overview", this::mode));
    if (!tab.reader && tab.archive.isEmpty())
      a.add(
          opt(
              "down",
              "Download file",
              () -> download(tab.url, tab.view.getSettings().getUserAgentString(), "", null, -1)));
    a.add(opt("www", "Copy address", () -> copy(tab.url)));
    list("Page", false, a);
  }

  void zoomMenu() {
    list(
        "Zoom",
        opt(
            "find",
            tab.overview ? "Zoom in" : "Overview",
            "5",
            () -> {
              dismiss();
              zoomToggle();
            }),
        opt(
            "plus",
            "Increase",
            "3",
            () -> {
              dismiss();
              tab.overview = false;
              tab.view.zoomIn();
              update();
            }),
        opt(
            "find",
            "Decrease",
            "9",
            () -> {
              dismiss();
              tab.view.zoomOut();
            }),
        opt("www", "Text size", () -> textSize(false)));
  }

  void mode() {
    dismiss();
    tab.desktop = !tab.desktop;
    tab.overview = tab.desktop;
    tab.view.configure();
    refresh();
    update();
  }

  void copy(String url) {
    getSystemService(android.content.ClipboardManager.class)
        .setPrimaryClip(ClipData.newPlainText("Address", url));
    dismiss();
    note("Address copied");
  }

  @Override
  void contextLink(String url, boolean image) {
    list(
        image ? "Image" : "Link",
        opt("globe", "Open", () -> open(url)),
        opt("tabs", "Open in new tab", () -> newTab(url)),
        opt("www", "Copy address", () -> copy(url)),
        opt(
            "down",
            "Download",
            () -> download(url, tab.view.getSettings().getUserAgentString(), "", null, -1)));
  }

  @Override
  void showTabs() {
    List<Option> a = new ArrayList<>();
    if (tabs.size() < 8) a.add(opt("plus", "New tab", () -> newTab("")));
    for (Tab t : tabs)
      a.add(
          opt(
              t == tab ? "next" : "tabs",
              t.start && t.view == null && web(t.url) ? t.url : t.caption(),
              t == tab ? "Current" : "",
              () -> {
                switchTo(t);
                if (t.start && t.view == null && web(t.url)) open(t.url, false, false);
              }));
    a.add(
        opt(
            "remove",
            "Close current tab",
            () -> {
              dismiss();
              closeTab(tab);
            }));
    list("Tabs", true, a);
  }

  void help() {
    info(
        "Keypad shortcuts",
        "On the Start Page, press 1–9 to open a Speed Dial. Hold a row to edit it. Use the search"
            + " arrow to change engines.\n\n"
            + "On a page, arrows move the cursor and OK clicks. Use 2 / 4 / 6 / 8 to scroll, 5 for"
            + " overview, 3 / 9 for zoom and 0 for the menu. Tap the overview to zoom.\n\n"
            + "#1 Address    #2 Search\n"
            + "#3 Bookmarks    #4 Saved Pages\n"
            + "#5 History    #6 Bookmark page\n"
            + "#7 Reload    #8 Find\n"
            + "#9 Settings    #0 Start Page\n"
            + "*1–9 Speed Dial    ** Full screen\n"
            + "*0 Help    *# Rotate\n\n"
            + "Tap the title for the address, or the P for tabs. Long press a link for more"
            + " options.\n\n"
            + "Pocket Mini 1.0 · Independent browser using Android System WebView.");
  }

  void exit() {
    confirm("Exit", "Close Pocket Mini and all tabs?", "Exit", this::finishAndRemoveTask);
  }

  @Override
  void back() {
    if (find.getVisibility() == View.VISIBLE) {
      endFind();
      return;
    }
    if (browsing()) earlier();
    else if (tab.view != null) attach();
    else if (tabs.size() > 1) closeTab(tab);
    else exit();
  }

  @Override
  public void onBackPressed() {
    softRight();
  }

  @Override
  void choose() {
    if (tab.start) actions.get(selected).run();
    else clickPoint();
  }

  @Override
  void navigate(int d) {
    if (browsing()) {
      movePoint(d, false);
      return;
    }
    if (selected == 1 && d == 6) {
      selectEngine();
      return;
    }
    int next = selected + (d == 2 ? -1 : d == 8 ? 1 : d == 4 ? -5 : 5);
    highlight(Math.max(0, Math.min(rows.size() - 1, next)));
  }

  @Override
  void shortcut(String k) {
    if (k.matches("\\*[1-9]") || (tab.start && k.matches("[1-9]"))) {
      Item t = db.list(DIAL).get(Integer.parseInt(k.substring(k.length() - 1)) - 1);
      if (t.url.isEmpty()) edit(t);
      else open(t.url);
      return;
    }
    switch (k) {
      case "#1":
        address();
        return;
      case "#2":
        search();
        return;
      case "#3":
        library(MARK);
        return;
      case "#4":
        library(SAVED);
        return;
      case "#5":
        library(VISIT);
        return;
      case "#9":
        settings();
        return;
      case "#0":
        home();
        return;
      case "0":
        menu();
        return;
      case "**":
        toggleFull();
        return;
      case "*0":
        help();
        return;
      case "*#":
        setRequestedOrientation(
            getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE
                ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        return;
    }
    if (!browsing()) {
      note("Open a page first");
      return;
    }
    switch (k) {
      case "2":
      case "4":
      case "6":
      case "8":
        movePoint(Integer.parseInt(k), true);
        break;
      case "1":
        pageOptions();
        break;
      case "5":
        zoomToggle();
        break;
      case "3":
        tab.overview = false;
        tab.view.zoomIn();
        update();
        break;
      case "9":
        tab.view.zoomOut();
        break;
      case "#6":
        addMark();
        break;
      case "#7":
        refresh();
        break;
      case "#8":
        startFind();
        break;
      default:
        help();
    }
  }
}
