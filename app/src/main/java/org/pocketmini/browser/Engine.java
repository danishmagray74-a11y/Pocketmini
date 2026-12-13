package org.pocketmini.browser;

import static org.pocketmini.browser.Library.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.*;
import android.net.http.SslError;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.text.*;
import java.util.*;
import java.util.concurrent.*;

/** One live renderer per visited tab. Empty Speed Dials do not allocate a WebView. */
@SuppressWarnings("deprecation")
abstract class Engine extends Chrome {
  Library db;
  final ArrayList<Tab> tabs = new ArrayList<>();
  Tab tab;
  final ExecutorService worker = Executors.newSingleThreadExecutor();
  private ValueCallback<Uri[]> upload;
  private long rx = -1, tx = -1;
  boolean synthetic;

  abstract void home();

  abstract void pageOptions();

  abstract void download(String url, String ua, String disposition, String mime, long bytes);

  abstract void contextLink(String url, boolean image);

  abstract void reloadHome();

  class Tab {
    Page view;
    Pointer pointer;
    String url = "", name = "", error = "", archive = "";
    boolean start = true, desktop = prefs.getBoolean("desktop", false), overview, reader, loading;
    int progress = 100, ticket;
    int x, y;
    final ArrayDeque<String> trail = new ArrayDeque<>();

    String caption() {
      return start ? "Pocket Mini" : name.isEmpty() ? url : name;
    }

    String location() {
      return start ? "" : url;
    }

    void free() {
      ticket++;
      if (view != null) {
        if (view.getParent() != null) ((ViewGroup) view.getParent()).removeView(view);
        view.stopLoading();
        view.setWebChromeClient(null);
        view.setWebViewClient(new WebViewClient());
        view.destroy();
        view = null;
      }
    }
  }

  class Pointer extends View {
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    Path path = new Path();

    Pointer() {
      super(Engine.this);
      setVisibility(GONE);
    }

    @Override
    protected void onDraw(Canvas c) {
      c.save();
      c.translate(tab.x, tab.y);
      c.scale(dp(20) / 20f, dp(20) / 20f);
      path.reset();
      path.moveTo(0, 0);
      path.lineTo(1, 18);
      path.lineTo(5, 13);
      path.lineTo(9, 21);
      path.lineTo(13, 19);
      path.lineTo(9, 11);
      path.lineTo(16, 11);
      path.close();
      p.setColor(WHITE);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(2.5f);
      c.drawPath(path, p);
      p.setColor(INK);
      p.setStyle(Paint.Style.FILL);
      c.drawPath(path, p);
      c.restore();
    }
  }

  class Page extends WebView {
    final Tab owner;
    final String mobile;
    float downX, downY;
    boolean intercept, dragged, tapped;

    Page(Tab t) {
      super(Engine.this);
      owner = t;
      setVerticalScrollBarEnabled(false);
      mobile = getSettings().getUserAgentString();
      setWebViewClient(new Client(t));
      setWebChromeClient(new UIClient(t));
      setDownloadListener(
          (url, ua, d, m, n) -> {
            if (t == tab && !t.reader && t.archive.isEmpty()) {
              stop();
              download(url, ua, d, m, n);
            }
          });
      setFindListener(
          (at, total, done) -> {
            if (t == tab)
              findCount.setText(getString(R.string.matches, total == 0 ? 0 : at + 1, total));
          });
      setOnLongClickListener(
          v -> {
            HitTestResult hit = getHitTestResult();
            if (hit == null || !web(hit.getExtra())) return false;
            contextLink(hit.getExtra(), hit.getType() == HitTestResult.IMAGE_TYPE);
            return true;
          });
      getSettings().setSupportZoom(true);
      getSettings().setBuiltInZoomControls(true);
      getSettings().setDisplayZoomControls(false);
      getSettings().setUseWideViewPort(true);
      getSettings().setAllowContentAccess(false);
      getSettings().setAllowFileAccessFromFileURLs(false);
      getSettings().setAllowUniversalAccessFromFileURLs(false);
      getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
      getSettings().setGeolocationEnabled(false);
      getSettings().setMediaPlaybackRequiresUserGesture(true);
      getSettings().setSafeBrowsingEnabled(true);
      CookieManager.getInstance().setAcceptThirdPartyCookies(this, false);
    }

