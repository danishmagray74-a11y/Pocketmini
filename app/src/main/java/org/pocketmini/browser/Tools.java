package org.pocketmini.browser;

import static org.pocketmini.browser.Library.*;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.database.*;
import android.net.*;
import android.os.*;
import android.text.format.Formatter;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;

abstract class Tools extends Engine {
  void library(int kind) {
    List<Option> opts = new ArrayList<>();
    if (kind == MARK) {
      opts.add(opt("plus", "Add bookmark", this::addMark));
      opts.add(opt("star", "Edit Speed Dial", () -> dials(false)));
    }
    for (Item row : db.list(kind))
      opts.add(
          opt(kind == SAVED ? "save" : siteIcon(row.url), row.name, "▶", () -> itemActions(row)));
    if (opts.isEmpty()) {
      info(
          kind == SAVED ? "Saved Pages" : "History",
          kind == SAVED
              ? "Choose Page → Save page to keep an offline copy."
              : "No visits recorded yet.");
      return;
    }
    if (kind == VISIT)
      opts.add(
          0,
          opt(
              "remove",
              "Clear history",
              () ->
                  confirm(
                      "Clear history",
                      "Remove all recorded visits?",
                      "Clear",
                      () -> {
                        db.clear(VISIT);
                        dismiss();
                        reloadHome();
                      })));
    list(kind == MARK ? "Bookmarks" : kind == SAVED ? "Saved Pages" : "History", true, opts);
  }

  void itemActions(Item row) {
    List<Option> a = new ArrayList<>();
    boolean saved = row.kind == SAVED;
    if (saved) a.add(opt("save", "Read offline", () -> offline(row)));
    a.add(opt("globe", saved ? "Visit online" : "Open", () -> open(row.url)));
    a.add(opt("tabs", "Open in new tab", () -> newTab(row.url)));
    a.add(opt("www", "Show address", () -> info(row.name, row.url)));
    if (row.kind == MARK) a.add(opt("edit", "Edit", () -> edit(row)));
    else a.add(opt("star", "Add bookmark", () -> edit(new Item(0, MARK, row.name, row.url, ""))));
    a.add(
        opt(
            "remove",
            "Delete",
            () ->
                confirm(
                    "Delete",
                    row.name,
                    "Delete",
                    () -> {
                      db.remove(row);
                      if (saved) new File(getFilesDir(), row.data).delete();
                      dismiss();
                      reloadHome();
                      library(row.kind);
                    })));
    list(row.name, false, a);
  }

  void addMark() {
    edit(new Item(0, MARK, tab.start ? "" : tab.caption(), tab.location(), ""));
  }

  void dials(boolean insert) {
    List<Option> opts = new ArrayList<>();
    for (Item row : db.list(DIAL))
      opts.add(
          opt(
              siteIcon(row.url),
              row.id + ". " + (row.name.isEmpty() ? "(empty)" : row.name),
              () -> {
                if (insert) edit(new Item(row.id, DIAL, tab.caption(), tab.url, ""));
                else edit(row);
              }));
    list("Speed Dial", true, opts);
  }

  void edit(Item item) {
    Panel p =
        new Panel(
            item.kind == DIAL
                ? "Speed Dial " + item.id
                : item.id == 0 ? "Add bookmark" : "Edit bookmark",
            true);
    EditText name = p.addField("Title", item.name, false),
        url = p.addField("Address", item.url, true);
    name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
    name.setOnEditorActionListener(
        (v, a, e) -> {
          url.requestFocus();
          url.selectAll();
          return true;
        });
    p.actions(
        "Save",
        () -> {
          String raw = url.getText().toString().trim();
          String u = raw.contains("://") ? raw : "https://" + raw;
          if (!web(u)) {
            url.setError("Enter a web address");
            return;
          }
          String n = name.getText().toString().trim();
          db.put(item.id, item.kind, n.isEmpty() ? Uri.parse(u).getHost() : n, u, "");
          dismiss();
          reloadHome();
          note("Saved");
        });
    if (item.kind == DIAL && !item.url.isEmpty())
      p.items.addView(
          key(
              "Clear slot",
              false,
              () -> {
                db.put(item.id, DIAL, "", "", "");
                dismiss();
                reloadHome();
              }),
          MATCH,
          dp(35));
    show(p);
  }

