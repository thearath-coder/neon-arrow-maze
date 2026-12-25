package com.neon.arrowmaze;

import java.util.*;

/** Generates guaranteed-solvable arrow-snake levels. */
public class LevelGen {
    public static class Snake {
        public int[] r, c;      // cells, index 0 = tail, last = head
        public int dr, dc;      // head exit direction
        public int color;
        public boolean removed;
        public long animStart = -1, shakeStart = -1, flashStart = -1;
        public float[] px, py, cum; // extended path (cell units)
        public float polyLen, extLen, rayLen;
    }

    public static class Level {
        public int rows, cols, number;
        public List<Snake> snakes = new ArrayList<>();
        public int maxLives = 3;
    }

    static final int[] DR = {-1, 1, 0, 0};
    static final int[] DC = {0, 0, -1, 1};
    public static final String[] THEME_NAMES = {"Neon", "Sunset", "Ocean", "Candy"};
    public static final int[] THEME_BG = {0xFF000000, 0xFF14060F, 0xFF020B18, 0xFF1A1030};
    public static final int[][] THEMES = {
        {0xFFC050FF, 0xFFFFE04A, 0xFF4AE3FF, 0xFF7CFF5A, 0xFFFF8A3D, 0xFFFF5AA8, 0xFF6C8CFF, 0xFFB6FF4A},
        {0xFFFF5E3A, 0xFFFFB03A, 0xFFFF7AA0, 0xFFFFD86B, 0xFFE8456B, 0xFFFF9A5A, 0xFFC9508C, 0xFFFFE9A8},
        {0xFF2EE6D6, 0xFF3AA0FF, 0xFF7AF0FF, 0xFF5A6CFF, 0xFF4AFFB0, 0xFF9AD8FF, 0xFF2ECFFF, 0xFF8AFFE0},
        {0xFFFF9EDB, 0xFFA2FFE0, 0xFFFFF0A0, 0xFFB9A2FF, 0xFFFFB27A, 0xFF9AD0FF, 0xFFFF8AA0, 0xFFD6FF8A}
    };
    public static final int[] PALETTE = THEMES[0];

    public static String difficulty(int n) {
        if (n <= 15) return "Easy";
        if (n <= 40) return "Medium";
        if (n <= 70) return "Hard";
        return "Expert";
    }

    public static final int TOTAL_LEVELS = 100;

    public static Level generate(int n) {
        int cols = 4 + (n - 1) * 10 / 99;
        int rows = Math.min(24, Math.round(cols * 1.75f));
        if (n == 1) { cols = 4; rows = 6; }
        int maxLen = 3 + (n - 1) * 11 / 99;
        float turn = 0.30f + 0.25f * (n - 1) / 99f;
        Level best = null; int bestCount = -1;
        for (int attempt = 0; attempt < 40; attempt++) {
            Random rnd = new Random(n * 7919L + attempt * 104729L);
            Level lv = attemptGen(n, rows, cols, maxLen, turn, rnd);
            int cells = 0;
            for (Snake s : lv.snakes) cells += s.r.length;
            if (cells > bestCount && solvable(lv)) { bestCount = cells; best = lv; }
        }
        return best;
    }

