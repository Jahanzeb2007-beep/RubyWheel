package com.rubywheel.game;
import android.app.Activity;
import android.os.Bundle;
import android.view.View;
public class MainActivity extends Activity {
  GameView game;
  protected void onCreate(Bundle b) { super.onCreate(b); game = new GameView(this); setContentView(game); }
  public void onBackPressed() { if (!game.back()) super.onBackPressed(); }
  public void onWindowFocusChanged(boolean f) {
    super.onWindowFocusChanged(f);
    if (f) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
      | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
  }
}
