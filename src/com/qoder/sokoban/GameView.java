package com.qoder.sokoban;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import java.util.Random;

public class GameView extends View {

    private static final String PREFS = "sokoban";

    private static final int C_BG_TOP = 0xFF0D131B;
    private static final int C_BG_BOT = 0xFF17222F;
    private static final int C_PANEL = 0xFF141C27;
    private static final int C_PANEL_EDGE = 0xFF26374C;
    private static final int C_FLOOR_A = 0xFF1C2735;
    private static final int C_FLOOR_B = 0xFF192330;
    private static final int C_WALL = 0xFF3A4B65;
    private static final int C_WALL_HI = 0xFF5B7398;
    private static final int C_WALL_LO = 0xFF29374B;
    private static final int C_GOAL = 0xFFE9B44C;
    private static final int C_GOLD = 0xFFFFD166;
    private static final int C_TEXT = 0xFFEAF2FB;
    private static final int C_TEXT_DIM = 0xFF93A7BE;
    private static final int C_BTN = 0xFF1C2838;
    private static final int C_BTN_EDGE = 0xFF2C3F56;
    private static final int C_BTN_PRESSED = 0xFF2B4460;

    private static final int ID_UP = 0, ID_RIGHT = 1, ID_DOWN = 2, ID_LEFT = 3;
    private static final int ID_UNDO = 4, ID_RESTART = 5, ID_LEVELS = 6;
    private static final int ID_WIN_REPLAY = 10, ID_WIN_NEXT = 11;
    private static final int ID_LVL_CLOSE = 12, ID_LVL_PREV = 13, ID_LVL_NEXT = 14;
    private static final int ID_LVL_CELL = 20;

    private static final long ANIM_MS = 115;
    private static final int PER_PAGE = 25;

    private static final int[] CONFETTI_COLORS = {
            0xFFFFD166, 0xFF4FD1E8, 0xFFFF8A65, 0xFFA5E887, 0xFFFFFFFF, 0xFF9FB8FF
    };

    private final float density;
    private final SharedPreferences prefs;
    private final String[][] levels = Levels.LEVELS;
    private final int total = levels.length;

    private final boolean[] completed = new boolean[total];
    private final int[] best = new int[total];
    private int completedCount;

    private Game game;
    private int levelIndex;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface tfBold = Typeface.create("sans-serif", Typeface.BOLD);
    private final Typeface tfMedium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final RectF tmpRect = new RectF();

    private float W, H;
    private float topInset, bottomInset;
    private float hudTop, hudH;
    private float boardLeft, boardTop, cell, boardW, boardH;
    private final RectF boardRect = new RectF();
    private final RectF[] dpadRects = {new RectF(), new RectF(), new RectF(), new RectF()};
    private final RectF undoRect = new RectF();
    private final RectF restartRect = new RectF();
    private final RectF levelsRect = new RectF();
    private float dpadCx, dpadCy, dpadArm;
    private float controlsTop, controlsH;

    private boolean animating;
    private long animStart;
    private int animPFrom, animPTo, animBFrom = -1, animBTo = -1;
    private int facing = Game.DOWN;

    private boolean win;
    private long winAt;
    private int winMoves, winPushes;
    private boolean newBest;
    private final RectF winPanel = new RectF();
    private final RectF winReplay = new RectF();
    private final RectF winNext = new RectF();

    private boolean levelSelect;
    private int page;
    private int pageCount = 1;
    private float lvlCellSize;
    private final RectF lvlPanel = new RectF();
    private final RectF lvlClose = new RectF();
    private final RectF lvlPrev = new RectF();
    private final RectF lvlNext = new RectF();
    private final RectF[] lvlCells = new RectF[PER_PAGE];

    private Confetti[] confetti;
    private final Random rnd = new Random();
    private long lastFrame;

    private int pressedId = -1;
    private long pressedAt;

    private boolean boardTouch;
    private float downX, downY;

    public GameView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        for (int i = 0; i < PER_PAGE; i++) lvlCells[i] = new RectF();

        loadPrefs();
        levelIndex = Math.max(0, Math.min(total - 1, prefs.getInt("level", 0)));
        startLevel(levelIndex);