  void tools() {
    list(
        "Tools",
        opt("tool", "Settings", "#9", this::settings),
        opt("star", "Edit Speed Dial", () -> dials(false)),
        opt("down", "Downloads", this::downloads),
        opt("time", "Data usage", this::stats),
        opt("tabs", full ? "Exit full screen" : "Full screen", "**", this::toggleFull),
        opt(
            "www",
            pref("pad") ? "Hide keypad" : "Show keypad",
            () -> {
              dismiss();
              toggle("pad");
              applyScreen();
            }),
        opt("remove", "Clear browsing data", this::clearData));
  }

  void toggle(String k) {
    prefs.edit().putBoolean(k, !pref(k)).apply();
  }

  String yes(boolean v) {
    return v ? "On" : "Off";
  }

  String[] qualities = {"Off", "Low", "Medium", "Original"};

  void settings() {
    List<Option> opts = new ArrayList<>();
    opts.add(
        opt(
            "globe",
            "New tabs",
            pref("desktop") ? "Desktop" : "Mobile",
            () -> change("desktop", !pref("desktop"))));
    if (browsing())
      opts.add(
          opt(
              "tabs",
              "This tab",
              tab.desktop ? "Desktop" : "Mobile",
              () -> {
                dismiss();
                tab.desktop = !tab.desktop;
                tab.view.configure();
                refresh();
              }));
    opts.add(opt("down", "Low bandwidth", yes(pref("low")), () -> change("low", !pref("low"))));
    opts.add(opt("globe", "Image quality", qualities[quality()], this::images));
    opts.add(
        opt(
            "save",
            "Prefer cache",
            pref("low") ? "On (low)" : yes(pref("cache")),
            () -> {
              if (pref("low")) info("Prefer cache", "Turn off Low bandwidth first.");
              else change("cache", !pref("cache"));
            }));
    opts.add(opt("lock", "Reader proxy", yes(pref("proxy")), this::proxy));
    opts.add(
        opt(
            "www",
            "JavaScript",
            yes(prefs.getBoolean("js", true)),
            () -> change("js", !prefs.getBoolean("js", true))));
    opts.add(opt("find", "Text size", prefs.getInt("text", 100) + "%", () -> textSize(true)));
    opts.add(
        opt(
            "time",
            "Smooth scroll",
            yes(prefs.getBoolean("smooth", true)),
            () -> change("smooth", !prefs.getBoolean("smooth", true))));
    opts.add(opt("www", "Keypad", yes(pref("pad")), () -> change("pad", !pref("pad"))));
    opts.add(opt("tabs", "Full screen", yes(full), this::toggleFull));
    opts.add(opt("remove", "Clear browsing data", this::clearData));
    list("Settings", true, opts);
  }

  void change(String name, boolean on) {
    prefs.edit().putBoolean(name, on).apply();
    applyPrefs(Arrays.asList("js", "low", "cache").contains(name));
    reopen();
  }

  void applyPrefs(boolean refresh) {
    for (Tab t : tabs) if (t.view != null) t.view.configure();
    applyScreen();
    update();
    if (refresh && browsing() && tab.archive.isEmpty()) {
      if (tab.reader) open(tab.url, true, false);
      else tab.view.reload();
    }
  }

  void reopen() {
    int at = stack.isEmpty() ? 0 : stack.peek().cursor;
    int y = stack.isEmpty() ? 0 : stack.peek().scroll.getScrollY();
    if (!stack.isEmpty()) pop();
    settings();
    Panel p = stack.peek();
    p.cursor = at;
    p.drawRows();
    p.scroll.post(() -> p.scroll.scrollTo(0, y));
  }