    void configure() {
      boolean local = !owner.archive.isEmpty(), safe = local || owner.reader;
      WebSettings s = getSettings();
      s.setAllowFileAccess(local);
      s.setBlockNetworkLoads(safe);
      s.setJavaScriptEnabled(!safe && prefs.getBoolean("js", true));
      s.setDomStorageEnabled(!safe);
      s.setCacheMode(
          pref("cache") || pref("low")
              ? WebSettings.LOAD_CACHE_ELSE_NETWORK
              : WebSettings.LOAD_DEFAULT);
      s.setLoadsImagesAutomatically(quality() != 0);
      s.setTextZoom(prefs.getInt("text", 100));
      s.setLoadWithOverviewMode(owner.desktop);
      s.setUserAgentString(
          owner.desktop
              ? mobile
                  .replaceFirst("\\(Linux[^)]*\\)", "(X11; Linux x86_64)")
                  .replace(" Mobile ", " ")
              : mobile);
      setInitialScale(0);
    }

    void railPosition() {
      if (tab == owner && !tab.start)
        rail.update(getScrollY(), getHeight(), computeVerticalScrollRange());
    }

    @Override
    protected void onScrollChanged(int l, int y, int old, int prev) {
      super.onScrollChanged(l, y, old, prev);
      railPosition();
    }

    @Override
    public boolean performClick() {
      if (owner.overview) {
        zoomAt(tapped ? downX : getWidth() / 2f, tapped ? downY : getHeight() / 2f);
        return true;
      }
      return super.performClick();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
        if (!synthetic) owner.pointer.setVisibility(GONE);
        downX = e.getX();
        downY = e.getY();
        dragged = false;
        intercept = owner.overview;
      }
      if (intercept) {
        if (e.getPointerCount() > 1) {
          intercept = false;
          owner.overview = false;
          update();
        }
        if (Math.hypot(e.getX() - downX, e.getY() - downY) > dp(8)) dragged = true;
        if (e.getActionMasked() == MotionEvent.ACTION_UP && !dragged) {
          e.setAction(MotionEvent.ACTION_CANCEL);
          super.onTouchEvent(e);
          tapped = true;
          performClick();
          tapped = false;
          return true;
        }
      }
      return super.onTouchEvent(e);
    }

    void pan(int dx, int dy) {
      int toX =
          Math.max(0, Math.min(getScrollX() + dx, computeHorizontalScrollRange() - getWidth()));
      int toY =
          Math.max(0, Math.min(getScrollY() + dy, computeVerticalScrollRange() - getHeight()));
      if (!prefs.getBoolean("smooth", true)) {
        scrollTo(toX, toY);
        return;
      }
      removeCallbacks(scrollStep);
      goalX = toX;
      goalY = toY;
      postOnAnimation(scrollStep);
    }

