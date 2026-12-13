package org.pocketmini.browser;

import static org.pocketmini.browser.Library.*;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;

/** Run only on a disposable emulator profile. No Internet or third-party test kit needed. */
public final class BrowserChecks extends Instrumentation {
  Browser b;
  String base;
  ServerSocket fixture;
  final StringBuilder report = new StringBuilder();
  volatile boolean closed;
  final AtomicInteger slowRequests = new AtomicInteger();

  @Override
  public void onCreate(Bundle args) {
    super.onCreate(args);
    start();
  }

  void log(String msg) {
    report.append(msg).append('\n');
    Bundle e = new Bundle();
    e.putString("stream", msg + "\n");
    sendStatus(1, e);
  }

  void ui(Runnable r) {
    AtomicReference<Throwable> err = new AtomicReference<>();
    runOnMainSync(
        () -> {
          try {
            r.run();
          } catch (Throwable t) {
            err.set(t);
          }
        });
    if (err.get() != null) throw new AssertionError(err.get());
  }

  void check(String message, BooleanSupplier cond) {
    AtomicBoolean result = new AtomicBoolean();
    ui(() -> result.set(cond.getAsBoolean()));
    if (!result.get()) throw new AssertionError(message);
    log("PASS " + message);
  }

  void await(String name, BooleanSupplier cond) {
    long until = SystemClock.elapsedRealtime() + 60000;
    AtomicBoolean ok = new AtomicBoolean();
    while (SystemClock.elapsedRealtime() < until) {
      ui(() -> ok.set(cond.getAsBoolean()));
      if (ok.get()) {
        log("PASS " + name);
        return;
      }
      SystemClock.sleep(250);
    }
    ui(() -> log("State " + b.tab.caption() + " (" + b.tab.error + ") progress " + b.tab.progress));
    throw new AssertionError("Timed out: " + name);
  }

  void serve(Socket socket) {
    try (Socket s = socket) {
      String line = new BufferedReader(new InputStreamReader(s.getInputStream())).readLine();
      if (line == null) return;
      boolean slow = line.contains("/slow"), second = line.contains("/second");
      if (slow) {
        slowRequests.incrementAndGet();
        SystemClock.sleep(5000);
      }
      String html =
          "<!doctype html><html><head><title>"
              + (second ? "Second" : slow ? "Slow" : "Fixture")
              + "</title><meta name='viewport' content='width=980'></head><body><a"
              + " href='/second'>Follow</a><p>needle and needle</p><div"
              + " style='height:2400px'>Offline specimen</div><script>document.title+='"
              + " JS'</script></body></html>";
      byte[] data = html.getBytes(StandardCharsets.UTF_8);
      OutputStream out = s.getOutputStream();
      out.write(
          ("HTTP/1.1 200 OK\r\n"
               + "Content-Type: text/html; charset=utf-8\r\n"
               + "Cache-Control: no-store\r\n"
               + "Content-Length: "
                  + data.length
                  + "\r\nConnection: close\r\n\r\n")
              .getBytes(StandardCharsets.US_ASCII));
      out.write(data);
      out.flush();
    } catch (IOException ignored) {
    }
  }

  void startFixture() throws Exception {
    fixture = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
    base = "http://127.0.0.1:" + fixture.getLocalPort();
    new Thread(
            () -> {
              while (!closed)
                try {
                  Socket s = fixture.accept();
                  new Thread(() -> serve(s)).start();
                } catch (IOException e) {
                  break;
                }
            })
        .start();
  }