  void images() {
    if (pref("low")) {
      info(
          "Images off",
          "Low bandwidth disables images and prefers cached resources. Turn it off to select image"
              + " quality.");
      return;
    }
    List<Option> opts = new ArrayList<>();
    for (int i = 0; i < qualities.length; i++) {
      int q = i;
      opts.add(
          opt(
              i == 0 ? "remove" : "globe",
              qualities[i],
              () -> {
                prefs.edit().putInt("quality", q).apply();
                pop();
                applyPrefs(true);
                reopen();
              }));
    }
    opts.add(
        opt(
            "help",
            "How it works",
            () ->
                info(
                    "Image quality",
                    "Off blocks images. Low and Medium shrink eligible pictures after direct"
                        + " loading with JavaScript. Use the reader proxy to reduce bytes before"
                        + " transfer.")));
    list("Image quality", false, opts);
  }

  void textSize(boolean fromSettings) {
    List<Option> opts = new ArrayList<>();
    for (int size : new int[] {75, 90, 100, 110, 125, 150, 200})
      opts.add(
          opt(
              "www",
              size + "%",
              () -> {
                prefs.edit().putInt("text", size).apply();
                applyPrefs(false);
                if (fromSettings) {
                  pop();
                  reopen();
                } else dismiss();
              }));
    list("Text size", false, opts);
  }

  @Override
  void toggleFull() {
    dismiss();
    toggle("full");
    full = pref("full");
    applyScreen();
  }

  void proxy() {
    if (pref("proxy")) {
      prefs.edit().putBoolean("proxy", false).apply();
      reopen();
      note("Reader off for new addresses");
      return;
    }
    Panel p = new Panel("Reader proxy", true);
    p.body(
        "For public HTTPS pages only. The server sees the full URL, including search terms. Never"
            + " open private links. No logins or scripts. Use a server you trust.");
    EditText url = p.addField("https://server/read", prefs.getString("endpoint", ""), true);
    p.actions(
        "Enable",
        () -> {
          String s = url.getText().toString().trim();
          if (!s.startsWith("https://") || !web(s)) {
            url.setError("HTTPS endpoint required");
            return;
          }
          prefs.edit().putString("endpoint", s).putBoolean("proxy", true).apply();
          pop();
          reopen();
          note("Reader enabled for new addresses");
        });
    show(p);
  }

  void clearData() {
    list(
        "Clear browsing data",
        opt(
            "time",
            "History",
            () -> {
              db.clear(VISIT);
              dismiss();
              reloadHome();
              note("History cleared");
            }),
        opt(
            "save",
            "Web cache",
            () -> {
              WebView w = tab.view == null ? new WebView(this) : tab.view;
              w.clearCache(true);
              if (tab.view == null) w.destroy();
              dismiss();
              note("Cache cleared");
            }),
        opt(
            "lock",
            "Cookies and site data",
            () ->
                confirm(
                    "Sign out",
                    "Remove cookies and local web storage for all websites?",
                    "Remove",
                    () -> {
                      WebStorage.getInstance().deleteAllData();
                      CookieManager.getInstance().removeAllCookies(null);
                      dismiss();
                      note("Cookies and site storage cleared");
                    })));
  }

  String size(long bytes) {
    return Formatter.formatShortFileSize(this, bytes);
  }

  void stats() {
    traffic();
    Panel p = new Panel("Data usage", true);
    long source = prefs.getLong("original", 0), compressed = prefs.getLong("packed", 0);
    p.body(
        "Received     "
            + size(prefs.getLong("down", 0))
            + "\nSent              "
            + size(prefs.getLong("up", 0))
            + "\n\nReader source     "
            + size(source)
            + "\nReader transfer   "
            + size(compressed)
            + "\n\n"
            + "Android app traffic since reset. System downloads and traffic in other processes may"
            + " be excluded. Reader compares source bytes with compressed responses.");
    p.actions(
        "Reset",
        () -> {
          SharedPreferences.Editor e = prefs.edit();
          for (String k : new String[] {"original", "packed", "up", "down"}) e.remove(k);
          e.apply();
          pop();
          stats();
        });
    show(p);
  }

  Runnable pendingDownload;