    static Level attemptGen(int n, int rows, int cols, int maxLen, float turn, Random rnd) {
        Level lv = new Level();
        lv.rows = rows; lv.cols = cols; lv.number = n;
        int[][] g = new int[rows][cols];
        for (int[] row : g) Arrays.fill(row, -1);
        for (int pass = 0; pass < 3; pass++) {
            List<Integer> cells = new ArrayList<>();
            for (int i = 0; i < rows * cols; i++) cells.add(i);
            Collections.shuffle(cells, rnd);
            for (int cell : cells) {
                int r0 = cell / cols, c0 = cell % cols;
                if (g[r0][c0] != -1) continue;
                int target = 2 + rnd.nextInt(Math.max(1, maxLen - 1));
                List<int[]> path = new ArrayList<>();
                path.add(new int[]{r0, c0});
                g[r0][c0] = -2;
                int lastDir = rnd.nextInt(4);
                while (path.size() < target) {
                    int[] cur = path.get(path.size() - 1);
                    List<Integer> opts = new ArrayList<>();
                    for (int d = 0; d < 4; d++) {
                        int nr = cur[0] + DR[d], nc = cur[1] + DC[d];
                        if (nr < 0 || nc < 0 || nr >= rows || nc >= cols || g[nr][nc] != -1) continue;
                        opts.add(d);
                    }
                    if (opts.isEmpty()) break;
                    int d;
                    if (opts.contains(lastDir) && rnd.nextFloat() > turn) d = lastDir;
                    else d = opts.get(rnd.nextInt(opts.size()));
                    lastDir = d;
                    int nr = cur[0] + DR[d], nc = cur[1] + DC[d];
                    g[nr][nc] = -2;
                    path.add(new int[]{nr, nc});
                }
                boolean placed = false;
                if (path.size() >= 2) {
                    int id = lv.snakes.size();
                    for (int e = 0; e < 2 && !placed; e++) {
                        List<int[]> p = new ArrayList<>(path);
                        if (e == 1) Collections.reverse(p);
                        int[] head = p.get(p.size() - 1);
                        List<Integer> dirs = new ArrayList<>(Arrays.asList(0, 1, 2, 3));
                        Collections.shuffle(dirs, rnd);
                        for (int d : dirs) {
                            int rr = head[0] + DR[d], cc = head[1] + DC[d];
                            boolean ok = true;
                            while (rr >= 0 && cc >= 0 && rr < rows && cc < cols) {
                                if (g[rr][cc] != -1) { ok = false; break; }
                                rr += DR[d]; cc += DC[d];
                            }
                            if (!ok) continue;
                            Snake s = new Snake();
                            s.r = new int[p.size()]; s.c = new int[p.size()];
                            for (int i = 0; i < p.size(); i++) { s.r[i] = p.get(i)[0]; s.c[i] = p.get(i)[1]; }
                            s.dr = DR[d]; s.dc = DC[d];
                            s.color = rnd.nextInt(PALETTE.length);
                            lv.snakes.add(s);
                            for (int[] q : p) g[q[0]][q[1]] = id;
                            placed = true;
                            break;
                        }
                    }
                }
                if (!placed) for (int[] q : path) g[q[0]][q[1]] = -1;
            }
        }
        // Reverse order so first-placed... (order irrelevant to the player)
        for (Snake s : lv.snakes) prepare(s, rows, cols);
        return lv;
    }

    public static void prepare(Snake s, int rows, int cols) {
        int n = s.r.length;
        int hr = s.r[n - 1], hc = s.c[n - 1];
        int ray = 0, rr = hr + s.dr, cc = hc + s.dc;
        while (rr >= 0 && cc >= 0 && rr < rows && cc < cols) { ray++; rr += s.dr; cc += s.dc; }
        s.rayLen = ray + 1; // distance from head centre to just outside the board edge
        float poly = n - 1;
        s.polyLen = poly;
        s.extLen = s.rayLen + poly + 3;
        s.px = new float[n + 1]; s.py = new float[n + 1]; s.cum = new float[n + 1];
        for (int i = 0; i < n; i++) { s.px[i] = s.c[i] + 0.5f; s.py[i] = s.r[i] + 0.5f; }
        s.px[n] = s.px[n - 1] + s.dc * s.extLen;
        s.py[n] = s.py[n - 1] + s.dr * s.extLen;
        for (int i = 1; i <= n; i++) {
            s.cum[i] = s.cum[i - 1] + Math.abs(s.px[i] - s.px[i - 1]) + Math.abs(s.py[i] - s.py[i - 1]);
        }
    }

    static boolean solvable(Level lv) {
        int[][] g = new int[lv.rows][lv.cols];
        for (int[] row : g) Arrays.fill(row, -1);
        for (int i = 0; i < lv.snakes.size(); i++) {
            Snake s = lv.snakes.get(i);
            for (int k = 0; k < s.r.length; k++) g[s.r[k]][s.c[k]] = i;
        }
        boolean[] gone = new boolean[lv.snakes.size()];
        int left = gone.length;
        boolean prog = true;
        while (left > 0 && prog) {
            prog = false;
            for (int i = 0; i < gone.length; i++) {
                if (gone[i]) continue;
                Snake s = lv.snakes.get(i);
                int rr = s.r[s.r.length - 1] + s.dr, cc = s.c[s.c.length - 1] + s.dc;
                boolean ok = true;
                while (rr >= 0 && cc >= 0 && rr < lv.rows && cc < lv.cols) {
                    if (g[rr][cc] != -1) { ok = false; break; }
                    rr += s.dr; cc += s.dc;
                }
                if (ok) {
                    gone[i] = true; left--; prog = true;
                    for (int k = 0; k < s.r.length; k++) g[s.r[k]][s.c[k]] = -1;
                }
            }
        }
        return left == 0;
    }
}