  void runChecks() throws Exception {
    startFixture();
    Intent i = new Intent(getTargetContext(), Browser.class);
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    b = (Browser) startActivitySync(i);
    await("start page", () -> b.rows.size() >= 16 && b.stage.getHeight() > 0);
    check("no eager WebView", () -> b.tab.view == null);
    check(
        "web schemes",
        () ->
            web("https://example.com")
                && !web("javascript:alert(1)")
                && !web("file:///a")
                && !web("https://login@example.org/"));
    ui(() -> b.left.performClick());
    check("menu", () -> b.stack.peek().caption.equals("Menu"));
    ui(
        () -> {
          b.direction(8);
          b.center();
        });
    check("search popup", () -> b.stack.peek().first != null);
    ui(
        () -> {
          b.dismiss();
          b.number("9");
        });
    check("Speed Dial edit", () -> b.stack.peek().caption.equals("Speed Dial 9"));
    ui(
        () -> {
          Chrome.Panel p = b.stack.peek();
          p.first.setText("Local test");
          ((EditText) p.items.getChildAt(1)).setText(base + "/slow");
          p.select();
          b.number("9");
        });
    await("slow request", () -> slowRequests.get() > 0);
    check("loading and stop", () -> b.tab.loading && b.right.getText().toString().equals("Stop"));
    ui(() -> b.right.performClick());
    check("cancel load", () -> !b.tab.loading);
    ui(
        () -> {
          b.address();
          b.stack.peek().first.setText(base + "/first");
          b.stack.peek().select();
        });
    await("JavaScript title", () -> b.tab.name.equals("Fixture JS") && !b.tab.loading);
    await(
        "record history",
        () -> b.db.list(VISIT).stream().anyMatch(r -> r.url.equals(base + "/first")));
    ui(
        () -> {
          b.addMark();
          b.stack.peek().select();
        });
    check("bookmark", () -> b.db.list(MARK).stream().anyMatch(r -> r.url.equals(base + "/first")));
    ui(() -> b.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)));
    check("directional pointer", () -> b.tab.pointer.getVisibility() == View.VISIBLE);
    ui(() -> b.number("8"));
    await("smooth scroll", () -> b.tab.view.getScrollY() > 0);
    ui(
        () -> {
          b.startFind();
          b.match.setText("needle");
        });
    await("find two matches", () -> b.findCount.getText().toString().endsWith("/2"));
    ui(
        () -> {
          b.endFind();
          b.save();
        });
    await(
        "archive created",
        () -> b.db.list(SAVED).stream().anyMatch(r -> r.url.equals(base + "/first")));
    ui(() -> b.open(base + "/second"));
    await("next page", () -> b.tab.name.equals("Second JS") && !b.tab.loading);
    ui(() -> b.earlier());
    await(
        "back",
        () -> b.tab.name.equals("Fixture JS") && b.tab.view.canGoForward() && !b.tab.loading);
    ui(() -> b.newTab(base + "/second"));
    await(
        "second tab", () -> b.tabs.size() == 2 && b.tab.name.equals("Second JS") && !b.tab.loading);
    ui(() -> b.closeTab(b.tab));
    check("restore tab", () -> b.tabs.size() == 1 && b.tab.name.equals("Fixture JS"));
    ui(
        () -> {
          b.mode();
        });
    await(
        "desktop mode",
        () ->
            b.tab.desktop
                && b.tab.overview
                && !b.tab.loading
                && b.tab.view.getSettings().getUserAgentString().contains("X11"));
    ui(
        () -> {
          long now = SystemClock.uptimeMillis();
          for (int action = 0; action <= 1; action++) {
            MotionEvent event = MotionEvent.obtain(now, now + 30 * action, action, 100, 90, 0);
            b.tab.view.dispatchTouchEvent(event);
            event.recycle();
          }
        });
    check("zoom selection", () -> !b.tab.overview);
    ui(
        () -> {
          b.download(base + "/file.txt", null, "", "text/plain", 100);
          b.stack.peek().select();
        });
    await("download queued", () -> !b.db.list(DOWNLOAD).isEmpty());
    ui(
        () -> {
          b.downloads();
          if (b.stack.peek().options.size() < 3) throw new AssertionError("Missing download row");
          b.dismiss();
        });
    log("PASS download manager listing");
    ui(
        () -> {
          b.toggle("pad");
          b.applyScreen();
          b.toggleFull();
        });
    check(
        "keypad and full screen",
        () ->
            b.full && b.pad.getVisibility() == View.VISIBLE && b.top.getVisibility() == View.GONE);
    ui(
        () -> {
          b.toggleFull();
          b.toggle("pad");
          b.applyScreen();
          b.open(base + "/slow");
        });
    await("delayed response completes", () -> b.tab.name.equals("Slow JS") && !b.tab.loading);
    closed = true;
    fixture.close();
    ui(() -> b.offline(b.db.list(SAVED).get(0)));
    await(
        "offline read without server",
        () ->
            !b.tab.loading
                && b.tab.error.isEmpty()
                && b.tab.view.getContentHeight() > 1000
                && !b.tab.view.getSettings().getJavaScriptEnabled());
    ui(
        () -> {
          b.home();
          b.settings();
          b.change("low", true);
        });
    check(
        "low bandwidth",
        () ->
            !b.tab.view.getSettings().getLoadsImagesAutomatically()
                && b.tab.view.getSettings().getCacheMode()
                    == android.webkit.WebSettings.LOAD_CACHE_ELSE_NETWORK);
    ui(
        () -> {
          b.change("low", false);
          b.dismiss();
          b.tab.free();
          b.home();
        });
  }

  @Override
  public void onStart() {
    Bundle res = new Bundle();
    int status = Activity.RESULT_OK;
    try {
      runChecks();
      log("ALL PASSED");
    } catch (Throwable t) {
      log("FAIL " + android.util.Log.getStackTraceString(t));
      status = Activity.RESULT_CANCELED;
    } finally {
      closed = true;
      try {
        if (fixture != null) fixture.close();
      } catch (Exception ignored) {
      }
      if (b != null)
        ui(
            () -> {
              b.db.put(9, DIAL, "", "", "");
              for (int kind : new int[] {VISIT, MARK, SAVED, DOWNLOAD})
                for (Item r : b.db.list(kind))
                  if (r.url.startsWith(base + "/")) {
                    if (kind == DOWNLOAD)
                      b.getSystemService(DownloadManager.class).remove(Long.parseLong(r.data));
                    if (kind == SAVED) new File(b.getFilesDir(), r.data).delete();
                    b.db.remove(r);
                  }
              b.finish();
            });
      res.putString("stream", report.toString());
      finish(status, res);
    }
  }
}
