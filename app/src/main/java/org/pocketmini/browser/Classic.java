package org.pocketmini.browser;

import static android.view.Gravity.*;
import static android.view.ViewGroup.LayoutParams.*;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;

abstract class Classic extends Activity {
  static final int INK = 0xff101010,
      BLUE = 0xff004fc0,
      GRAY = 0xff686868,
      WHITE = 0xffffffff,
      RED = 0xff970408;
  static final int MATCH = MATCH_PARENT, WRAP = WRAP_CONTENT;

  int dp(float n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  static LinearLayout.LayoutParams weight() {
    return new LinearLayout.LayoutParams(0, MATCH, 1);
  }

  LinearLayout box(boolean horizontal) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    l.setGravity(CENTER_VERTICAL);
    return l;
  }

  GradientDrawable gradient(int... colors) {
    return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors);
  }

  Drawable steel() {
    return gradient(WHITE, 0xfff5f5f6, 0xffe3e3e6, 0xffc4c4c7);
  }

  Drawable ruby() {
    return gradient(0xfff76060, 0xffae0100, 0xff980000, 0xffac0000, 0xffce0404);
  }

  Drawable hilite() {
    GradientDrawable d = gradient(0xff6698e5, 0xff2863bd, 0xff114998);
    d.setStroke(1, 0xff0c377f);
    return d;
  }

  StateListDrawable keyFace(boolean red) {
    StateListDrawable s = new StateListDrawable();
    s.addState(new int[] {android.R.attr.state_pressed}, hilite());
    s.addState(new int[] {}, red ? ruby() : steel());
    return s;
  }

  TextView label(String value, int size, int color, boolean bold) {
    TextView t = new TextView(this);
    t.setText(value);
    t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
    t.setTextColor(color);
    t.setIncludeFontPadding(false);
    t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
    t.setGravity(START | CENTER_VERTICAL);
    t.setSingleLine();
    t.setEllipsize(TextUtils.TruncateAt.END);
    return t;
  }

  TextView key(String name, boolean red, Runnable action) {
    TextView t = label(name, red ? 17 : 16, red ? WHITE : INK, red);
    t.setGravity(CENTER);
    t.setBackground(keyFace(red));
    if (red) t.setShadowLayer(1, 0, 1, 0xff550000);
    t.setOnClickListener(v -> action.run());
    return t;
  }

  View rule(int color) {
    View v = new View(this);
    v.setBackgroundColor(color);
    return v;
  }

  ImageView icon(String type) {
    ImageView i = new ImageView(this);
    i.setImageDrawable(new Glyph(type));
    return i;
  }

  /** Pixel-scale glyphs drawn from small primitives so the APK carries no image library. */
  static class Glyph extends Drawable {
    final String type;
    final Paint p = new Paint();
    Canvas c;

    Glyph(String type) {
      this.type = type;
    }

    void box(int color, float l, float t, float r, float b) {
      p.setColor(color);
      c.drawRect(l, t, r, b, p);
    }

    void dot(int color, float x, float y, float r) {
      p.setColor(color);
      c.drawCircle(x, y, r, p);
    }

    void line(int color, float width, float x, float y, float x2, float y2) {
      p.setColor(color);
      p.setStrokeWidth(width);
      c.drawLine(x, y, x2, y2, p);
    }

    void letter(String s, int color, float size, float x, float y, boolean serif) {
      p.setColor(color);
      p.setTextSize(size);
      p.setTypeface(Typeface.create(serif ? "serif" : "sans-serif", Typeface.BOLD));
      p.setTextAlign(Paint.Align.CENTER);
      c.drawText(s, x, y, p);
    }

    void poly(int color, float... pts) {
      Path path = new Path();
      path.moveTo(pts[0], pts[1]);
      for (int i = 2; i < pts.length; i += 2) path.lineTo(pts[i], pts[i + 1]);
      path.close();
      p.setColor(color);
      c.drawPath(path, p);
    }

    @Override
    public void draw(Canvas canvas) {
      c = canvas;
      c.save();
      Rect b = getBounds();
      c.translate(b.left, b.top);
      c.scale(b.width() / 20f, b.height() / 20f);
      p.setAntiAlias(true);
      int navy = 0xff1c4a88, gold = 0xfff8b300, red = 0xffce0812, green = 0xff51ac3b;
      switch (type) {
        case "p":
          p.setTextSkewX(-.2f);
          letter("P", 0xff790008, 21, 9, 19, false);
          letter("P", 0xffe2080c, 21, 9, 18, false);
          p.setTextSkewX(0);
          break;
        case "www":
          poly(0xff878b95, 3, 1, 12, 1, 17, 6, 17, 19, 3, 19);
          poly(WHITE, 4, 2, 11, 2, 11, 7, 16, 7, 16, 18, 4, 18);
          poly(0xffcdcedb, 12, 2, 16, 6, 12, 6);
          break;
        case "google":
          box(0xff204ba2, 1, 1, 19, 19);
          box(WHITE, 2, 2, 18, 18);
          box(0xffd44b25, 14, 15, 19, 19);
          box(green, 1, 1, 5, 5);
          box(gold, 1, 15, 5, 19);
          letter("G", 0xff164cd0, 16, 10, 16, true);
          break;
        case "wiki":
          letter("W", INK, 17, 10, 16, true);
          break;
        case "bbc":
          for (int i = 0; i < 3; i++) {
            box(INK, i * 7, 6, i * 7 + 6, 14);
            letter(i == 2 ? "C" : "B", WHITE, 7, i * 7 + 3, 12.5f, false);
          }
          break;
        case "video":
          box(0xff9e0000, 1, 4, 19, 17);
          box(red, 1, 4, 19, 15);
          box(0xffff6354, 2, 5, 18, 8);
          poly(WHITE, 8, 6, 8, 14, 14, 10);
          break;
        case "mail":
          box(0xffb8b8b8, 1, 4, 19, 17);
          box(WHITE, 2, 5, 18, 15);
          line(red, 2, 2, 5, 10, 12);
          line(red, 2, 10, 12, 18, 5);
          box(red, 1, 5, 3, 16);
          box(red, 17, 5, 19, 16);
          break;
        case "yahoo":
          letter("Y!", 0xff69169a, 15, 10, 15, true);
          break;
        case "reddit":
          dot(0xfff1550c, 10, 10, 9);
          dot(WHITE, 10, 11, 6);
          dot(red, 8, 10, 1);
          dot(red, 12, 10, 1);
          line(INK, 1, 8, 14, 12, 14);
          break;
        case "archive":
          poly(INK, 1, 6, 10, 1, 19, 6);
          for (int i = 3; i < 18; i += 4) box(INK, i, 7, i + 2, 16);
          box(INK, 1, 17, 19, 19);
          break;
        case "feed":
          box(0xffd65900, 1, 1, 19, 19);
          box(0xffff8c10, 2, 2, 18, 17);
          dot(WHITE, 6, 14, 2);
          p.setStyle(Paint.Style.STROKE);
          p.setStrokeWidth(2);
          c.drawArc(-2, 8, 12, 22, -90, 90, false, p);
          c.drawArc(-6, 4, 16, 26, -90, 90, false, p);
          p.setStyle(Paint.Style.FILL);
          break;
        case "star":
          for (int color : new int[] {0xffad6800, 0xffffc82b}) {
            poly(color, 10, 1, 13, 7, 20, 8, 15, 13, 16, 19, 10, 16, 4, 19, 5, 13, 0, 8, 7, 7);
            c.translate(0, -1);
          }
          break;
        case "time":
          dot(navy, 10, 10, 9);
          dot(0xffb5cfee, 10, 10, 8);
          dot(WHITE, 10, 10, 7);
          line(INK, 1.6f, 10, 4, 10, 11);
          line(INK, 1.6f, 10, 10, 14, 13);
          break;
        case "home":
          box(0xffab7940, 4, 9, 16, 18);
          box(0xffffe0a4, 5, 9, 15, 17);
          box(navy, 9, 12, 12, 18);
          poly(red, 0, 10, 10, 1, 20, 10, 16, 10, 10, 5, 4, 10);
          break;
        case "save":
          box(navy, 2, 2, 18, 18);
          box(0xffc3d9ed, 5, 2, 15, 9);
          box(WHITE, 5, 11, 15, 17);
          box(navy, 11, 3, 13, 8);
          break;
        case "down":
          box(0xff287214, 8, 1, 13, 11);
          poly(green, 2, 9, 18, 9, 10, 17);
          box(GRAY, 2, 18, 18, 20);
          break;
        case "tabs":
          box(navy, 1, 2, 15, 15);
          box(WHITE, 2, 5, 14, 14);
          box(BLUE, 5, 6, 19, 18);
          box(0xffc7dfff, 6, 9, 18, 17);
          break;
        case "plus":
          box(0xff428813, 8, 2, 12, 18);
          box(0xff428813, 2, 8, 18, 12);
          break;
        case "remove":
        case "exit":
          line(red, 3, 4, 4, 16, 16);
          line(red, 3, 4, 16, 16, 4);
          break;
        case "find":
          line(0xff70443a, 3, 11, 11, 18, 18);
          dot(navy, 8, 8, 7);
          dot(0xffbfeeff, 8, 8, 5);
          dot(WHITE, 6, 6, 2);
          break;
        case "tool":
          line(GRAY, 4, 4, 17, 14, 7);
          dot(GRAY, 14, 6, 5);
          dot(WHITE, 16, 4, 3);
          dot(INK, 4, 17, 1);
          break;
        case "edit":
          line(0xff9e5e11, 5, 5, 15, 16, 4);
          line(gold, 3, 4, 15, 15, 4);
          poly(INK, 2, 18, 3, 13, 7, 17);
          break;
        case "help":
          dot(navy, 10, 10, 9);
          dot(BLUE, 10, 9, 8);
          letter("?", WHITE, 15, 10, 15, false);
          break;
        case "lock":
          dot(GRAY, 10, 7, 6);
          dot(WHITE, 10, 7, 3);
          box(0xffaa6801, 3, 8, 17, 19);
          box(0xffffcf40, 4, 9, 16, 17);
          box(INK, 9, 11, 11, 16);
          break;
        case "next":
          poly(navy, 6, 3, 16, 10, 6, 17);
          break;
        case "back":
          poly(navy, 14, 3, 4, 10, 14, 17);
          break;
        case "arrow":
          poly(INK, 4, 7, 16, 7, 10, 14);
          break;
        default:
          dot(navy, 10, 10, 9);
          dot(0xff3795d9, 10, 9, 8);
          dot(0xff9adbf0, 8, 6, 4);
          poly(0xff4aaf40, 4, 5, 8, 6, 7, 10, 12, 12, 9, 17, 6, 12, 3, 11);
          poly(0xff5fc24b, 12, 4, 17, 7, 14, 12, 11, 10);
      }
      c.restore();
      c = null;
    }

    @Override
    public int getOpacity() {
      return PixelFormat.TRANSLUCENT;
    }

    @Override
    public void setAlpha(int a) {}

    @Override
    public void setColorFilter(ColorFilter f) {}
  }

  static String siteIcon(String url) {
    String[] types = {
      "google", "wiki", "bbc", "video", "mail", "yahoo", "reddit", "archive", "plus"
    };
    for (int i = 0; i < Library.URL.length; i++) if (url.equals(Library.URL[i])) return types[i];
    return "globe";
  }

  class Rail extends View {
    float start, size = 1;
    final Paint p = new Paint();

    Rail() {
      super(Classic.this);
      setBackground(gradient(0xff730002, 0xffcb0300, 0xffae0000));
    }

    void update(int y, int viewport, int height) {
      size = height <= 0 ? 1 : Math.min(1, (float) viewport / height);
      start = Math.max(0, Math.min(1 - size, (float) y / Math.max(height, 1)));
      invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
      int w = getWidth(), h = getHeight();
      p.setColor(0xff600000);
      c.drawRect(0, 0, 1, h, p);
      p.setColor(0xffff6e69);
      c.drawRect(w - 1, 0, w, h, p);
      if (size >= 1) return;
      int top = Math.min(h - dp(8), Math.round(start * h)),
          bottom = Math.max(top + dp(8), Math.round((start + size) * h));
      p.setColor(0xff470000);
      c.drawRect(0, top, w, bottom, p);
      p.setColor(WHITE);
      c.drawRect(1, top + 1, w - 1, bottom - 1, p);
      p.setColor(0xffb1b1b1);
      c.drawRect(w / 2f, top + 2, w - 1, bottom - 1, p);
    }
  }
}