    int goalX, goalY;
    final Runnable scrollStep =
        new Runnable() {
          @Override
          public void run() {
            int x = goalX - getScrollX(), y = goalY - getScrollY();
            if (Math.abs(x) + Math.abs(y) < 5) {
              scrollTo(goalX, goalY);
              return;
            }
            int oldX = getScrollX(), oldY = getScrollY();
            scrollBy(Math.round(x * .38f), Math.round(y * .38f));
            if (oldX != getScrollX() || oldY != getScrollY()) postOnAnimation(this);
          }
        };
  }

  private class Client extends WebViewClient {
    final Tab t;

    Client(Tab owner) {
      t = owner;
    }

    @Override
    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
      String s = r.getUrl().toString();
      if (!web(s)) return true;
      if (!r.isForMainFrame()) return t.reader || !t.archive.isEmpty();
      if (t.reader || !t.archive.isEmpty()) {
        if (tab == t && r.hasGesture()) open(s);
        return true;
      }
      return false;
    }

    @Override
    public void onPageStarted(WebView v, String url, Bitmap icon) {
      if (v != t.view) return;
      clearNotice(t);
      if (!t.reader && t.archive.isEmpty() && web(url)) {
        t.url = url;
        t.name = "";
      }
      t.error = "";
      t.loading = true;
      t.progress = 4;
      t.overview = t.desktop;
      if (t == tab) update();
    }

    @Override
    public void onPageCommitVisible(WebView v, String url) {
      if (t.view == v
          && t.desktop
          && t.archive.isEmpty()
          && !t.reader
          && v.getSettings().getJavaScriptEnabled()) {
        v.evaluateJavascript(
            "(()=>{let m=document.querySelector('meta[name=viewport]');"
                + "if(m)m.content='width=980, user-scalable=yes, maximum-scale=8'})()",
            null);
      }
    }

    @Override
    public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
      if (t.view == v && !t.reader && t.archive.isEmpty() && web(url)) {
        t.url = url;
        if (t == tab) update();
      }
    }

    @Override
    public void onPageFinished(WebView v, String url) {
      if (t.view != v) return;
      t.loading = false;
      t.progress = 100;
      if (t.error.isEmpty() && t.archive.isEmpty() && web(t.url)) {
        if (!t.reader && web(url) && url.equals(v.getUrl())) {
          v.getSettings()
              .setCacheMode(
                  pref("cache") || pref("low")
                      ? WebSettings.LOAD_CACHE_ELSE_NETWORK
                      : WebSettings.LOAD_DEFAULT);
          t.url = url;
          if (v.getTitle() != null) t.name = v.getTitle();
          if (quality() > 0 && quality() < 3 && v.getSettings().getJavaScriptEnabled())
            v.evaluateJavascript(Reader.reduce(quality()), null);
        }
        if (!t.name.isEmpty() || t.reader)
          db.put(0, VISIT, t.name.isEmpty() ? t.url : t.name, t.url, "");
      }
      if (t == tab) {
        t.view.railPosition();
        update();
      }
    }

    @Override
    public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
      h.cancel();
      if (v == t.view && e.getUrl().equals(t.url))
        failed(t, "Certificate validation failed. The connection was cancelled.");
    }

    @Override
    public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
      if (v == t.view && req.isForMainFrame()) failed(t, err.getDescription().toString());
    }

    @Override
    public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
      t.free();
      t.start = true;
      if (tab == t) {
        home();
        note("Page closed by Android. Reopen from History.");
      }
      return true;
    }
  }

  private class UIClient extends WebChromeClient {
    final Tab t;

    UIClient(Tab tab) {
      t = tab;
    }

    @Override
    public void onProgressChanged(WebView v, int p) {
      if (t.view != v) return;
      t.progress = p;
      if (p == 100) t.loading = false;
      if (t == tab) update();
    }

    @Override
    public void onReceivedTitle(WebView v, String s) {
      if (v == t.view && !t.reader && t.archive.isEmpty() && s != null) {
        t.name = s.substring(0, Math.min(512, s.length()));
        if (t == tab) update();
      }
    }

    @Override
    public void onPermissionRequest(PermissionRequest req) {
      req.deny();
    }

    @Override
    public void onGeolocationPermissionsShowPrompt(
        String origin, GeolocationPermissions.Callback cb) {
      cb.invoke(origin, false, false);
    }

    @Override
    public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
      if (t != tab || t.reader || !t.archive.isEmpty() || upload != null) return false;
      Intent intent =
          new Intent(Intent.ACTION_OPEN_DOCUMENT)
              .addCategory(Intent.CATEGORY_OPENABLE)
              .setType("*/*");
      intent.putExtra(
          Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
      try {
        upload = cb;
        startActivityForResult(intent, 17);
        return true;
      } catch (ActivityNotFoundException e) {
        upload = null;
        note("No document picker installed");
        return false;
      }
    }
  }

  @Override
  protected void onActivityResult(int code, int result, Intent data) {
    super.onActivityResult(code, result, data);
    if (code == 17 && upload != null) {
      ArrayList<Uri> chosen = new ArrayList<>();
      if (result == RESULT_OK && data != null) {
        if (data.getClipData() != null) {
          for (int i = 0; i < data.getClipData().getItemCount(); i++)
            chosen.add(data.getClipData().getItemAt(i).getUri());
        } else chosen.add(data.getData());
      }
      chosen.removeIf(u -> u == null || !"content".equals(u.getScheme()));
      upload.onReceiveValue(chosen.isEmpty() ? null : chosen.toArray(new Uri[0]));
      upload = null;
    }
  }

  private View failureView;

  void clearNotice(Tab t) {
    if (t == tab && failureView != null) {
      pages.removeView(failureView);
      failureView = null;
    }
  }

  void showError() {
    clearNotice(tab);
    LinearLayout error = box(false);
    error.setGravity(Gravity.TOP);
    error.setBackgroundColor(WHITE);
    error.setClickable(true);
    TextView head = label("Connection failed", 17, RED, true);
    head.setBackground(steel());
    head.setPadding(dp(6), 0, 0, 0);
    error.addView(head, MATCH, dp(34));
    TextView message = label(tab.error + "\n\n" + tab.url, 16, INK, false);
    message.setSingleLine(false);
    message.setMaxLines(7);
    message.setPadding(dp(8), dp(10), dp(8), dp(10));
    error.addView(message, MATCH, WRAP);
    LinearLayout actions = box(true);
    actions.addView(
        key(
            "Retry",
            false,
            () -> {
              if (!tab.archive.isEmpty()) refresh();
              else open(tab.url, tab.reader, false);
            }),
        weight());
    actions.addView(key("Start Page", false, this::home), weight());
    error.addView(actions, MATCH, dp(38));
    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(WHITE);
    scroll.addView(error, MATCH, WRAP);
    failureView = scroll;
    pages.addView(scroll, MATCH, MATCH);
  }

  void failed(Tab t, String reason) {
    t.loading = false;
    t.progress = 100;
    t.error = reason;
    if (t == tab && !t.start) {
      update();
      showError();
    }
  }

  boolean pref(String name) {
    return prefs.getBoolean(name, false);
  }

  int quality() {
    return pref("low") ? 0 : prefs.getInt("quality", 3);
  }

  boolean browsing() {
    return tab != null && !tab.start && tab.view != null;
  }

  void switchTo(Tab t) {
    endFind();
    dismiss();
    if (tab != null && tab.view != null) tab.view.onPause();
    tab = t;
    if (t.start) home();
    else attach();
  }

  void attach() {
    pages.removeAllViews();
    tab.start = false;
    if (tab.view == null) {
      tab.pointer = new Pointer();
      tab.view = new Page(tab);
      tab.view.configure();
    }
    pages.addView(tab.view, MATCH, MATCH);
    pages.addView(tab.pointer, MATCH, MATCH);
    tab.view.onResume();
    tab.view.post(tab.view::railPosition);
    update();
    if (!tab.error.isEmpty()) showError();
  }

  void newTab(String url) {
    if (tabs.size() >= 8) {
      note("Close a tab first (8 open)");
      return;
    }
    Tab t = new Tab();
    tabs.add(t);
    switchTo(t);
    if (!url.isEmpty()) open(url);
  }

  void closeTab(Tab t) {
    int pos = tabs.indexOf(t);
    tabs.remove(t);
    t.free();
    if (tabs.isEmpty()) newTab("");
    else switchTo(t == tab ? tabs.get(Math.min(pos, tabs.size() - 1)) : tab);
  }

  void open(String url) {
    if (!web(url)) {
      note("Enter an HTTP or HTTPS address");
      return;
    }
    open(url, pref("proxy") && url.startsWith("https://"), true);
  }

  void open(String url, boolean via, boolean record) {
    endFind();
    dismiss();
    hideKeyboard();
    Tab t = tab;
    if (t.view != null) t.view.stopLoading();
    clearNotice(t);
    if (record && (t.reader || via) && !t.url.isEmpty() && !url.equals(t.url)) {
      if (t.trail.size() >= 30) t.trail.removeLast();
      t.trail.push(t.url);
    }
    if (!t.archive.isEmpty() || t.reader || via) t.free();
    t.archive = "";
    t.reader = via;
    t.url = url;
    t.name = "";
    t.error = "";
    t.loading = true;
    t.progress = 3;
    t.overview = t.desktop;
    int token = ++t.ticket;
    attach();
    t.pointer.setVisibility(View.GONE);
    if (!via) {
      t.trail.clear();
      t.view.loadUrl(url);
      return;
    }
    String server = prefs.getString("endpoint", "");
    int q = quality();
    worker.execute(
        () -> {
          try {
            Reader.Result result = Reader.fetch(server, url, q);
            runOnUiThread(
                () -> {
                  if (isDestroyed() || t.ticket != token) return;
                  t.name = result.name;
                  prefs
                      .edit()
                      .putLong("original", prefs.getLong("original", 0) + result.original)
                      .putLong("packed", prefs.getLong("packed", 0) + result.packed)
                      .apply();
                  t.view.loadDataWithBaseURL(
                      "https://pocket.invalid/", result.html, "text/html", "UTF-8", null);
                });
          } catch (Exception e) {
            runOnUiThread(
                () -> {
                  if (!isDestroyed() && t.ticket == token)
                    failed(t, "Compression failed. Use Open direct in Page menu.");
                });
          }
        });
  }

  void refresh() {
    if (!browsing()) return;
    if (tab.reader) open(tab.url, true, false);
    else if (!tab.archive.isEmpty()) tab.view.reload();
    else {
      tab.view.getSettings().setCacheMode(WebSettings.LOAD_NO_CACHE);
      tab.view.reload();
    }
  }

  void stop() {
    if (!browsing()) return;
    tab.ticket++;
    tab.view.stopLoading();
    tab.loading = false;
    tab.progress = 100;
    update();
  }

  void earlier() {
    if (tab.loading) {
      stop();
      return;
    }
    if (!tab.trail.isEmpty() && tab.reader) {
      String previous = tab.trail.pop();
      open(previous, pref("proxy") && previous.startsWith("https://"), false);
      return;
    }
    if (!tab.reader && tab.archive.isEmpty() && tab.view.canGoBack()) {
      tab.error = "";
      clearNotice(tab);
      tab.view.goBack();
    } else home();
  }

  void zoomAt(float x, float y) {
    if (!browsing()) return;
    Page v = tab.view;
    float old = v.getScale();
    float scale = Math.max(1.65f, getResources().getDisplayMetrics().density / old);
    int px = (int) (x + v.getScrollX()), py = (int) (y + v.getScrollY());
    tab.overview = false;
    v.zoomBy(Math.min(8, scale));
    v.postDelayed(
        () -> {
          if (v != tab.view) return;
          float f = v.getScale() / old;
          v.scrollTo(Math.max(0, (int) (px * f - x)), Math.max(0, (int) (py * f - y)));
        },
        300);
    update();
  }

  void zoomToggle() {
    if (!browsing()) return;
    Page v = tab.view;
    if (tab.overview) zoomAt(v.getWidth() / 2f, v.getHeight() / 2f);
    else {
      v.zoomBy(.12f);
      tab.overview = true;
      update();
    }
  }

  void movePoint(int d, boolean big) {
    if (!browsing()) return;
    Page v = tab.view;
    int dx = d == 4 ? -1 : d == 6 ? 1 : 0, dy = d == 2 ? -1 : d == 8 ? 1 : 0;
    if (big) {
      v.pan(dx * v.getWidth() * 4 / 5, dy * v.getHeight() * 4 / 5);
      return;
    }
    if (tab.pointer.getVisibility() != View.VISIBLE) {
      tab.x = v.getWidth() / 2;
      tab.y = v.getHeight() / 2;
      tab.pointer.setVisibility(View.VISIBLE);
    }
    int x = tab.x + dp(14) * dx, y = tab.y + dp(14) * dy;
    tab.x = Math.max(2, Math.min(v.getWidth() - 4, x));
    tab.y = Math.max(2, Math.min(v.getHeight() - 4, y));
    if (x != tab.x || y != tab.y) v.pan(dx * dp(48), dy * dp(48));
    tab.pointer.invalidate();
    update();
  }

  void clickPoint() {
    if (tab.pointer.getVisibility() != View.VISIBLE) {
      if (tab.overview) zoomToggle();
      else pageOptions();
      return;
    }
    long now = SystemClock.uptimeMillis();
    synthetic = true;
    for (int i = 0; i < 2; i++) {
      MotionEvent e = MotionEvent.obtain(now, now + i * 30L, i, tab.x, tab.y, 0);
      tab.view.dispatchTouchEvent(e);
      e.recycle();
    }
    synthetic = false;
  }

  @Override
  boolean editing() {
    return super.editing() || (stack.isEmpty() && browsing() && tab.view.onCheckIsTextEditor());
  }

  @Override
  void findText(String s, int dir) {
    if (!browsing()) return;
    if (dir != 0) tab.view.findNext(dir > 0);
    else if (s.isEmpty()) {
      tab.view.clearMatches();
      findCount.setText("0/0");
    } else tab.view.findAllAsync(s);
  }

  void save() {
    dismiss();
    Tab t = tab;
    if (t.loading || !t.error.isEmpty()) {
      note("Wait for a page to finish loading");
      return;
    }
    String name = t.caption(), url = t.url;
    File file = new File(getFilesDir(), UUID.randomUUID() + ".mht");
    t.view.saveWebArchive(
        file.getAbsolutePath(),
        false,
        path -> {
          if (isDestroyed()) return;
          if (path == null || file.length() == 0) {
            note("Unable to save this page");
            return;
          }
          db.put(0, SAVED, name, url, file.getName());
          note("Saved for offline reading");
        });
  }

  void offline(Item row) {
    File file = new File(getFilesDir(), row.data);
    if (!file.isFile()) {
      note("Saved file is missing");
      return;
    }
    dismiss();
    endFind();
    tab.free();
    tab.reader = false;
    tab.archive = row.data;
    tab.name = row.name;
    tab.url = row.url;
    tab.trail.clear();
    tab.error = "";
    tab.loading = true;
    tab.progress = 1;
    attach();
    tab.view.loadUrl(Uri.fromFile(file).toString());
  }

  void traffic() {
    int uid = android.os.Process.myUid();
    long down = TrafficStats.getUidRxBytes(uid), up = TrafficStats.getUidTxBytes(uid);
    if (rx >= 0 && down >= rx && tx >= 0 && up >= tx)
      prefs
          .edit()
          .putLong("down", prefs.getLong("down", 0) + down - rx)
          .putLong("up", prefs.getLong("up", 0) + up - tx)
          .apply();
    rx = down;
    tx = up;
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (browsing()) tab.view.onResume();
    if (prefs != null) traffic();
  }

  @Override
  protected void onPause() {
    if (browsing()) tab.view.onPause();
    if (prefs != null) traffic();
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    if (upload != null) upload.onReceiveValue(null);
    for (Tab t : tabs) t.free();
    worker.shutdownNow();
    if (db != null) db.close();
    super.onDestroy();
  }
}
