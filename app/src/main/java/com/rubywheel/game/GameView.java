package com.rubywheel.game;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.view.*;

public class GameView extends View {
  static { System.loadLibrary("game"); }
  static native long round(long now);
  static native int phase(long now);
  static native int type(int seg);
  static native int percent(long day, int t);
  static native int spin(long day);
  static native long payout(int t, long bet);

  final Paint p = new Paint(1);
  final SharedPreferences sp;
  final long opened = System.currentTimeMillis();
  final int[] CHIP = {10000, 50000, 100000, 500000, 1000000};
  final String[] CL = {"10K", "50K", "100K", "500K", "1M"};
  long[] bet = new long[3], last = new long[3];
  long coins, done = -1, staked, won;
  int chip = 0, seg = 0, panel = 0, lastSec = -1;
  float rot = 0, from = 0, to = 0, s, ox, oy;
  boolean mute, spinning;
  String past, report;
  Bitmap gem, logo;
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
    logo = BitmapFactory.decodeResource(getResources(), R.drawable.logo);
    gem = BitmapFactory.decodeResource(getResources(), R.drawable.ruby);
    sp = c.getSharedPreferences("g", 0);
    coins = sp.getLong("coins", 2000000);
    past = sp.getString("past", "");
    report = sp.getString("report_en", "");
  }
  void save() { sp.edit().putLong("coins", coins).putString("past", past).putString("report_en", report).apply(); }


  void chime(final int... notes) {
    if (mute) return;
    new Thread(() -> {
      int rate = 22050, len = rate / 8;
      short[] d = new short[len * notes.length];
      for (int i = 0; i < d.length; i++) {
        double t = (i % len) / (double) rate, w = 2 * Math.PI * notes[i / len] * t;
        d[i] = (short) (9000 * Math.exp(-18 * t) * Math.min(1, t * 200) * (Math.sin(w) + .3 * Math.sin(2 * w)));
      }
      AudioTrack a = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
          AudioFormat.ENCODING_PCM_16BIT, d.length * 2, AudioTrack.MODE_STATIC);
      a.write(d, 0, d.length);
      a.play();
      try { Thread.sleep(notes.length * 125 + 200); } catch (InterruptedException e) {}
      a.release();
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

  protected void onDraw(Canvas c) {
    s = Math.min(getWidth() / 720f, getHeight() / 1280f);
    ox = (getWidth() - 720 * s) / 2; oy = (getHeight() - 1280 * s) / 2;
    p.setShader(new LinearGradient(0, 0, 0, getHeight(), 0xff7a0c24, 0xff1c0208, Shader.TileMode.CLAMP));
    c.drawPaint(p); p.setShader(null);
    c.translate(ox, oy); c.scale(s, s);
    long now = System.currentTimeMillis(), day = (now + 18000000) / 86400000;
    postInvalidateOnAnimation();
    if (now - opened < 2500) {
      float z = 310 + 8 * (float) Math.sin(now / 180.0);
      p.setColor(-1); p.setFilterBitmap(true);
      c.drawBitmap(logo, null, new RectF(360 - z, 460 - z, 360 + z, 460 + z), p);
      text(c, "Loading... " + (now - opened) / 25 + "%", 360, 1040, 34, -1);
      box(c, 110, 1070, 610, 1100, 0xff44306a, 0xff44306a);
      box(c, 110, 1070, 110 + 500 * (now - opened) / 2500f, 830, 0xffffe070, 0xffff8000);
      return;
    }
    long r = round(now);
    int ph = phase(now);
    if (ph >= 15000 && done != r) {
      if (spinning) coins += won;
      done = r; spinning = true;
      seg = spin(day);
      staked = bet[0] + bet[1] + bet[2];
      won = payout(type(seg), bet[type(seg)]);
      coins -= staked;
      if (staked > 0) last = bet.clone();
      from = rot % 360;
      to = 1800 + (360 - seg * 40) % 360;
      chime(523, 659, 784);
    }
    if (spinning) {
      float k = Math.min(1, (ph - 15000) / 5000f);
      if (ph < 15000) k = 1;
      rot = from + (to - from) * (1 - (float) Math.pow(1 - k, 3));
      int tick = (int) ((rot + 20) / 40);
      if (tick != lastTick && k < 1) { lastTick = tick; chime(1500); }
      if (k >= 1) {
        spinning = false; coins += won;
        past = type(seg) + past.substring(0, Math.min(8, past.length()));
        if (staked > 0) {
          report = "Round " + r + ": bet " + staked + (won > 0 ? ", won " + won : ", lost") + "\n" + report;
          String[] a = report.split("\n");
          if (a.length > 15) report = report.substring(0, report.lastIndexOf(a[15]));
          panel = 4;
          buzz(won > 0 ? 500 : 120);
          if (won > 0) winAt = now;
          chime(won > 0 ? new int[]{784, 988, 1175, 1568} : new int[]{392, 330, 262});
        }
        bet = new long[3]; save();
      }
    }
    int sec = (15999 - ph) / 1000;
    if (ph < 15000) {
      sec = (15000 - ph + 999) / 1000;
      if (sec <= 3 && sec != lastSec) { lastSec = sec; chime(1047); }
    }

    text(c, "Round: " + r, 130, 55, 30, -1);
    String[] icon = {"👥", "?", "📋", mute ? "🔇" : "🔊"};
    for (int i = 0; i < 4; i++) {
      ball(c, 665, 70 + i * 90, 38, 0xffffe080, 0xffa06000);
      text(c, icon[i], 665, 83 + i * 90, 36, -1);
    }
    ball(c, 340, 390, 285, 0xffffe890, 0xff8a5000);
    c.save(); c.rotate(rot, 340, 390);
    for (int i = 0; i < 9; i++) {
      p.setColor(type(i) == 1 ? 0xff6a1aa0 : i % 2 == 0 ? 0xffa80c28 : 0xffe02848);
      c.drawArc(80, 130, 600, 650, -110 + i * 40, 40, true, p);
    }
    for (int i = 0; i < 9; i++) {
      c.save(); c.rotate(i * 40, 340, 390); fruit(c, type(i), 340, 205, 45); c.restore();
    }
    c.restore();
    for (int i = 0; i < 18; i++) {
      double g = i * Math.PI / 9;
      boolean on = (i + now / 200) % 2 == 0;
      ball(c, 340 + 272 * (float) Math.cos(g), 390 + 272 * (float) Math.sin(g), 9,
          on ? -1 : 0xffff80ff, on ? 0xffffc000 : 0xff601080);
    }
    ball(c, 340, 390, 75, 0xffff6078, 0xff700010);
    boolean red = ph < 15000 && sec <= 3;
    text(c, ph < 15000 ? "" + sec : "★", 340, 413, 68, red ? 0xffff2020 : 0xffffd740);
    Path a = new Path(); a.moveTo(310, 95); a.lineTo(370, 95); a.lineTo(340, 165); a.close();
    p.setColor(0xffff2060); c.drawPath(a, p);

    box(c, 570, 640, 710, 710, 0xffff60c0, 0xffa00070);
    text(c, "Repeat", 640, 685, 30, -1);
    box(c, 20, 730, 700, 790, 0xff90182c, 0xff4a0810);
    text(c, "NEW", 55, 732, 22, 0xffffd740);
    for (int i = 0; i < past.length(); i++) fruit(c, past.charAt(i) - '0', 60 + i * 74, 762, 20);
    for (int i = 0; i < 3; i++) {
      float x = 20 + i * 230;
      box(c, x, 810, x + 220, 1010, 0xffd0203c, 0xff600818);
      fruit(c, i, x + 80, 905, 45);
      text(c, i == 1 ? "x8" : "x2", x + 170, 930, 50, 0xffffd740);
      text(c, "" + bet[i], x + 110, 850, 32, -1);
    }
    box(c, 20, 1030, 700, 1110, 0xff801428, 0xff400810);
    text(c, "Player  •  ID " + sp.getInt("id", 1001), 190, 1080, 28, -1);
    text(c, "" + coins, 500, 1082, 34, 0xffff80a0);
    ruby(c, 395, 1070, 30);
    ball(c, 660, 1070, 28, 0xffffe070, 0xffc07000);
    text(c, "+", 660, 1085, 46, -1);
    for (int i = 0; i < 5; i++) {
      float x = 80 + i * 140;
      ball(c, x, 1185, chip == i ? 66 : 54, 0xff60e0ff, 0xff2040a0);
      text(c, CL[i], x, 1197, 34, -1);
    }
    if (panel > 0) {
      p.setColor(0xf2280410); c.drawRect(0, 0, 720, 1280, p);
      text(c, "⬅  ✕", 90, 80, 44, -1);
      String body;
      if (panel == 1) body = "PLAYERS (this phone)\nPlayer  ID " + sp.getInt("id", 1001) + "\nRuby: " + coins;
      else if (panel == 2) body = "HOW TO PLAY\n1. Pick a chip\n2. Tap Cherry, 77 or Lemon\n3. Bet within 15 seconds\n4. Wheel spins for 5 seconds\nCherry and Lemon pay x2\n77 pays x8\nToday's chances:\nCherry " + percent(day, 0)
          + "%   77: " + percent(day, 1) + "%\nLemon " + percent(day, 2) + "%\nFor fun only: Ruby has\nno cash value";
      else if (panel == 3) body = "MY REPORT\n" + report;
      else body = (won > staked ? "YOU WIN" : won == staked ? "DRAW" : "YOU LOSE") + "\nBet: " + staked + "\nPrize: " + won;
      String[] lines = body.split("\n");
      for (int i = 0; i < lines.length; i++) text(c, lines[i], 360, 220 + i * 62, i == 0 ? 46 : 30, -1);
      if (panel == 4 && now - winAt < 4000)
        for (int i = 0; i < 24; i++)
          ruby(c, (i * 137) % 720, ((now - winAt) * (3 + i % 4) / 8f + i * 97) % 1300, 18 + i % 3 * 8);
    }
  }

  public boolean onTouchEvent(MotionEvent e) {
    if (e.getAction() != MotionEvent.ACTION_DOWN || System.currentTimeMillis() - opened < 2500) return true;
    float x = (e.getX() - ox) / s, y = (e.getY() - oy) / s;
    if (panel > 0) { if (y < 140) panel = 0; return true; }
    if (x > 620 && y < 385) {
      int i = Math.max(0, (int) ((y - 25) / 90));
      if (i < 3) panel = i + 1; else { mute = !mute; music(true); }
    }
    if (y > 1120) chip = Math.max(0, Math.min(4, (int) ((x - 10) / 140)));
    if (y > 1030 && y < 1110 && x > 620) { coins += 500000; save(); }
    if (phase(System.currentTimeMillis()) < 15000) {
      long total = bet[0] + bet[1] + bet[2];
      if (y > 810 && y < 1010) {
        int i = Math.max(0, Math.min(2, (int) ((x - 20) / 230)));
        if (total + CHIP[chip] <= coins) { bet[i] += CHIP[chip]; chime(880); }
      }
      if (x > 570 && y > 640 && y < 710 && last[0] + last[1] + last[2] <= coins) bet = last.clone();
    }
    return true;
  }
}
