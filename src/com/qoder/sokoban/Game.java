package com.qoder.sokoban;

/**
 * Pure game logic for one Sokoban level. No Android dependencies.
 */
final class Game {

    static final int UP = 0, RIGHT = 1, DOWN = 2, LEFT = 3;
    static final int[] DR = {-1, 0, 1, 0};
    static final int[] DC = {0, 1, 0, -1};

    final int w, h;
    final int boxCount;
    final boolean[] wall, goal, inside, box;
    final String[] rows;
    final int minRow, maxRow, minCol, maxCol;

    int player;
    int moves, pushes;

    int lastPlayerFrom = -1, lastPlayerTo = -1;
    int lastBoxFrom = -1, lastBoxTo = -1;

    private int[] hist = new int[256];
    private int hn = 0;

    Game(String[] levelRows) {
        rows = levelRows.clone();
        h = rows.length;
        int width = 0;
        for (String r : rows) width = Math.max(width, r.length());
        w = width;
        int n = w * h;
        wall = new boolean[n];
        goal = new boolean[n];
        inside = new boolean[n];
        box = new boolean[n];

        int boxes = 0;
        int p = -1;
        int rMin = Integer.MAX_VALUE, rMax = -1, cMin = Integer.MAX_VALUE, cMax = -1;
        for (int r = 0; r < h; r++) {
            String s = rows[r];
            for (int c = 0; c < s.length(); c++) {
                int i = r * w + c;
                char ch = s.charAt(c);
                inside[i] = true;
                if (ch == '#') wall[i] = true;
                if (ch == '.' || ch == '*' || ch == '+') goal[i] = true;
                if (ch == '$' || ch == '*') { box[i] = true; boxes++; }
                if (ch == '@' || ch == '+') p = i;
                if (r < rMin) rMin = r;
                if (r > rMax) rMax = r;
                if (c < cMin) cMin = c;
                if (c > cMax) cMax = c;
            }
        }
        minRow = rMin;
        maxRow = rMax;
        minCol = cMin;
        maxCol = cMax;
        boxCount = boxes;
        if (p < 0) throw new IllegalArgumentException("Level has no player");
        player = p;
    }

    boolean open(int r, int c) {
        if (r < 0 || r >= h || c < 0 || c >= w) return false;
        int i = r * w + c;
        return inside[i] && !wall[i];
    }

    /** @return 0 = blocked, 1 = walked, 2 = pushed a box */
    int move(int dir) {
        lastBoxFrom = lastBoxTo = -1;
        int r = player / w, c = player % w;
        int nr = r + DR[dir], nc = c + DC[dir];
        if (!open(nr, nc)) return 0;
        int ni = nr * w + nc;

        int boxFrom = -1, boxTo = -1;
        if (box[ni]) {
            int br = nr + DR[dir], bc = nc + DC[dir];
            if (!open(br, bc)) return 0;
            int bi = br * w + bc;
            if (box[bi]) return 0;
            box[ni] = false;
            box[bi] = true;
            boxFrom = ni;
            boxTo = bi;
            pushes++;
        }

        addHistory(player, boxTo);
        lastPlayerFrom = player;
        lastPlayerTo = ni;
        lastBoxFrom = boxFrom;
        lastBoxTo = boxTo;
        player = ni;
        moves++;
        return boxFrom >= 0 ? 2 : 1;
    }

    boolean canUndo() {
        return hn > 0;
    }

    boolean undo() {
        if (hn == 0) return false;
        hn--;
        int e = hist[hn];
        int oldP = e >>> 16;
        int boxDest = (e & 0xFFFF) - 1;
        lastBoxFrom = lastBoxTo = -1;
        if (boxDest >= 0) {
            box[boxDest] = false;
            box[player] = true;
            lastBoxFrom = boxDest;
            lastBoxTo = player;
            pushes--;
        }
        lastPlayerFrom = player;
        lastPlayerTo = oldP;
        player = oldP;
        moves--;
        return true;
    }

    private void addHistory(int playerPos, int boxTo) {
        int e = (playerPos << 16) | ((boxTo + 1) & 0xFFFF);
        if (hn == hist.length) {
            int[] n = new int[hist.length * 2];
            System.arraycopy(hist, 0, n, 0, hn);
            hist = n;
        }
        hist[hn++] = e;
    }

    boolean solved() {
        if (boxCount == 0) return false;
        int on = 0;
        for (int i = 0; i < box.length; i++) {
            if (box[i] && goal[i]) on++;
        }
        return on == boxCount;
    }

    boolean boxOnGoal(int i) {
        return box[i] && goal[i];
    }

    void reset() {
        java.util.Arrays.fill(box, false);
        int p = -1;
        for (int r = 0; r < h; r++) {
            String s = rows[r];
            for (int c = 0; c < s.length(); c++) {
                char ch = s.charAt(c);
                int i = r * w + c;
                if (ch == '$' || ch == '*') box[i] = true;
                if (ch == '@' || ch == '+') p = i;
            }
        }
        player = p;
        moves = 0;
        pushes = 0;
        hn = 0;
        lastPlayerFrom = lastPlayerTo = lastBoxFrom = lastBoxTo = -1;
    }
}
