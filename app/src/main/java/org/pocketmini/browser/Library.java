package org.pocketmini.browser;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.net.Uri;
import java.util.*;

/** All lists are private to this installation. A dial number is a stable slot. */
final class Library extends SQLiteOpenHelper {
  static final int DIAL = 1, MARK = 2, VISIT = 3, SAVED = 4, DOWNLOAD = 5;
  static final String[] START = {
    "Google",
    "Wikipedia",
    "BBC News",
    "YouTube",
    "Gmail",
    "Yahoo!",
    "Reddit",
    "Internet Archive",
    ""
  };
  static final String[] URL = {
    "https://www.google.com/",
    "https://en.wikipedia.org/",
    "https://www.bbc.com/news",
    "https://m.youtube.com/",
    "https://mail.google.com/",
    "https://www.yahoo.com/",
    "https://www.reddit.com/",
    "https://archive.org/",
    ""
  };

  static class Item {
    long id;
    int kind;
    String name, url, data;

    Item(long id, int kind, String name, String url, String data) {
      this.id = id;
      this.kind = kind;
      this.name = name;
      this.url = url;
      this.data = data;
    }
  }

  Library(Context c) {
    super(c, "library.db", null, 1);
  }

  @Override
  public void onCreate(SQLiteDatabase db) {
    db.execSQL(
        "CREATE TABLE library(id INTEGER PRIMARY KEY AUTOINCREMENT, kind INTEGER, name TEXT, url"
            + " TEXT, data TEXT)");
    for (int i = 0; i < URL.length; i++)
      db.execSQL(
          "INSERT INTO library(kind,name,url,data) VALUES(1,?,?,?)",
          new Object[] {START[i], URL[i], ""});
  }

  @Override
  public void onUpgrade(SQLiteDatabase db, int from, int to) {}

  List<Item> list(int kind) {
    List<Item> rows = new ArrayList<>();
    try (Cursor c =
        getReadableDatabase()
            .rawQuery(
                "SELECT * FROM library WHERE kind=? ORDER BY id " + (kind == DIAL ? "ASC" : "DESC"),
                new String[] {"" + kind})) {
      while (c.moveToNext())
        rows.add(new Item(c.getLong(0), kind, c.getString(2), c.getString(3), c.getString(4)));
    }
    return rows;
  }

  void put(long id, int kind, String name, String url, String data) {
    SQLiteDatabase db = getWritableDatabase();
    db.beginTransaction();
    try {
      if (kind == VISIT || kind == MARK)
        db.delete("library", "kind=? AND url=?", new String[] {"" + kind, url});
      ContentValues v = new ContentValues();
      if (id > 0) v.put("id", id);
      v.put("kind", kind);
      v.put("name", name);
      v.put("url", url);
      v.put("data", data);
      db.replaceOrThrow("library", null, v);
      if (kind == VISIT)
        db.execSQL(
            "DELETE FROM library WHERE kind=3 AND id NOT IN (SELECT id FROM library WHERE kind=3"
                + " ORDER BY id DESC LIMIT 250)");
      db.setTransactionSuccessful();
    } finally {
      db.endTransaction();
    }
  }

  void remove(Item row) {
    getWritableDatabase().delete("library", "id=?", new String[] {"" + row.id});
  }

  void clear(int kind) {
    getWritableDatabase().delete("library", "kind=?", new String[] {"" + kind});
  }

  static boolean web(String s) {
    if (s == null || s.length() > 16384 || s.indexOf('\\') >= 0 || s.matches("(?s).*\\p{Cntrl}.*"))
      return false;
    Uri u = Uri.parse(s);
    return ("https".equalsIgnoreCase(u.getScheme()) || "http".equalsIgnoreCase(u.getScheme()))
        && u.getHost() != null
        && !u.getHost().isEmpty()
        && u.getUserInfo() == null
        && !u.getHost().contains(" ")
        && !u.getHost().contains("@");
  }

  static String address(String raw) {
    String s = raw.trim();
    if (s.isEmpty()) return "";
    if (s.startsWith("//")) s = "https:" + s;
    if (web(s)) return s.replace(" ", "%20");
    if (!s.contains(" ")
        && (s.contains(".") || s.startsWith("localhost") || s.startsWith("["))
        && web("https://" + s)
        && !s.contains("://")) return "https://" + s;
    return "https://www.google.com/search?q=" + Uri.encode(s);
  }
}
