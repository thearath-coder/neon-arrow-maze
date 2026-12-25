package com.neon.arrowmaze;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.graphics.*;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import java.util.*;
import com.neon.arrowmaze.LevelGen.*;

public class GameView extends View {
    public interface Listener {
        void onMenu();
        void onNext(int levelJustWon);
        void onWin(int level);
    }

    static class Btn {
        RectF r = new RectF(); String label; Runnable action; int color;
        Btn(String l, int c, Runnable a) { label = l; color = c; action = a; }
    }

    static final int PLAYING = 0, WON = 1, LOST = 2;

    final Listener listener;
    Level level;
    int[][] occ;
    int lives, hints;
    int state = PLAYING;
    long stateTime;
    int hintId = -1;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();
    final List<Btn> hudBtns = new ArrayList<>();
    final List<Btn> overlayBtns = new ArrayList<>();
    float cell, ox, oy, sc;
    int levelNo;
    int shakeBlocker = -1;
    int[] theme; int bg; boolean sound, noLives;
    ToneGenerator tone;

    void beep(int type, int ms) {
        if (!sound) return;
        try { if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 70); tone.startTone(type, ms); } catch (Throwable t) { }
    }
    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (tone != null) { tone.release(); tone = null; }
    }

    public GameView(Context ctx, int levelNo, Listener l) {
        super(ctx);
        listener = l;
        SharedPreferences pr = ctx.getSharedPreferences("arrowmaze", Context.MODE_PRIVATE);
        int th = Math.max(0, Math.min(LevelGen.THEMES.length - 1, pr.getInt("theme", 0)));
        theme = LevelGen.THEMES[th]; bg = LevelGen.THEME_BG[th];
        sound = pr.getBoolean("sound", true); noLives = pr.getBoolean("nolives", false);
        setBackgroundColor(bg);
        startLevel(levelNo);
        hudBtns.add(new Btn("Hint", 0xFFFFE04A, this::useHint));
        hudBtns.add(new Btn("Restart", 0xFF4AE3FF, () -> startLevel(this.levelNo)));
        hudBtns.add(new Btn("Menu", 0xFFC050FF, () -> listener.onMenu()));
    }

    void startLevel(int n) {
        levelNo = n;
        level = LevelGen.generate(n);
        occ = new int[level.rows][level.cols];
        for (int[] row : occ) Arrays.fill(row, -1);
        for (int i = 0; i < level.snakes.size(); i++) {
            Snake s = level.snakes.get(i);
            for (int k = 0; k < s.r.length; k++) occ[s.r[k]][s.c[k]] = i;
        }
        lives = level.maxLives;
        hints = 3;
        hintId = -1;
        state = PLAYING;
        overlayBtns.clear();
        invalidate();
    }

    void useHint() {
        if (state != PLAYING || hints <= 0) return;
        for (int i = 0; i < level.snakes.size(); i++) {
            Snake s = level.snakes.get(i);
            if (!s.removed && s.animStart < 0 && blockerOf(s) == -2) { hintId = i; hints--; break; }
        }
        invalidate();
    }

    /** returns -2 if free, otherwise id of first blocking snake */
    int blockerOf(Snake s) {
        int rr = s.r[s.r.length - 1] + s.dr, cc = s.c[s.c.length - 1] + s.dc;
        while (rr >= 0 && cc >= 0 && rr < level.rows && cc < level.cols) {
            if (occ[rr][cc] != -1) return occ[rr][cc];
            rr += s.dr; cc += s.dc;
        }
        return -2;
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        sc = w / 1080f;
        float top = 230 * sc, bottom = 190 * sc;
        float availW = w * 0.94f, availH = h - top - bottom;
        cell = Math.min(availW / level.cols, availH / level.rows);
        ox = (w - cell * level.cols) / 2f;
        oy = top + (availH - cell * level.rows) / 2f;
        float bw = 290 * sc, gap = 30 * sc, bh = 110 * sc;
        float x = (w - (3 * bw + 2 * gap)) / 2f, y = h - bottom + 30 * sc;
        for (Btn b : hudBtns) { b.r.set(x, y, x + bw, y + bh); x += bw + gap; }
    }

    void layoutOverlay() {
        int w = getWidth(), h = getHeight();
        float bw = 560 * sc, bh = 120 * sc;
        float y = h / 2f + 40 * sc;
        for (Btn b : overlayBtns) {
            b.r.set((w - bw) / 2f, y, (w + bw) / 2f, y + bh);
            y += bh + 30 * sc;
        }
    }

    @Override protected void onDraw(Canvas c) {
        long now = System.currentTimeMillis();
        boolean animating = false;
        int w = getWidth();
        c.drawColor(bg);

        // HUD
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setColor(Color.WHITE);
        p.setTextSize(64 * sc);
        c.drawText("Level " + levelNo + " · " + LevelGen.difficulty(levelNo), w / 2f, 100 * sc, p);
        p.setTextSize(60 * sc);
        StringBuilder hs = new StringBuilder();
        if (noLives) hs.append("Relaxed mode - no lives");
        else for (int i = 0; i < level.maxLives; i++) hs.append(i < lives ? "♥ " : "♡ ");
        p.setColor(0xFFFF4A6A);
        if (noLives) { p.setColor(0xFF9AD8FF); p.setTextSize(44 * sc); }
        c.drawText(hs.toString().trim(), w / 2f, 180 * sc, p);

        // Snakes
        int remaining = 0;
        for (int i = 0; i < level.snakes.size(); i++) {
            Snake s = level.snakes.get(i);
            if (s.removed) continue;
            int color = theme[s.color];
            float d = 0, dx = 0, dy = 0;
            if (s.animStart >= 0) {
                float t = (now - s.animStart) / 1000f;
                d = 3f * t + 22f * t * t; // accelerating slide
                if (d >= s.rayLen + s.polyLen + 0.5f) { s.removed = true; continue; }
                animating = true;
            } else {
                remaining++;
                if (s.shakeStart >= 0) {
                    float t = (now - s.shakeStart) / 1000f;
                    if (t < 0.45f) {
                        float amp = (1 - t / 0.45f) * 0.12f;
                        float off = (float) Math.sin(t * 50) * amp;
                        dx = s.dr != 0 ? off : 0; dy = s.dr == 0 ? off : 0;
                        dx = off * (s.dr != 0 ? 1 : 0); dy = off * (s.dc != 0 ? 1 : 0);
                        color = blend(theme[s.color], 0xFFFF2020, 0.75f);
                        animating = true;
                    } else s.shakeStart = -1;
                }
                if (s.flashStart >= 0) {
                    float t = (now - s.flashStart) / 1000f;
                    if (t < 0.6f) { color = blend(theme[s.color], 0xFFFF2020, 0.8f); animating = true; }
                    else s.flashStart = -1;
                }
            }
            drawSnake(c, s, d, dx, dy, color, i == hintId, now);
            if (i == hintId) animating = true;
        }
        if (state == PLAYING) {
            boolean anyAnim = false;
            for (Snake s : level.snakes) if (!s.removed && s.animStart >= 0) anyAnim = true;
            if (remaining == 0 && !anyAnim) {
                state = WON; stateTime = now;
                beep(ToneGenerator.TONE_PROP_ACK, 400);
                overlayBtns.clear();
                if (levelNo < LevelGen.TOTAL_LEVELS)
                    overlayBtns.add(new Btn("Next Level ▶", 0xFF7CFF5A, () -> listener.onNext(levelNo)));
                overlayBtns.add(new Btn("Replay", 0xFF4AE3FF, () -> startLevel(levelNo)));
                overlayBtns.add(new Btn("Menu", 0xFFC050FF, () -> listener.onMenu()));
                layoutOverlay();
                listener.onWin(levelNo);
            }
        }

        // buttons
        for (Btn b : hudBtns) {
            String lbl = b.label.equals("Hint") ? "Hint (" + hints + ")" : b.label;
            drawBtn(c, b, lbl, state == PLAYING || !b.label.equals("Hint"));
        }

        if (state != PLAYING) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xCC000000);
            c.drawRect(0, 0, getWidth(), getHeight(), p);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(110 * sc);
            p.setColor(state == WON ? 0xFF7CFF5A : 0xFFFF4A6A);
            String msg = state == WON ? (levelNo >= LevelGen.TOTAL_LEVELS ? "You beat the game!" : "Level Clear!") : "Out of lives";
            c.drawText(msg, w / 2f, getHeight() / 2f - 60 * sc, p);
            for (Btn b : overlayBtns) drawBtn(c, b, b.label, true);
        }
        if (animating) postInvalidateOnAnimation();
    }

    void drawBtn(Canvas c, Btn b, String label, boolean enabled) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5 * sc);
        p.setColor(enabled ? b.color : 0xFF555555);
        c.drawRoundRect(b.r, 36 * sc, 36 * sc, p);
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(48 * sc);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText(label, b.r.centerX(), b.r.centerY() + 17 * sc, p);
    }

    static int blend(int a, int b, float t) {
        int r = (int) (Color.red(a) * (1 - t) + Color.red(b) * t);
        int g = (int) (Color.green(a) * (1 - t) + Color.green(b) * t);
        int bl = (int) (Color.blue(a) * (1 - t) + Color.blue(b) * t);
        return Color.rgb(r, g, bl);
    }

    void drawSnake(Canvas c, Snake s, float d0, float dx, float dy, int color, boolean hint, long now) {
        float d1 = d0 + s.polyLen;
        path.reset();
        boolean started = false;
        float hx = 0, hy = 0, hdx = s.dc, hdy = s.dr;
        for (int i = 1; i < s.px.length; i++) {
            float a = s.cum[i - 1], b = s.cum[i];
            if (b <= d0 || a >= d1) continue;
            float ta = Math.max(a, d0), tb = Math.min(b, d1);
            float segLen = b - a;
            float fa = (ta - a) / segLen, fb = (tb - a) / segLen;
            float x0 = s.px[i - 1] + (s.px[i] - s.px[i - 1]) * fa, y0 = s.py[i - 1] + (s.py[i] - s.py[i - 1]) * fa;
            float x1 = s.px[i - 1] + (s.px[i] - s.px[i - 1]) * fb, y1 = s.py[i - 1] + (s.py[i] - s.py[i - 1]) * fb;
            if (!started) { path.moveTo(ox + (x0 + dx) * cell, oy + (y0 + dy) * cell); started = true; }
            path.lineTo(ox + (x1 + dx) * cell, oy + (y1 + dy) * cell);
            hx = x1 + dx; hy = y1 + dy;
            float l = Math.max(1e-6f, (float) Math.hypot(x1 - x0, y1 - y0));
            if (l > 1e-5f) { hdx = (x1 - x0) / l; hdy = (y1 - y0) / l; }
        }
        if (!started) return;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        if (hint) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(now / 150.0);
            p.setStrokeWidth(cell * 0.62f);
            p.setColor(Color.argb((int) (90 + 120 * pulse), 255, 255, 255));
            c.drawPath(path, p);
        }
        p.setStrokeWidth(cell * 0.52f);
        p.setColor((color & 0x00FFFFFF) | 0x33000000);
        c.drawPath(path, p);
        p.setStrokeWidth(cell * 0.24f);
        p.setColor(color);
        c.drawPath(path, p);
        // arrow head
        float tipx = ox + hx * cell + hdx * cell * 0.42f, tipy = oy + hy * cell + hdy * cell * 0.42f;
        float bx = ox + hx * cell - hdx * cell * 0.02f, by = oy + hy * cell - hdy * cell * 0.02f;
        float px = -hdy * cell * 0.3f, py = hdx * cell * 0.3f;
        Path ah = new Path();
        ah.moveTo(tipx, tipy);
        ah.lineTo(bx + px, by + py);
        ah.lineTo(bx - px, by - py);
        ah.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawPath(ah, p);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() != MotionEvent.ACTION_UP) return true;
        float x = e.getX(), y = e.getY();
        if (state != PLAYING) {
            for (Btn b : overlayBtns) if (b.r.contains(x, y)) { b.action.run(); return true; }
            return true;
        }
        for (Btn b : hudBtns) if (b.r.contains(x, y)) { b.action.run(); invalidate(); return true; }
        float cx = (x - ox) / cell, cy = (y - oy) / cell;
        int best = -1; float bd = 0.65f;
        for (int i = 0; i < level.snakes.size(); i++) {
            Snake s = level.snakes.get(i);
            if (s.removed || s.animStart >= 0) continue;
            for (int k = 0; k < s.r.length - 1 || k == 0; k++) {
                int k2 = Math.min(k + 1, s.r.length - 1);
                float dd = segDist(cx, cy, s.px[k], s.py[k], s.px[k2], s.py[k2]);
                if (dd < bd) { bd = dd; best = i; }
            }
        }
        if (best >= 0) tapSnake(best);
        return true;
    }

    static float segDist(float px, float py, float ax, float ay, float bx, float by) {
        float vx = bx - ax, vy = by - ay;
        float l2 = vx * vx + vy * vy;
        float t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * vx + (py - ay) * vy) / l2));
        return (float) Math.hypot(px - (ax + t * vx), py - (ay + t * vy));
    }

    void tapSnake(int id) {
        Snake s = level.snakes.get(id);
        hintId = -1;
        long now = System.currentTimeMillis();
        int blocker = blockerOf(s);
        if (blocker == -2) {
            s.animStart = now;
            for (int k = 0; k < s.r.length; k++) occ[s.r[k]][s.c[k]] = -1;
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            beep(ToneGenerator.TONE_PROP_BEEP, 80);
        } else {
            s.shakeStart = now;
            level.snakes.get(blocker).flashStart = now;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            beep(ToneGenerator.TONE_PROP_NACK, 200);
            if (!noLives) lives--;
            if (!noLives && lives <= 0) {
                state = LOST; stateTime = now;
                beep(ToneGenerator.TONE_CDMA_ABBR_ALERT, 500);
                overlayBtns.clear();
                overlayBtns.add(new Btn("Try Again", 0xFFFF8A3D, () -> startLevel(levelNo)));
                overlayBtns.add(new Btn("Menu", 0xFFC050FF, () -> listener.onMenu()));
                layoutOverlay();
            }
        }
        invalidate();
    }
}