        setFocusable(true);
        setFocusableInTouchMode(true);
        setKeepScreenOn(true);
    }

    private float dp(float v) {
        return v * density;
    }

    // ------------------------------------------------------------------ state

    private void loadPrefs() {
        String s = prefs.getString("done", "");
        if (!s.isEmpty()) {
            for (String t : s.split(",")) {
                try {
                    int i = Integer.parseInt(t.trim());
                    if (i >= 0 && i < total) completed[i] = true;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        completedCount = 0;
        for (boolean b : completed) if (b) completedCount++;
        for (int i = 0; i < total; i++) best[i] = prefs.getInt("best_" + i, -1);
    }

    private String doneString() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < total; i++) {
            if (completed[i]) sb.append(i).append(',');
        }
        return sb.toString();
    }

    private void persistProgress() {
        prefs.edit()
                .putString("done", doneString())
                .putInt("best_" + levelIndex, best[levelIndex])
                .apply();
    }

    private void startLevel(int idx) {
        levelIndex = Math.max(0, Math.min(total - 1, idx));
        game = new Game(levels[levelIndex]);
        prefs.edit().putInt("level", levelIndex).apply();
        win = false;
        levelSelect = false;
        animating = false;
        animBFrom = -1;
        animBTo = -1;
        facing = Game.DOWN;
        pressedId = -1;
        confetti = null;
        if (W > 0) layoutAll((int) W, (int) H);
        invalidate();
    }

    // ----------------------------------------------------------------- layout

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutAll(w, h);
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        topInset = insets.getSystemWindowInsetTop();
        bottomInset = insets.getSystemWindowInsetBottom();
        if (W > 0) layoutAll((int) W, (int) H);
        return insets;
    }

    private void layoutAll(int w, int h) {
        W = w;
        H = h;
        float margin = dp(16);
        hudTop = topInset + dp(8);
        hudH = dp(52);

        controlsH = Math.min(dp(188), Math.max(dp(146), h * 0.265f));
        controlsTop = H - bottomInset - controlsH;

        int cols = game.maxCol - game.minCol + 1;
        int rows = game.maxRow - game.minRow + 1;
        float areaTop = hudTop + hudH;
        float areaH = controlsTop - areaTop - dp(4);
        float availW = W - margin * 2 - dp(16);

        cell = Math.min(availW / cols, (areaH - dp(8)) / rows);
        cell = Math.min(cell, dp(56));
        if (cell < dp(8)) cell = dp(8);

        boardW = cell * cols;
        boardH = cell * rows;
        boardLeft = (W - boardW) / 2f;
        boardTop = areaTop + Math.max(0, (areaH - boardH) / 2f);
        boardRect.set(boardLeft - dp(8), boardTop - dp(8),
                boardLeft + boardW + dp(8), boardTop + boardH + dp(8));

        float size = Math.min(dp(168), Math.min(W * 0.46f, controlsH - dp(14)));
        float btnW = W - margin * 2 - size - dp(16);
        btnW = Math.min(dp(106), btnW);
        if (btnW < dp(72)) {
            btnW = dp(72);
            size = Math.max(dp(112), W - margin * 2 - btnW - dp(16));
        }
        float totalW = size + dp(16) + btnW;
        float left = (W - totalW) / 2f;
        float top = controlsTop + (controlsH - size) / 2f;

        dpadArm = size / 3f;
        dpadRects[ID_UP].set(left + dpadArm, top, left + 2 * dpadArm, top + dpadArm);
        dpadRects[ID_RIGHT].set(left + 2 * dpadArm, top + dpadArm, left + 3 * dpadArm, top + 2 * dpadArm);
        dpadRects[ID_DOWN].set(left + dpadArm, top + 2 * dpadArm, left + 2 * dpadArm, top + 3 * dpadArm);
        dpadRects[ID_LEFT].set(left, top + dpadArm, left + dpadArm, top + 2 * dpadArm);
        dpadCx = left + 1.5f * dpadArm;
        dpadCy = top + 1.5f * dpadArm;

        float bx = left + size + dp(16);
        float bh = (size - dp(20)) / 3f;
        undoRect.set(bx, top, bx + btnW, top + bh);
        restartRect.set(bx, top + bh + dp(10), bx + btnW, top + 2 * bh + dp(10));
        levelsRect.set(bx, top + 2 * bh + dp(20), bx + btnW, top + 3 * bh + dp(20));

        // win card
        float pw = Math.min(W - dp(48), dp(360));
        float ph = Math.min(dp(340), H - dp(40));
        float px = (W - pw) / 2f;
        float py = (H - ph) / 2f;
        winPanel.set(px, py, px + pw, py + ph);
        float bw = (pw - dp(40) - dp(12)) / 2f;
        winReplay.set(px + dp(20), py + ph - dp(20) - dp(54), px + dp(20) + bw, py + ph - dp(20));
        winNext.set(px + dp(32) + bw, py + ph - dp(20) - dp(54), px + pw - dp(20), py + ph - dp(20));

        // level select card
        float lpW = Math.min(W - dp(32), dp(420));
        float pad = dp(18);
        float gap = dp(8);
        float headerH = dp(62);
        float footerH = dp(52);
        float cs = Math.min((lpW - pad * 2 - gap * 4) / 5f, dp(54));
        float availGridH = H - dp(48) - headerH - footerH;
        cs = Math.min(cs, (availGridH - gap * 4) / 5f);
        if (cs < dp(30)) cs = dp(30);
        lvlCellSize = cs;
        float gridW = cs * 5 + gap * 4;
        float gridH = cs * 5 + gap * 4;
        float lpH = headerH + gridH + footerH + dp(8);
        float lpx = (W - lpW) / 2f;
        float lpy = (H - lpH) / 2f;
        lvlPanel.set(lpx, lpy, lpx + lpW, lpy + lpH);
        lvlClose.set(lpx + lpW - dp(40), lpy + dp(12), lpx + lpW - dp(12), lpy + dp(40));
        float gridLeft = lpx + (lpW - gridW) / 2f;
        float gridTop = lpy + headerH;
        for (int i = 0; i < PER_PAGE; i++) {
            int rr = i / 5, cc = i % 5;
            float x = gridLeft + cc * (cs + gap);
            float y = gridTop + rr * (cs + gap);
            lvlCells[i].set(x, y, x + cs, y + cs);
        }
        lvlPrev.set(lpx + dp(18), lpy + lpH - dp(46), lpx + dp(54), lpy + lpH - dp(10));
        lvlNext.set(lpx + lpW - dp(54), lpy + lpH - dp(46), lpx + lpW - dp(18), lpy + lpH - dp(10));

        pageCount = Math.max(1, (total + PER_PAGE - 1) / PER_PAGE);
        if (page >= pageCount) page = pageCount - 1;
    }

    private float cxOf(int idx) {
        return boardLeft + (idx % game.w - game.minCol) * cell + cell / 2f;
    }

    private float cyOf(int idx) {
        return boardTop + (idx / game.w - game.minRow) * cell + cell / 2f;
    }

    // ------------------------------------------------------------------ draw

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (pressedId >= 0 && now - pressedAt > 120) pressedId = -1;

        drawBackground(c);
        drawHud(c);
        drawBoard(c, now);
        drawControls(c);

        boolean winReady = win && now - winAt > 480;
        if (winReady) {
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(0xAA000000);
            c.drawRect(0, 0, W, H, fill);
        }
        if (win && now - winAt < 5000) drawConfetti(c, dt, now);
        if (winReady) drawWinCard(c, now);
        if (levelSelect) drawLevelSelect(c);

        if (animating || pressedId >= 0 || (win && now - winAt < 5000)) {
            postInvalidateOnAnimation();
        }
    }

    private void drawBackground(Canvas c) {
        fill.setStyle(Paint.Style.FILL);
        fill.setAlpha(255);
        fill.setShader(new LinearGradient(0, 0, 0, H, C_BG_TOP, C_BG_BOT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, fill);
        fill.setShader(new RadialGradient(W / 2f, Math.max(dp(90), boardTop + boardH * 0.4f),
                Math.max(W, H) * 0.75f, new int[]{0x1C3A7FA8, 0x00000000},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, fill);
        fill.setShader(null);
    }

    private void drawHud(Canvas c) {
        float margin = dp(16);
        drawText(c, "第 " + (levelIndex + 1) + " 关", margin, hudTop + dp(22), dp(21), C_TEXT, true, Paint.Align.LEFT);
        String sub = "已通过 " + completedCount + " / " + total
                + (best[levelIndex] >= 0 ? "   最佳 " + best[levelIndex] + " 步" : "");
        drawText(c, sub, margin, hudTop + dp(42), dp(11.5f), C_TEXT_DIM, false, Paint.Align.LEFT);

        String s1 = "步 " + game.moves;
        String s2 = "推 " + game.pushes;
        float fs = dp(12);
        float h = dp(25);
        float w2 = tw(s2, fs, true) + dp(20);
        float w1 = tw(s1, fs, true) + dp(20);
        float right = W - margin;
        float cy = hudTop + dp(16);
        pill(c, right - w2, cy - h / 2, right, cy + h / 2, s2, fs);
        right -= w2 + dp(8);
        pill(c, right - w1, cy - h / 2, right, cy + h / 2, s1, fs);
    }

    private void pill(Canvas c, float l, float t, float r, float b, String s, float fs) {
        float rad = (b - t) / 2f;
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xFF182433);
        c.drawRoundRect(l, t, r, b, rad, rad, fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(0xFF2A3B52);
        c.drawRoundRect(l, t, r, b, rad, rad, stroke);
        drawTextCentered(c, s, (l + r) / 2f, (t + b) / 2f, fs, 0xFFCFE0F2, true);
    }

    private void drawBoard(Canvas c, long now) {
        // panel shadow + body
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0x44000000);
        c.drawRoundRect(boardRect.left, boardRect.top + dp(5), boardRect.right,
                boardRect.bottom + dp(5), dp(18), dp(18), fill);
        fill.setColor(C_PANEL);
        c.drawRoundRect(boardRect, dp(18), dp(18), fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1.2f));
        stroke.setColor(C_PANEL_EDGE);
        c.drawRoundRect(boardRect, dp(18), dp(18), stroke);

        for (int r = game.minRow; r <= game.maxRow; r++) {
            for (int col = game.minCol; col <= game.maxCol; col++) {
                int i = r * game.w + col;
                if (!game.inside[i]) continue;
                float x = boardLeft + (col - game.minCol) * cell;
                float y = boardTop + (r - game.minRow) * cell;
                if (game.wall[i]) {
                    drawWall(c, x, y);
                } else {
                    drawFloor(c, x, y, ((r + col) & 1) == 0);
                    if (game.goal[i]) drawGoal(c, x + cell / 2f, y + cell / 2f);
                }
            }
        }

        float t = 1f;
        if (animating) {
            long el = now - animStart;
            if (el >= ANIM_MS) {
                animating = false;
            } else {
                t = ease(el / (float) ANIM_MS);
            }
        }
        int skip = animating ? animBTo : -1;

        float boxSize = cell * 0.84f;
        for (int i = 0; i < game.box.length; i++) {
            if (!game.box[i] || i == skip) continue;
            drawCrate(c, cxOf(i), cyOf(i), boxSize, game.boxOnGoal(i));
        }
        if (animating && animBFrom >= 0) {
            float bx = cxOf(animBFrom) + (cxOf(animBTo) - cxOf(animBFrom)) * t;
            float by = cyOf(animBFrom) + (cyOf(animBTo) - cyOf(animBFrom)) * t;
            drawCrate(c, bx, by, boxSize, animBTo >= 0 && game.goal[animBTo]);
        }

        float pxc = cxOf(game.player), pyc = cyOf(game.player);
        if (animating) {
            pxc = cxOf(animPFrom) + (cxOf(animPTo) - cxOf(animPFrom)) * t;
            pyc = cyOf(animPFrom) + (cyOf(animPTo) - cyOf(animPFrom)) * t;
        }
        drawPlayer(c, pxc, pyc, facing);
    }

    private float ease(float t) {
        float u = 1f - t;
        return 1f - u * u * u;
    }

    private void drawFloor(Canvas c, float x, float y, boolean even) {
        tmpRect.set(x + cell * 0.03f, y + cell * 0.03f, x + cell * 0.97f, y + cell * 0.97f);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(even ? C_FLOOR_A : C_FLOOR_B);
        c.drawRoundRect(tmpRect, cell * 0.12f, cell * 0.12f, fill);
    }

    private void drawWall(Canvas c, float x, float y) {
        tmpRect.set(x + cell * 0.02f, y + cell * 0.02f, x + cell * 0.98f, y + cell * 0.98f);
        float rad = cell * 0.16f;
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(C_WALL);
        c.drawRoundRect(tmpRect, rad, rad, fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeWidth(Math.max(dp(1f), cell * 0.05f));
        stroke.setColor(C_WALL_HI);
        c.drawLine(x + cell * 0.17f, y + cell * 0.13f, x + cell * 0.83f, y + cell * 0.13f, stroke);
        stroke.setColor(C_WALL_LO);
        c.drawLine(x + cell * 0.17f, y + cell * 0.88f, x + cell * 0.83f, y + cell * 0.88f, stroke);
        if (cell > dp(26)) {
            stroke.setStrokeWidth(Math.max(dp(0.8f), cell * 0.018f));
            stroke.setColor(0xFF33435B);
            c.drawLine(x + cell * 0.12f, y + cell * 0.5f, x + cell * 0.88f, y + cell * 0.5f, stroke);
        }
    }

    private void drawGoal(Canvas c, float cx, float cy) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0x22F2C14E);
        c.drawCircle(cx, cy, cell * 0.33f, fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(dp(1.4f), cell * 0.045f));
        stroke.setColor(C_GOAL);
        c.drawCircle(cx, cy, cell * 0.23f, stroke);
        fill.setColor(0xFFF6CC6A);
        c.drawCircle(cx, cy, cell * 0.075f, fill);
    }

    private void drawCrate(Canvas c, float cx, float cy, float size, boolean onGoal) {
        float half = size / 2f;
        float rad = size * 0.16f;
        if (onGoal) {
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(3));
            stroke.setColor(0x55FFD166);
            c.drawRoundRect(cx - half - dp(3), cy - half - dp(3), cx + half + dp(3),
                    cy + half + dp(3), rad * 1.4f, rad * 1.4f, stroke);
        }
        tmpRect.set(cx - half, cy - half, cx + half, cy + half);
        fill.setStyle(Paint.Style.FILL);
        fill.setAlpha(255);
        fill.setShader(new LinearGradient(cx, cy - half, cx, cy + half,
                0xFFEDB477, 0xFFB87A3E, Shader.TileMode.CLAMP));
        c.drawRoundRect(tmpRect, rad, rad, fill);
        fill.setShader(null);

        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(dp(1.2f), size * 0.035f));
        stroke.setColor(onGoal ? C_GOLD : 0xFF7C4F27);
        c.drawRoundRect(tmpRect, rad, rad, stroke);

        c.save();
        Path clip = new Path();
        clip.addRoundRect(tmpRect, rad, rad, Path.Direction.CW);
        c.clipPath(clip);
        stroke.setStrokeWidth(Math.max(dp(1f), size * 0.045f));
        stroke.setColor(0x668B5A31);
        c.drawLine(tmpRect.left + size * 0.10f, tmpRect.top + size * 0.10f,
                tmpRect.right - size * 0.10f, tmpRect.bottom - size * 0.10f, stroke);
        c.drawLine(tmpRect.right - size * 0.10f, tmpRect.top + size * 0.10f,
                tmpRect.left + size * 0.10f, tmpRect.bottom - size * 0.10f, stroke);
        stroke.setStrokeWidth(Math.max(dp(1f), size * 0.05f));
        stroke.setColor(0x4D8B5A31);
        c.drawLine(tmpRect.left, cy, tmpRect.right, cy, stroke);
        c.restore();

        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0x99F6D6A8);
        float nr = Math.max(dp(1f), size * 0.032f);
        float o = size * 0.14f;
        c.drawCircle(tmpRect.left + o, tmpRect.top + o, nr, fill);
        c.drawCircle(tmpRect.right - o, tmpRect.top + o, nr, fill);
        c.drawCircle(tmpRect.left + o, tmpRect.bottom - o, nr, fill);
        c.drawCircle(tmpRect.right - o, tmpRect.bottom - o, nr, fill);

        fill.setColor(0x33FFFFFF);
        tmpRect.set(cx - half * 0.55f, cy - half * 0.9f, cx + half * 0.55f, cy - half * 0.6f);
        c.drawRoundRect(tmpRect, tmpRect.height() / 2f, tmpRect.height() / 2f, fill);

        if (onGoal) {
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(dp(1.6f), size * 0.045f));
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setColor(C_GOLD);
            float sx = cx + half * 0.58f, sy = cy - half * 0.62f, s = size * 0.10f;
            c.drawLine(sx - s, sy, sx, sy - s, stroke);
            c.drawLine(sx, sy - s, sx + s, sy, stroke);
        }
    }

    private void drawPlayer(Canvas c, float cx, float cy, int face) {
        float R = cell * 0.315f;
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0x66000000);
        c.drawOval(cx - R * 0.95f, cy + R * 0.72f, cx + R * 0.95f, cy + R * 1.05f, fill);

        fill.setShader(new RadialGradient(cx - R * 0.35f, cy - R * 0.45f, R * 1.75f,
                new int[]{0xFFC2F5FF, 0xFF5FCBEF, 0xFF2E93C4},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        fill.setAlpha(255);
        c.drawCircle(cx, cy, R, fill);
        fill.setShader(null);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1.4f));
        stroke.setColor(0xFF0E4B63);
        c.drawCircle(cx, cy, R, stroke);

        if (face != Game.UP) {
            float ex = R * 0.36f, ey = -R * 0.14f;
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(Color.WHITE);
            c.drawCircle(cx - ex, cy + ey, R * 0.27f, fill);
            c.drawCircle(cx + ex, cy + ey, R * 0.27f, fill);
            float px = 0, py = 0;
            if (face == Game.LEFT) px = -R * 0.09f;
            else if (face == Game.RIGHT) px = R * 0.09f;
            else if (face == Game.DOWN) py = R * 0.07f;
            fill.setColor(0xFF12303F);
            c.drawCircle(cx - ex + px, cy + ey + py, R * 0.13f, fill);
            c.drawCircle(cx + ex + px, cy + ey + py, R * 0.13f, fill);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(1.6f));
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setColor(0xFF12303F);
            tmpRect.set(cx - R * 0.22f, cy + R * 0.10f, cx + R * 0.22f, cy + R * 0.50f);
            c.drawArc(tmpRect, 18, 144, false, stroke);
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(0x33FF7A86);
            c.drawCircle(cx - ex * 1.35f, cy + R * 0.24f, R * 0.12f, fill);
            c.drawCircle(cx + ex * 1.35f, cy + R * 0.24f, R * 0.12f, fill);
        } else {
            // back view: a little tuft
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(1.6f));
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setColor(0xFF1D7396);
            c.drawLine(cx, cy - R * 0.95f, cx, cy - R * 0.62f, stroke);
            c.drawLine(cx, cy - R * 0.75f, cx - R * 0.18f, cy - R * 0.88f, stroke);
            c.drawLine(cx, cy - R * 0.75f, cx + R * 0.18f, cy - R * 0.88f, stroke);
        }

        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0x66FFFFFF);
        c.drawCircle(cx - R * 0.38f, cy - R * 0.44f, R * 0.20f, fill);
    }

    private void drawControls(Canvas c) {
        for (int i = 0; i < 4; i++) {
            RectF b = dpadRects[i];
            boolean pressed = pressedId == i;
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(pressed ? C_BTN_PRESSED : C_BTN);
            float rad = dp(13);
            c.drawRoundRect(b, rad, rad, fill);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(1.1f));
            stroke.setColor(pressed ? 0xFF3F6287 : C_BTN_EDGE);
            c.drawRoundRect(b, rad, rad, stroke);
            drawChevron(c, b, i);
        }
        // center decoration
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xFF141E2B);
        c.drawCircle(dpadCx, dpadCy, dpadArm * 0.34f, fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(0xFF223247);
        c.drawCircle(dpadCx, dpadCy, dpadArm * 0.34f, stroke);
        drawTextCentered(c, "推", dpadCx, dpadCy, dp(16), 0xFF7F93AA, true);

        drawActionButton(c, undoRect, ID_UNDO, "撤销", 0, game.canUndo());
        drawActionButton(c, restartRect, ID_RESTART, "重开", 1, true);
        drawActionButton(c, levelsRect, ID_LEVELS, "选关", 2, true);
    }

    private void drawChevron(Canvas c, RectF b, int dir) {
        float cx = b.centerX(), cy = b.centerY();
        float a = Math.min(b.width(), b.height()) * 0.26f;
        c.save();
        c.rotate(dir * 90f, cx, cy);
        Path p = new Path();
        p.moveTo(cx - a, cy + a * 0.52f);
        p.lineTo(cx, cy - a * 0.54f);
        p.lineTo(cx + a, cy + a * 0.52f);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(2.6f));
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(0xFFC9DCF0);
        c.drawPath(p, stroke);
        c.restore();
    }

    private void drawActionButton(Canvas c, RectF b, int id, String label, int icon, boolean enabled) {
        boolean pressed = pressedId == id;
        float rad = dp(13);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(pressed ? C_BTN_PRESSED : C_BTN);
        c.drawRoundRect(b, rad, rad, fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1.1f));
        stroke.setColor(pressed ? 0xFF3F6287 : C_BTN_EDGE);
        c.drawRoundRect(b, rad, rad, stroke);

        int col = enabled ? 0xFFD7E6F5 : 0xFF55677B;
        float cy = b.centerY();
        float ix = b.left + dp(21);
        if (icon == 0) drawUndoIcon(c, ix, cy, dp(9), col);
        else if (icon == 1) drawRestartIcon(c, ix, cy, dp(9), col);
        else drawGridIcon(c, ix, cy, dp(9), col);

        drawTextV(c, label, b.left + dp(38), cy, dp(13.5f), col, true);
    }

    private void drawUndoIcon(Canvas c, float cx, float cy, float s, int color) {
        Path p = new Path();
        p.moveTo(cx + s * 0.85f, cy - s * 0.55f);
        p.cubicTo(cx + s * 0.15f, cy - s * 0.95f, cx - s * 0.75f, cy - s * 0.55f, cx - s * 0.75f, cy + s * 0.15f);
        p.moveTo(cx - s * 0.75f, cy + s * 0.15f);
        p.lineTo(cx - s * 1.05f, cy - s * 0.3f);
        p.moveTo(cx - s * 0.75f, cy + s * 0.15f);
        p.lineTo(cx - s * 0.35f, cy - s * 0.2f);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(2f));
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(color);
        c.drawPath(p, stroke);
    }

    private void drawRestartIcon(Canvas c, float cx, float cy, float s, int color) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(2f));
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(color);
        tmpRect.set(cx - s * 0.8f, cy - s * 0.8f, cx + s * 0.8f, cy + s * 0.8f);
        c.drawArc(tmpRect, -60, 290, false, stroke);
        float ax = cx + s * 0.8f * (float) Math.cos(Math.toRadians(-60));
        float ay = cy + s * 0.8f * (float) Math.sin(Math.toRadians(-60));
        Path p = new Path();
        p.moveTo(ax - s * 0.45f, ay - s * 0.15f);
        p.lineTo(ax, ay);
        p.lineTo(ax - s * 0.1f, ay + s * 0.45f);
        c.drawPath(p, stroke);
    }

    private void drawGridIcon(Canvas c, float cx, float cy, float s, int color) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(color);
        float q = s * 0.42f, gap = s * 0.18f;
        float left = cx - q - gap / 2f, top = cy - q - gap / 2f;
        c.drawRoundRect(left, top, left + q, top + q, dp(2), dp(2), fill);
        c.drawRoundRect(left + q + gap, top, left + 2 * q + gap, top + q, dp(2), dp(2), fill);
        c.drawRoundRect(left, top + q + gap, left + q, top + 2 * q + gap, dp(2), dp(2), fill);
        c.drawRoundRect(left + q + gap, top + q + gap, left + 2 * q + gap,
                top + 2 * q + gap, dp(2), dp(2), fill);
    }

    // -------------------------------------------------------------- overlays

    private void drawWinCard(Canvas c, long now) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xFF1A2536);
        c.drawRoundRect(winPanel, dp(24), dp(24), fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1.4f));
        stroke.setColor(0xFF30465F);
        c.drawRoundRect(winPanel, dp(24), dp(24), stroke);

        float cx = winPanel.centerX();
        float py = winPanel.top;
        float bw2 = winPanel.width();

        // badge
        float by = py + dp(44);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xFF173B39);
        c.drawCircle(cx, by, dp(21), fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1.5f));
        stroke.setColor(0xFF2E6F63);
        c.drawCircle(cx, by, dp(21), stroke);
        stroke.setStrokeWidth(dp(3));
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(0xFF7FE3CE);
        Path check = new Path();
        check.moveTo(cx - dp(8), by + dp(1));
        check.lineTo(cx - dp(2), by + dp(7));
        check.lineTo(cx + dp(9), by - dp(6));
        c.drawPath(check, stroke);

        drawTextCentered(c, "过关！", cx, py + dp(96), dp(33), C_GOLD, true);
        drawTextCentered(c, "第 " + (levelIndex + 1) + " 关", cx, py + dp(122), dp(12.5f), C_TEXT_DIM, false);

        float statY = py + dp(166);
        float[] xs = {winPanel.left + bw2 * 0.22f, cx, winPanel.left + bw2 * 0.78f};
        String[] labels = {"步数", "推动", "最佳"};
        int[] values = {winMoves, winPushes, best[levelIndex]};
        for (int i = 0; i < 3; i++) {
            drawTextCentered(c, labels[i], xs[i], statY, dp(11), C_TEXT_DIM, false);
            drawTextCentered(c, String.valueOf(values[i]), xs[i], statY + dp(26), dp(23), C_TEXT, true);
        }
        if (newBest) {
            drawTextCentered(c, "★ 新纪录 ★", cx, statY + dp(56), dp(12.5f), C_GOLD, true);
        }

        // buttons
        drawCardButton(c, winReplay, ID_WIN_REPLAY, "重玩", false);
        String nextLabel = levelIndex >= total - 1 ? "选关" : "下一关";
        drawCardButton(c, winNext, ID_WIN_NEXT, nextLabel, true);
    }

    private void drawCardButton(Canvas c, RectF b, int id, String label, boolean primary) {
        boolean pressed = pressedId == id;
        float rad = dp(15);
        int bg;
        int fg;
        if (primary) {
            bg = pressed ? 0xFFFFD98A : 0xFFF2C14E;
            fg = 0xFF33240A;
        } else {
            bg = pressed ? 0xFF2C4058 : 0xFF223146;
            fg = 0xFFD7E6F5;
        }
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(bg);
        c.drawRoundRect(b, rad, rad, fill);
        drawTextCentered(c, label, b.centerX(), b.centerY(), dp(15.5f), fg, true);
    }

    private void drawLevelSelect(Canvas c) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xB3000000);
        c.drawRect(0, 0, W, H, fill);

        fill.setColor(0xFF1A2536);
        c.drawRoundRect(lvlPanel, dp(24), dp(24), fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1.4f));
        stroke.setColor(0xFF30465F);
        c.drawRoundRect(lvlPanel, dp(24), dp(24), stroke);

        float pad = dp(18);
        drawText(c, "选择关卡", lvlPanel.left + pad, lvlPanel.top + dp(31), dp(18.5f), C_TEXT, true, Paint.Align.LEFT);
        drawText(c, "已通过 " + completedCount + " / " + total + " 关", lvlPanel.left + pad,
                lvlPanel.top + dp(51), dp(11), C_TEXT_DIM, false, Paint.Align.LEFT);

        // close
        fill.setColor(pressedId == ID_LVL_CLOSE ? 0xFF2C4058 : 0xFF223146);
        c.drawCircle(lvlClose.centerX(), lvlClose.centerY(), lvlClose.width() / 2f, fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(2));
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(0xFFB9CCDF);
        float q = dp(5.5f);
        c.drawLine(lvlClose.centerX() - q, lvlClose.centerY() - q,
                lvlClose.centerX() + q, lvlClose.centerY() + q, stroke);
        c.drawLine(lvlClose.centerX() + q, lvlClose.centerY() - q,
                lvlClose.centerX() - q, lvlClose.centerY() + q, stroke);

        int pageStart = page * PER_PAGE;
        float cs = lvlCellSize;
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = pageStart + i;
            if (idx >= total) break;
            RectF b = lvlCells[i];
            boolean done = completed[idx];
            boolean cur = idx == levelIndex;
            boolean pressed = pressedId == ID_LVL_CELL + i;
            int bg = done ? 0xFF173B39 : 0xFF1D2938;
            if (pressed) bg = 0xFF2B4460;
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(bg);
            c.drawRoundRect(b, dp(10), dp(10), fill);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(cur ? 2 : 1.1f));
            stroke.setColor(cur ? C_GOLD : (done ? 0xFF2E6F63 : C_BTN_EDGE));
            c.drawRoundRect(b, dp(10), dp(10), stroke);
            int tc = done ? 0xFF7FE3CE : 0xFFD3E2F2;
            drawTextCentered(c, String.valueOf(idx + 1), b.centerX(), b.centerY() - (done ? dp(2) : 0),
                    Math.min(dp(15), cs * 0.34f), tc, true);
            if (done) {
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(0xFF7FE3CE);
                c.drawCircle(b.centerX(), b.bottom - dp(9), dp(2.2f), fill);
            }
        }

        // footer
        drawNavArrow(c, lvlPrev, false, page > 0);
        drawNavArrow(c, lvlNext, true, page < pageCount - 1);
        int from = pageStart + 1;
        int to = Math.min(total, pageStart + PER_PAGE);
        drawTextCentered(c, "第 " + from + " - " + to + " 关", lvlPanel.centerX(),
                lvlPanel.bottom - dp(28), dp(11.5f), C_TEXT_DIM, false);
    }

    private void drawNavArrow(Canvas c, RectF b, boolean right, boolean enabled) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(pressedId == (right ? ID_LVL_NEXT : ID_LVL_PREV) ? 0xFF2C4058 : 0xFF223146);
        c.drawCircle(b.centerX(), b.centerY(), b.width() / 2f, fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(2.2f));
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(enabled ? 0xFFC9DCF0 : 0xFF4A5B70);
        float q = dp(4.5f);
        float cx = b.centerX(), cy = b.centerY();
        Path p = new Path();
        if (right) {
            p.moveTo(cx - q, cy - q);
            p.lineTo(cx + q * 0.7f, cy);
            p.lineTo(cx - q, cy + q);
        } else {
            p.moveTo(cx + q, cy - q);
            p.lineTo(cx - q * 0.7f, cy);
            p.lineTo(cx + q, cy + q);
        }
        c.drawPath(p, stroke);
    }

    // -------------------------------------------------------------- confetti

    private static class Confetti {
        float x, y, vx, vy, rot, vr, len, wid;
        int color;
    }

    private void spawnConfetti() {
        confetti = new Confetti[90];
        for (int i = 0; i < confetti.length; i++) {
            Confetti p = new Confetti();
            p.x = rnd.nextFloat() * W;
            p.y = -rnd.nextFloat() * H * 0.45f - dp(10);
            p.vx = (rnd.nextFloat() - 0.5f) * dp(70);
            p.vy = dp(150) + rnd.nextFloat() * dp(260);
            p.rot = rnd.nextFloat() * 360f;
            p.vr = (rnd.nextFloat() - 0.5f) * 760f;
            p.len = dp(5) + rnd.nextFloat() * dp(7);
            p.wid = p.len * 0.52f;
            p.color = CONFETTI_COLORS[rnd.nextInt(CONFETTI_COLORS.length)];
            confetti[i] = p;
        }
    }

    private void drawConfetti(Canvas c, float dt, long now) {
        if (confetti == null) return;
        boolean active = now - winAt < 3800;
        float fade = now - winAt < 3800 ? 1f : Math.max(0f, (5000f - (now - winAt)) / 1200f);
        fill.setStyle(Paint.Style.FILL);
        for (Confetti p : confetti) {
            if (active) {
                p.vy += dp(320) * dt;
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.rot += p.vr * dt;
                if (p.y > H + dp(20)) {
                    p.y = -dp(20);
                    p.x = rnd.nextFloat() * W;
                    p.vy = dp(150) + rnd.nextFloat() * dp(240);
                    p.vx = (rnd.nextFloat() - 0.5f) * dp(70);
                }
            }
            if (p.y < -dp(30)) continue;
            c.save();
            c.translate(p.x, p.y);
            c.rotate(p.rot);
            fill.setColor(p.color);
            fill.setAlpha((int) (255 * fade));
            c.drawRoundRect(-p.len / 2f, -p.wid / 2f, p.len / 2f, p.wid / 2f,
                    p.wid / 2f, p.wid / 2f, fill);
            c.restore();
        }
    }

    // -------------------------------------------------------------- actions

    private void doMove(int dir) {
        if (win || levelSelect) return;
        facing = dir;
        int res = game.move(dir);
        if (res == 0) {
            invalidate();
            return;
        }
        animPFrom = game.lastPlayerFrom;
        animPTo = game.lastPlayerTo;
        animBFrom = game.lastBoxFrom;
        animBTo = game.lastBoxTo;
        animStart = SystemClock.uptimeMillis();
        animating = true;
        if (res == 2) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        invalidate();
        if (game.solved()) triggerWin();
    }

    private void doUndo() {
        if (win || levelSelect) return;
        if (!game.undo()) return;
        animPFrom = game.lastPlayerFrom;
        animPTo = game.lastPlayerTo;
        animBFrom = game.lastBoxFrom;
        animBTo = game.lastBoxTo;
        animStart = SystemClock.uptimeMillis();
        animating = true;
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        invalidate();
    }

    private void doRestart() {
        if (levelSelect) return;
        game.reset();
        win = false;
        confetti = null;
        animating = false;
        facing = Game.DOWN;
        invalidate();
    }

    private void openLevels() {
        levelSelect = true;
        win = false;
        confetti = null;
        page = levelIndex / PER_PAGE;
        pressedId = -1;
        invalidate();
    }

    private void triggerWin() {
        win = true;
        winAt = SystemClock.uptimeMillis();
        winMoves = game.moves;
        winPushes = game.pushes;
        int prev = best[levelIndex];
        newBest = prev < 0 || winMoves < prev;
        if (newBest) best[levelIndex] = winMoves;
        if (!completed[levelIndex]) {
            completed[levelIndex] = true;
            completedCount++;
        }
        persistProgress();
        spawnConfetti();
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        invalidate();
    }

    private void press(int id) {
        pressedId = id;
        pressedAt = SystemClock.uptimeMillis();
        invalidate();
    }

    // --------------------------------------------------------------- input

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        long now = SystemClock.uptimeMillis();
        float x = e.getX(), y = e.getY();
        int action = e.getActionMasked();

        if (action == MotionEvent.ACTION_DOWN) {
            downX = x;
            downY = y;
            boardTouch = false;

            if (win && now - winAt > 480) {
                if (winReplay.contains(x, y)) {
                    press(ID_WIN_REPLAY);
                    startLevel(levelIndex);
                } else if (winNext.contains(x, y)) {
                    press(ID_WIN_NEXT);
                    if (levelIndex >= total - 1) openLevels();
                    else startLevel(levelIndex + 1);
                }
                return true;
            }
            if (levelSelect) {
                handleLevelSelectDown(x, y);
                return true;
            }
            for (int i = 0; i < 4; i++) {
                if (dpadRects[i].contains(x, y)) {
                    press(i);
                    doMove(i);
                    return true;
                }
            }
            if (undoRect.contains(x, y)) {
                if (game.canUndo()) {
                    press(ID_UNDO);
                    doUndo();
                }
                return true;
            }
            if (restartRect.contains(x, y)) {
                press(ID_RESTART);
                doRestart();
                return true;
            }
            if (levelsRect.contains(x, y)) {
                press(ID_LEVELS);
                openLevels();
                return true;
            }
            if (boardRect.contains(x, y)) {
                boardTouch = true;
            }
            return true;
        }

        if (action == MotionEvent.ACTION_UP) {
            if (boardTouch && !win && !levelSelect) {
                float dx = x - downX, dy = y - downY;
                float th = dp(18);
                if (Math.abs(dx) > th || Math.abs(dy) > th) {
                    if (Math.abs(dx) > Math.abs(dy)) doMove(dx > 0 ? Game.RIGHT : Game.LEFT);
                    else doMove(dy > 0 ? Game.DOWN : Game.UP);
                }
            }
            boardTouch = false;
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            boardTouch = false;
            return true;
        }
        return true;
    }

    private void handleLevelSelectDown(float x, float y) {
        if (lvlClose.contains(x, y)) {
            press(ID_LVL_CLOSE);
            levelSelect = false;
            invalidate();
            return;
        }
        if (lvlPrev.contains(x, y)) {
            if (page > 0) {
                press(ID_LVL_PREV);
                page--;
                invalidate();
            }
            return;
        }
        if (lvlNext.contains(x, y)) {
            if (page < pageCount - 1) {
                press(ID_LVL_NEXT);
                page++;
                invalidate();
            }
            return;
        }
        int pageStart = page * PER_PAGE;
        for (int i = 0; i < PER_PAGE; i++) {
            if (pageStart + i >= total) break;
            if (lvlCells[i].contains(x, y)) {
                startLevel(pageStart + i);
                return;
            }
        }
        if (!lvlPanel.contains(x, y)) {
            levelSelect = false;
            invalidate();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (win || levelSelect) {
            return super.onKeyDown(keyCode, event);
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_W:
                doMove(Game.UP);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_D:
                doMove(Game.RIGHT);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_S:
                doMove(Game.DOWN);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_A:
                doMove(Game.LEFT);
                return true;
            case KeyEvent.KEYCODE_Z:
            case KeyEvent.KEYCODE_U:
                doUndo();
                return true;
            case KeyEvent.KEYCODE_R:
                doRestart();
                return true;
            case KeyEvent.KEYCODE_L:
                openLevels();
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    public boolean handleBack() {
        if (win) {
            openLevels();
            return true;
        }
        if (levelSelect) {
            levelSelect = false;
            invalidate();
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- text

    private float tw(String s, float size, boolean bold) {
        txt.reset();
        txt.setAntiAlias(true);
        txt.setTextSize(size);
        txt.setTypeface(bold ? tfBold : tfMedium);
        return txt.measureText(s);
    }

    private void drawText(Canvas c, String s, float x, float baseline, float size,
                          int color, boolean bold, Paint.Align align) {
        txt.reset();
        txt.setAntiAlias(true);
        txt.setTextSize(size);
        txt.setTypeface(bold ? tfBold : tfMedium);
        txt.setColor(color);
        txt.setTextAlign(align);
        c.drawText(s, x, baseline, txt);
    }

    private void drawTextCentered(Canvas c, String s, float cx, float cy, float size,
                                  int color, boolean bold) {
        txt.reset();
        txt.setAntiAlias(true);
        txt.setTextSize(size);
        txt.setTypeface(bold ? tfBold : tfMedium);
        txt.setColor(color);
        txt.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = txt.getFontMetrics();
        c.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, txt);
    }

    private void drawTextV(Canvas c, String s, float x, float cy, float size,
                           int color, boolean bold) {
        txt.reset();
        txt.setAntiAlias(true);
        txt.setTextSize(size);
        txt.setTypeface(bold ? tfBold : tfMedium);
        txt.setColor(color);
        txt.setTextAlign(Paint.Align.LEFT);
        Paint.FontMetrics fm = txt.getFontMetrics();
        c.drawText(s, x, cy - (fm.ascent + fm.descent) / 2f, txt);
    }
}
