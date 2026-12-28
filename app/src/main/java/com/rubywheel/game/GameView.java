package com.rubywheel.game;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.view.*;

public class GameView extends View {
  static { System.loadLibrary("game"); }
  static native int type(int seg);
  static native int percent(long day, int t);
  static native int spin(long day);
  static native long payout(int t, long bet);

  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
  final SharedPreferences sp;
  final long opened = android.os.SystemClock.elapsedRealtime();
  final int[] CHIP = {10000, 50000, 100000, 500000, 1000000};
  final String[] CL = {"10K", "50K", "100K", "500K", "1M"};
  long[] bet = new long[3], last = new long[3];
  long coins, rounds, start = -1, staked, won;
  int chip = 0, seg = 0, panel = 0, lastSec = -1, el = 0;
  float rot = 0, from = 0, to = 0, s, ox, oy;
  boolean mute, spinning, spun;
  String past, report;
  Bitmap gem, load, board, disc, h0, h1, h2;
  Bitmap img(int id) { return BitmapFactory.decodeResource(getResources(), id); }
  void pic(Canvas c, Bitmap b, float l, float t, float r, float bt) {
    p.setShader(null); p.setColor(-1); p.setFilterBitmap(true);
    c.drawBitmap(b, null, new RectF(l, t, r, bt), p);
  }
  void toast(String m) { android.widget.Toast.makeText(getContext(), m, 0).show(); }
  int lastTick = -1;
  long winAt = 0;
  void ruby(Canvas c, float x, float y, float r) {
    p.setShader(null); p.setColor(-1); p.setFilterBitmap(true);
    c.drawBitmap(gem, null, new RectF(x - r, y - r, x + r, y + r), p);
  }
  void buzz(int ms) {
    ((android.os.Vibrator) getContext().getSystemService(Context.VIBRATOR_SERVICE)).vibrate(ms);
  }

  public GameView(Context c) {
    super(c);
    sp = c.getSharedPreferences("g", 0);
    load = img(R.drawable.loading); board = img(R.drawable.board); disc = img(R.drawable.disc);
    h0 = img(R.drawable.h0); h1 = img(R.drawable.h1); h2 = img(R.drawable.h2);
    gem = BitmapFactory.decodeResource(getResources(), R.drawable.ruby);
    coins = sp.getLong("coins", 2000000);
    rounds = sp.getLong("rounds", 0);
    mute = sp.getBoolean("mute", false);
    for (int i = 0; i < 3; i++) last[i] = sp.getLong("last" + i, 0);
    past = sp.getString("past", "");
    report = sp.getString("report_en", "");
  }
  void save() {
    sp.edit().putLong("coins", coins).putLong("rounds", rounds).putBoolean("mute", mute)
      .putLong("last0", last[0]).putLong("last1", last[1]).putLong("last2", last[2])
      .putString("past", past).putString("report_en", report).apply();
  }
  boolean back() { if (panel == 0) return false; panel = 0; return true; }


