package com.neon.arrowmaze;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

public class MainActivity extends Activity implements GameView.Listener {
    SharedPreferences prefs;
    boolean inGame = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("arrowmaze", MODE_PRIVATE);
        showMenu();
    }

    int unlocked() { return prefs.getInt("unlocked", 1); }

    int dp(int v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    void showMenu() {
        inGame = false;
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.BLACK);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(40), dp(16), dp(24));
        sv.addView(root);

        TextView title = text("NEON ARROW MAZE", 30, 0xFF4AE3FF);
        title.setGravity(Gravity.CENTER);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView sub = text("Tap a line to slide it out along its arrow.\nDon't hit another line - pick Relaxed mode for no lives.", 14, 0xFFBBBBBB);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(8), 0, dp(16));
        root.addView(sub, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout opts = new LinearLayout(this);
        opts.setOrientation(LinearLayout.HORIZONTAL);
        opts.setGravity(Gravity.CENTER);
        boolean snd = prefs.getBoolean("sound", true), nl = prefs.getBoolean("nolives", false);
        int th = prefs.getInt("theme", 0) % LevelGen.THEME_NAMES.length;
        opts.addView(option("Sound: " + (snd ? "On" : "Off"), 0xFFFFE04A, () -> { prefs.edit().putBoolean("sound", !snd).apply(); showMenu(); }));
        opts.addView(option("Theme: " + LevelGen.THEME_NAMES[th], 0xFFFF5AA8, () -> { prefs.edit().putInt("theme", (th + 1) % LevelGen.THEME_NAMES.length).apply(); showMenu(); }));
        opts.addView(option(nl ? "Mode: Relaxed" : "Mode: 3 Lives", 0xFF7CFF5A, () -> { prefs.edit().putBoolean("nolives", !nl).apply(); showMenu(); }));
        root.addView(opts, new LinearLayout.LayoutParams(-1, -2));

        String[] names = {"Easy", "Medium", "Hard", "Expert"};
        int[] colors = {0xFF7CFF5A, 0xFFFFE04A, 0xFFFF8A3D, 0xFFFF4A6A};
        int[] starts = {1, 16, 41, 71};
        int[] ends = {15, 40, 70, 100};
        int unl = unlocked();
        for (int g = 0; g < 4; g++) {
            TextView h = text(names[g] + "  (levels " + starts[g] + "-" + ends[g] + ")", 18, colors[g]);
            h.setPadding(dp(4), dp(16), 0, dp(8));
            root.addView(h);
            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(5);
            for (int n = starts[g]; n <= ends[g]; n++) {
                final int lvl = n;
                boolean open = n <= unl;
                TextView t = text(String.valueOf(n), 20, open ? Color.BLACK : 0xFF777777);
                t.setGravity(Gravity.CENTER);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(14));
                if (open) bg.setColor(colors[g]); else { bg.setColor(0xFF1A1A1A); bg.setStroke(dp(1), 0xFF444444); }
                t.setBackground(bg);
                GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
                int size = (getResources().getDisplayMetrics().widthPixels - dp(32)) / 5 - dp(8);
                lp.width = size; lp.height = size;
                lp.setMargins(dp(4), dp(4), dp(4), dp(4));
                grid.addView(t, lp);
                if (open) t.setOnClickListener(v -> startGame(lvl));
            }
            root.addView(grid);
        }
        setContentView(sv);
    }

    TextView option(String label, int color, Runnable r) {
        TextView t = text(label, 13, color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(10), dp(8), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12)); bg.setStroke(dp(2), color); bg.setColor(Color.BLACK);
        t.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(dp(4), 0, dp(4), 0);
        t.setLayoutParams(lp);
        t.setOnClickListener(v -> r.run());
        return t;
    }

    void startGame(int n) {
        inGame = true;
        setContentView(new GameView(this, n, this));
    }

    @Override public void onMenu() { showMenu(); }
    @Override public void onNext(int lvl) { startGame(lvl + 1); }
    @Override public void onWin(int lvl) {
        if (lvl + 1 > unlocked()) prefs.edit().putInt("unlocked", Math.min(LevelGen.TOTAL_LEVELS, lvl + 1)).apply();
    }
    @Override public void onBackPressed() {
        if (inGame) showMenu(); else super.onBackPressed();
    }
}