  @Override
  void download(String url, String ua, String disposition, String mime, long bytes) {
    if (!web(url)) {
      note("Only HTTP and HTTPS files are supported");
      return;
    }
    String name =
        URLUtil.guessFileName(url, disposition, mime).replaceAll("[^\\p{L}\\p{N}_. -]", "_");
    if (name.length() > 140) name = name.substring(name.length() - 140);
    String file = name;
    confirm(
        "Download",
        file
            + "\n"
            + Uri.parse(url).getHost()
            + (bytes > 0 ? " · " + size(bytes) : "")
            + "\nSave in Downloads?",
        "Save",
        () -> {
          dismiss();
          Runnable start =
              () -> {
                try {
                  DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
                  if (ua != null) r.addRequestHeader("User-Agent", ua);
                  r.setTitle(file)
                      .setNotificationVisibility(
                          DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                  r.setDestinationInExternalPublicDir(
                      Environment.DIRECTORY_DOWNLOADS,
                      "Pocket-" + System.currentTimeMillis() + "-" + file);
                  long id = getSystemService(DownloadManager.class).enqueue(r);
                  db.put(0, DOWNLOAD, file, url, "" + id);
                  reloadHome();
                  note("Download started");
                } catch (RuntimeException e) {
                  note("Download could not start");
                }
              };
          if (Build.VERSION.SDK_INT <= 28
              && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                  != PackageManager.PERMISSION_GRANTED) {
            pendingDownload = start;
            requestPermissions(new String[] {Manifest.permission.WRITE_EXTERNAL_STORAGE}, 18);
          } else start.run();
        });
  }

  @Override
  public void onRequestPermissionsResult(int code, String[] names, int[] result) {
    super.onRequestPermissionsResult(code, names, result);
    if (code == 18 && pendingDownload != null) {
      if (result.length > 0 && result[0] == PackageManager.PERMISSION_GRANTED)
        pendingDownload.run();
      else note("Download permission declined");
      pendingDownload = null;
    }
  }

  void downloads() {
    List<Option> opts = new ArrayList<>();
    DownloadManager dm = getSystemService(DownloadManager.class);
    opts.add(
        opt(
            "down",
            "System downloads",
            () -> {
              try {
                startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
              } catch (ActivityNotFoundException e) {
                note("No download viewer installed");
              }
            }));
    opts.add(
        opt(
            "time",
            "Refresh list",
            () -> {
              pop();
              downloads();
            }));
    for (Item row : db.list(DOWNLOAD)) {
      long id = Long.parseLong(row.data);
      int state = 0;
      long received = 0;
      try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
        if (c != null && c.moveToFirst()) {
          state = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
          received =
              c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
        }
      }
      boolean done = state == DownloadManager.STATUS_SUCCESSFUL;
      boolean running = state != 0 && !done && state != DownloadManager.STATUS_FAILED;
      String label =
          done
              ? "Saved"
              : state == 0 ? "Removed" : running ? size(Math.max(0, received)) : "Failed";
      opts.add(
          opt(
              "down",
              row.name,
              label,
              () -> {
                List<Option> acts = new ArrayList<>();
                if (done)
                  acts.add(
                      opt(
                          "save",
                          "Open",
                          () -> {
                            Uri u = dm.getUriForDownloadedFile(id);
                            if (u == null) {
                              note("File no longer available");
                              return;
                            }
                            try {
                              startActivity(
                                  new Intent(Intent.ACTION_VIEW)
                                      .setDataAndType(u, dm.getMimeTypeForDownloadedFile(id))
                                      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                            } catch (RuntimeException e) {
                              note("No app can open this file");
                            }
                          }));
                if (!running)
                  acts.add(
                      opt("down", "Download again", () -> download(row.url, null, "", null, -1)));
                acts.add(
                    opt(
                        "remove",
                        running ? "Cancel download" : "Remove from list",
                        () -> {
                          if (running) dm.remove(id);
                          db.remove(row);
                          pop();
                          pop();
                          downloads();
                        }));
                list(row.name, false, acts);
              }));
    }
    list("Downloads", true, opts);
  }
}