  void chime(final int... notes) {
    if (mute) return;
    new Thread(() -> {
      int rate = 44100, step = rate / 10, ring = rate / 2;
      short[] d = new short[step * (notes.length - 1) + ring];
      for (int n = 0; n < notes.length; n++)
        for (int i = 0; i < ring; i++) {
          double t = i / (double) rate, w = 2 * Math.PI * notes[n] * t;
          double v = 6500 * Math.exp(-9 * t) * Math.min(1, t * 300) * Math.min(1, (ring - i) / 2000.0)
              * (Math.sin(w) + .35 * Math.sin(2 * w) + .15 * Math.sin(3.01 * w));
          int j = n * step + i;
          d[j] = (short) Math.max(-32767, Math.min(32767, d[j] + v));
        }
      try {
      AudioTrack a = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
          AudioFormat.ENCODING_PCM_16BIT, d.length * 2, AudioTrack.MODE_STATIC);
      a.write(d, 0, d.length);
      a.play();
      try { Thread.sleep(notes.length * 100 + 600); } catch (InterruptedException e) {}
      a.release();
      } catch (IllegalStateException e) {}
    }).start();
  }

  void text(Canvas c, String t, float x, float y, float size, int col) {
    p.setShader(null); p.setColor(col); p.setTextSize(size);
    p.setTextAlign(Paint.Align.CENTER); p.setFakeBoldText(true);
    c.drawText(t, x, y, p);
  }
  void ball(Canvas c, float x, float y, float r, int light, int dark) {
    p.setShader(new RadialGradient(x - r / 3, y - r / 3, r * 1.5f, light, dark, Shader.TileMode.CLAMP));
    p.setShadowLayer(8, 0, 5, 0x99000000);
    c.drawCircle(x, y, r, p);
    p.clearShadowLayer(); p.setShader(null);
  }
  void box(Canvas c, float l, float t, float r, float b, int top, int bot) {
    p.setShader(new LinearGradient(0, t, 0, b, top, bot, Shader.TileMode.CLAMP));
    p.setShadowLayer(8, 0, 5, 0x99000000);
    c.drawRoundRect(l, t, r, b, 22, 22, p);
    p.clearShadowLayer(); p.setShader(null);
  }
  // gold shield with a tick: the "verified" mark
  void badge(Canvas c, float x, float y) {
    Path h = new Path();
    h.moveTo(x, y - 50); h.lineTo(x + 44, y - 33);
    h.quadTo(x + 42, y + 28, x, y + 52);
    h.quadTo(x - 42, y + 28, x - 44, y - 33); h.close();
    p.setShader(new LinearGradient(0, y - 50, 0, y + 52, 0xffffe680, 0xffc88a10, Shader.TileMode.CLAMP));
    c.drawPath(h, p);
    p.setShader(null); p.setColor(-1);
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(10); p.setStrokeCap(Paint.Cap.ROUND);
    c.drawLine(x - 20, y, x - 5, y + 16, p); c.drawLine(x - 5, y + 16, x + 22, y - 16, p);
    p.setStyle(Paint.Style.FILL); p.setStrokeCap(Paint.Cap.BUTT);
  }
  long flyAt, tapAt;
  int flyBox, winType;
  boolean showResult;
  void glow(Canvas c, float x, float y, float r, int col) {
    p.setShader(new RadialGradient(x, y, r, col, col & 0xffffff, Shader.TileMode.CLAMP));
    c.drawCircle(x, y, r, p); p.setShader(null);
  }
  void star(Canvas c, float x, float y, float r, int alpha) {
    Path q = new Path();
    q.moveTo(x, y - r); q.quadTo(x, y, x + r, y); q.quadTo(x, y, x, y + r);
    q.quadTo(x, y, x - r, y); q.quadTo(x, y, x, y - r);
    p.setShader(null); p.setColor((alpha << 24) | 0xfff2c0); c.drawPath(q, p);
  }
  // moving band of light over a button or box
  void shine(Canvas c, float l, float t, float r, float b, long now, int delay) {
    float k = ((now + delay) % 3200) / 900f;
    if (k > 1) return;
    float x = l - 120 + k * (r - l + 240);
    c.save(); c.clipRect(l, t, r, b);
    p.setShader(new LinearGradient(x - 70, t, x + 70, t + 60,
        new int[]{0x00ffffff, 0x50ffffff, 0x00ffffff}, null, Shader.TileMode.CLAMP));
    c.drawRect(l, t, r, b, p); p.setShader(null); c.restore();
  }
  void effects(Canvas c, long now) {
    // chasing lights on the wheel rim
    int lead = (int) (now / (spinning ? 45 : 180));
    for (int i = 0; i < 24; i++) {
      if (i == 18) continue; // pointer
      double a = Math.toRadians(i * 15);
      int phase = Math.floorMod(lead - i, spinning ? 6 : 3);
      if (phase < 2)
        glow(c, 725 + 459 * (float) Math.cos(a), 942 + 459 * (float) Math.sin(a), phase == 0 ? 36 : 24, 0xddfff0a0);
    }
    glow(c, 725, 942, 150 + 20 * (float) Math.sin(now / 300.0), spinning ? 0x80ffd060 : 0x38ffd060);
    for (int i = 0; i < 18; i++) {
      float k = ((now + i * 700) % 2600) / 2600f;
      star(c, 110 + (i * 397) % 1230, 330 + (i * 211) % 1050 - 60 * k, 10 + i % 4 * 5,
          (int) (220 * Math.sin(Math.PI * k)));
    }
    shine(c, 1062, 1384, 1292, 1474, now, 0);
    for (int i = 0; i < 3; i++) shine(c, 148 + i * 395, 1672, 512 + i * 395, 1998, now, 2400 - i * 300);
    if (spun && !spinning) {
      float l = 145 + winType * 395, k = .5f + .5f * (float) Math.sin(now / 120.0);
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(12 + 8 * k); p.setColor(0xffffe060);
      p.setShadowLayer(30 + 20 * k, 0, 0, 0xffffc000);
      c.drawRoundRect(l, 1668, l + 370, 2003, 30, 30, p);
      p.clearShadowLayer(); p.setStyle(Paint.Style.FILL);
    }
  }
  void fruit(Canvas c, int t, float x, float y, float r) {
    if (t == 0) {
      p.setColor(0xff2e9e30); p.setStrokeWidth(r * .12f);
      c.drawLine(x - r * .45f, y + r * .2f, x + r * .2f, y - r, p);
      c.drawLine(x + r * .45f, y + r * .3f, x + r * .2f, y - r, p);
      c.drawOval(x + r * .2f, y - r * 1.15f, x + r, y - r * .7f, p);
      ball(c, x - r * .45f, y + r * .35f, r * .55f, 0xffff6070, 0xff90001c);
      ball(c, x + r * .45f, y + r * .45f, r * .55f, 0xffff6070, 0xff90001c);
    } else if (t == 2) {
      p.setShader(new RadialGradient(x - r / 3, y - r / 3, r * 1.6f, 0xfffff890, 0xffe0a000, Shader.TileMode.CLAMP));
      c.drawOval(x - r * 1.15f, y - r * .8f, x + r * 1.15f, y + r * .8f, p);
      c.drawCircle(x - r * 1.1f, y, r * .18f, p); c.drawCircle(x + r * 1.1f, y, r * .18f, p);
      p.setShader(null); p.setColor(0xff2e9e30);
      c.drawOval(x, y - r * 1.15f, x + r * .9f, y - r * .7f, p);
    } else {
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * .25f);
      text(c, "77", x, y + r * .6f, r * 1.7f, 0xff7a3000);
      p.setStyle(Paint.Style.FILL);
      text(c, "77", x, y + r * .6f, r * 1.7f, 0xffffd740);
    }
  }

  AudioTrack song;
  void music(boolean on) {
    if (song == null) {
      int rate = 22050, len = rate / 4;
      int[] n = {262, 330, 392, 523, 220, 262, 330, 440, 175, 220, 262, 349, 196, 247, 294, 392};
      short[] d = new short[len * n.length];
      for (int i = 0; i < d.length; i++) {
        double t = (i % len) / (double) rate, f = 2 * Math.PI * n[i / len] * t;
        d[i] = (short) (2600 * Math.exp(-7 * t) * Math.min(1, t * 100) * (Math.sin(f) + .4 * Math.sin(2 * f)));
      }
      song = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
          AudioFormat.ENCODING_PCM_16BIT, d.length * 2, AudioTrack.MODE_STATIC);
      song.write(d, 0, d.length);
      song.setLoopPoints(0, d.length, -1);
    }
    if (on && !mute) song.play(); else song.pause();
  }
  public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); music(f); }

  static long today() { return (System.currentTimeMillis() + 18000000) / 86400000; }
  // continue the background into the empty strips on taller or wider phones
  void extend(Canvas c, Bitmap b) {
    float dx = ox / s, dy = oy / s;
    p.setShader(null); p.setColor(-1);
    int w = b.getWidth(), h = b.getHeight();
    if (dy > 0) {
      c.drawBitmap(b, new Rect(0, 0, w, 3), new RectF(0, -dy, 1449, 1), p);
      c.drawBitmap(b, new Rect(0, h - 3, w, h), new RectF(0, 2575, 1449, 2576 + dy), p);
    }
    if (dx > 0) {
      c.drawBitmap(b, new Rect(0, 0, 3, h), new RectF(-dx, 0, 1, 2576), p);
      c.drawBitmap(b, new Rect(w - 3, 0, w, h), new RectF(1448, 0, 1449 + dx, 2576), p);
    }
  }

  protected void onDraw(Canvas c) {
    s = Math.min(getWidth() / 1449f, getHeight() / 2576f);
    ox = (getWidth() - 1449 * s) / 2; oy = (getHeight() - 2576 * s) / 2;
    c.drawColor(0xff24040f);
    c.translate(ox, oy); c.scale(s, s);
    long now = android.os.SystemClock.elapsedRealtime(), day = today();
    postInvalidateOnAnimation();
    int gold = 0xffffe0a0;
    if (now - opened < 3000) {
      extend(c, load);
      float k = (now - opened) / 3000f, end = 236 + 977 * k;
      pic(c, load, 0, 0, 1449, 2576);
      p.setShader(new LinearGradient(236, 0, end + 1, 0, 0xffb00018, 0xffffc030, Shader.TileMode.CLAMP));
      c.drawRoundRect(236, 2060, end, 2108, 24, 24, p);
      ball(c, end, 2084, 26, 0xffffffff, 0x00ffa000);
      text(c, "Loading... " + (int) (k * 100) + "%", 724, 1970, 68, gold);
      return;
    }
    if (start < 0) start = now;
    el = (int) Math.min(now - start, 60000);
    if (el >= 15000 && !spun) {
      spun = true; spinning = true;
      seg = spin(day);
      int t = type(seg);
      staked = bet[0] + bet[1] + bet[2];
      won = payout(t, bet[t]);
      // the whole round is saved at once, so closing the app mid-spin cannot lose a prize
      coins += won - staked;
      rounds++;
      past = t + past.substring(0, Math.min(9, past.length()));
      if (staked > 0) {
        last = bet.clone();
        report = "Round " + rounds + ": bet " + staked + (won > 0 ? ", won " + won : ", lost") + "\n" + report;
        String[] a = report.split("\n");
        if (a.length > 15) report = report.substring(0, report.indexOf(a[15]));
      }
      save();
      from = rot % 360;
      to = 1800 + (360 - seg * 40) % 360;
      chime(523, 659, 784);
    }
    if (spinning) {
      float k = Math.min(1, (el - 15000) / 5000f);
      rot = from + (to - from) * (1 - (float) Math.pow(1 - k, 3));
      int tick = (int) ((rot + 20) / 40);
      if (tick != lastTick && k < 1) { lastTick = tick; chime(1500); }
      if (k >= 1) {
        spinning = false;
        if (staked > 0) {
          showResult = true;
          buzz(won > staked ? 500 : 120);
          chime(won > staked ? new int[]{784, 988, 1175, 1568} : new int[]{392, 330, 262});
        }
        bet = new long[3];
        winType = type(seg);
      }
    }
    if (showResult && el >= 21300) {
      showResult = false; panel = 4;
      winAt = won > staked ? now : -10000;
    }
    if (el >= 23000) {
      start = now; el = 0; spun = false; lastSec = -1;
      if (panel == 4) panel = 0;
    }

    extend(c, board);
    pic(c, board, 0, 0, 1449, 2576);
    c.save();
    Path path = new Path(); path.addCircle(725, 942, 418, Path.Direction.CW); c.clipPath(path);
    c.rotate(rot, 725, 942);
    pic(c, disc, 307, 524, 1143, 1360);
    c.restore();
    c.save();
    path.reset(); path.addCircle(725, 942, 170, Path.Direction.CW);
    path.moveTo(664, 418); path.lineTo(786, 418); path.lineTo(725, 552); path.close();
    c.clipPath(path); pic(c, board, 0, 0, 1449, 2576);
    c.restore();
    effects(c, now);
    if (el < 15000) {
      int sec = (15000 - el + 999) / 1000;
      if (sec <= 3 && sec != lastSec) { lastSec = sec; chime(1047); }
      ball(c, 250, 1430, 62, sec <= 3 ? 0xffff4040 : 0xffd01838, 0xff500010);
      text(c, "" + sec, 250, 1452, 62, gold);
    }
    double g = now / 400.0;
    for (int i = 0; i < 6; i++)
      ball(c, 725 + 530 * (float) Math.cos(i * 1.05 + 0.3), 942 + 500 * (float) Math.sin(i * 1.05 + 0.3),
          3 + 5 * (float) Math.abs(Math.sin(g + i)), 0xffffffff, 0x00ffc040);

    text(c, "Round: " + (rounds - (spinning ? 1 : 0)), 349, 393, 50, gold);
    String shown = past.substring(spinning ? 1 : 0);
    for (int i = 0; i < Math.min(9, shown.length()); i++) {
      float x = 178 + i * 125;
      pic(c, shown.charAt(i) == '0' ? h0 : shown.charAt(i) == '1' ? h1 : h2, x, 1543, x + 84, 1624);
    }
    for (int i = 0; i < 3; i++) text(c, "" + bet[i], 328 + i * 395, 1735, 50, gold);
    text(c, "" + (coins - (spinning ? won : 0)), 965, 2118, 56, gold);
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(10); p.setColor(0xffffe060);
    p.setShadowLayer(24, 0, 0, 0xffffc000);
    float cx = 257 + chip * 234;
    c.drawCircle(cx, 2292, 101, p);
    p.clearShadowLayer(); p.setStrokeWidth(6);
    for (int i = 0; i < 8; i++)
      c.drawArc(new RectF(cx - 117, 2175, cx + 117, 2409), now / 12f % 360 + i * 45, 20, false, p);
    float ripple = (now - tapAt) / 350f;
    if (ripple < 1) {
      p.setColor(((int) (255 * (1 - ripple)) << 24) | 0xffffff);
      c.drawCircle(cx, 2292, 100 + 60 * ripple, p);
    }
    p.setStyle(Paint.Style.FILL);
    float fly = (now - flyAt) / 350f;
    if (fly < 1) {
      float x = cx + (330 + flyBox * 395 - cx) * fly;
      float y = 2292 + (1835 - 2292) * fly - 180 * (float) Math.sin(Math.PI * fly);
      ball(c, x, y, 60, 0xff60a0ff, 0xff0a2a70);
      text(c, CL[chip], x, y + 14, 40, -1);
    }
    if (mute) { p.setStrokeWidth(14); p.setColor(0xffffffff); c.drawLine(1215, 787, 1295, 867, p); }

    if (panel > 0) {
      p.setColor(0xf2280410); c.drawRect(-ox / s, -oy / s, 1449 + ox / s, 2576 + oy / s, p);
      c.save(); c.scale(2.0125f, 2.0125f);
      text(c, "\u2b05  \u2715", 90, 80, 44, -1);
      String body;
      if (panel == 1) body = "PLAYERS (this phone)\nPlayer  ID 1001\nRuby: " + (coins - (spinning ? won : 0));
      else if (panel == 2) body = "HOW TO PLAY\nZeb Voice - Ruby Wheel\nOfficial game, verified by Zeb Voice\n1. Pick a chip\n2. Tap Cherry, 77 or Lemon to bet\n3. You have 15 seconds to bet\n4. The wheel spins for 5 seconds\n5. Match the result to win\nCherry pays x2\n77 pays x8\nLemon pays x2\nRepeat: place your last bet again\nToday's chances:\nCherry " + percent(day, 0) + "%   77: " + percent(day, 1) + "%\nLemon " + percent(day, 2) + "%\nRuby is a Zeb Voice reward.\nUse it to play Ruby Wheel\nin the Zeb Voice app.";
      else if (panel == 3) body = "MY REPORT\n" + (spinning && staked > 0 ? report.substring(report.indexOf('\n') + 1) : report);
      else body = (won > staked ? "YOU WIN" : won == staked ? "DRAW" : "YOU LOSE") + "\nBet: " + staked + "\nPrize: " + won;
      if (body.equals("MY REPORT\n")) body += "No bets yet";
      String[] lines = body.split("\n");
      for (int i = 0; i < lines.length; i++) text(c, lines[i], 360, 220 + i * 58, i == 0 ? 46 : 30, -1);
      if (panel == 2) badge(c, 360, 115);
      if (panel == 4 && won > staked && now - winAt < 4000)
        for (int i = 0; i < 24; i++)
          ruby(c, (i * 137) % 720, ((now - winAt) * (3 + i % 4) / 8f + i * 97) % 1300, 18 + i % 3 * 8);
      c.restore();
    }
  }

  public boolean onTouchEvent(MotionEvent e) {
    if (e.getAction() != MotionEvent.ACTION_DOWN || start < 0) return true;
    float x = (e.getX() - ox) / s, y = (e.getY() - oy) / s;
    if (panel > 0) { panel = 0; return true; }
    if (x > 1185 && y > 320 && y < 900) {
      int i = Math.min(3, (int) ((y - 316) / 146));
      if (i < 3) panel = i + 1; else { mute = !mute; music(true); save(); }
      chime(880);
      return true;
    }
    if (y > 2180 && y < 2410) { chip = Math.max(0, Math.min(4, (int) ((x - 140) / 234))); tapAt = android.os.SystemClock.elapsedRealtime(); chime(880); }
    if (y > 2040 && y < 2165 && x > 1170) { coins += 500000; save(); chime(988, 1319); toast("+500K free Ruby"); }
    boolean boxTap = y > 1668 && y < 2003 && x > 145 && x < 1305;
    boolean repeat = x > 1030 && y > 1370 && y < 1495;
    if (!boxTap && !repeat) return true;
    if (spun || android.os.SystemClock.elapsedRealtime() - start >= 15000) { toast("Bets are closed"); return true; }
    long total = bet[0] + bet[1] + bet[2];
    if (boxTap) {
      int i = Math.max(0, Math.min(2, (int) ((x - 133) / 394)));
      if (total + CHIP[chip] <= coins) { bet[i] += CHIP[chip]; flyBox = i; flyAt = android.os.SystemClock.elapsedRealtime(); chime(1319, 1760); } else toast("Not enough Ruby");
    } else {
      long need = last[0] + last[1] + last[2];
      if (need == 0) toast("No previous bet yet");
      else if (need > coins) toast("Not enough Ruby");
      else { bet = last.clone(); chime(880, 1047); }
    }
    return true;
  }
}
