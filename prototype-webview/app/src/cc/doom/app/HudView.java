package cc.doom.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

// Bottom status bar: HEALTH (battery) · AMMO (posts scrolled) · FACE · TIME (session) · RELOAD
public class HudView extends View {
    static final int BLACK = 0xFF0A0000, RED = 0xFFB01010, DARK = 0xFF2A0404, ORANGE = 0xFFFF6A00, BONE = 0xFFE8D8B0, GREY = 0xFF5A4A3A;
    Runnable onReload;
    int health = -1;
    double ammo;
    final long start = SystemClock.elapsedRealtime();
    String status; long statusUntil;
    long pumpFlash;
    final Paint p = new Paint();
    final Random rnd = new Random();

    public HudView(Context c) { super(c); p.setAntiAlias(false); p.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)); }

    void addAmmo(double screens) { ammo += screens; invalidate(); }
    void setStatus(String s) { status = s; statusUntil = SystemClock.elapsedRealtime() + 5000; invalidate(); }

    // ---- face: our own horned skull-demon, 16x16, wrecks itself over the session ----
    static final String[] BASE = {
        "O..............O",
        "OO............OO",
        ".OO..BBBBBB..OO.",
        "..OOBBBBBBBBOO..",
        "...BBBBBBBBBB...",
        "..BBBBBBBBBBBB..",
        "..BBKKKBBKKKBB..",
        "..BBKYKBBKYKBB..",
        "..BBKKKBBKKKBB..",
        "..BBBBBKKBBBBB..",
        "...BBBBKKBBBB...",
        "...BBBBBBBBBB...",
        "....BKBKBKBKB...",
        "....BBBBBBBBB...",
        ".....SBBBBBS....",
        "................"};
    // cumulative damage layers, '.' = keep
    static final String[][] DAMAGE = {
        { // 1 · 10 min: tired, bags under eyes
        "................", "................", "................", "................", "................", "................",
        "................", "................", "................", "....SSS..SSS....", "................", "................",
        "................", "................", "................", "................"},
        { // 2 · 20 min: forehead crack, left eye bleeds
        "................", "................", "................", ".........K......", "........KK......", ".........K......",
        "................", "................", "................", ".....R..........", ".....R..........", ".....R..........",
        "................", "................", "................", "................"},
        { // 3 · 35 min: bloodshot right eye, tooth knocked out, right horn cracked
        "...............D", "..............D.", "................", "................", "..........K.....", "...........K....",
        "................", "..........R.....", "................", "..........R.....", ".....R....R.....", ".....D....R.....",
        "......K.........", ".....RR.........", "................", "................"},
        { // 4 · 60 min: WRECKED — X eyes, horn gone, blood everywhere
        "...............K", "..............KK", ".............K..", "...R......K.....", "...R.....K......", "..........K.....",
        "................", "....RKR..RKR....", "................", "..R..R....R..R..", "..R..R....R.....", ".....D....D.....",
        "......K.K.......", ".....RRRRR......", ".....DRRRRD.....", "....D..R..D....."},
    };
    static final int[] STAGE_MIN = {10, 20, 35, 60};

    int stage(long mins) { int s = 0; for (int m : STAGE_MIN) if (mins >= m) s++; return s; }

    static int color(char ch) {
        switch (ch) {
            case 'O': return 0xFFFF6A00; case 'B': return 0xFFE8D8B0; case 'S': return 0xFFA89870;
            case 'K': return 0xFF000000; case 'Y': return 0xFFFFD040; case 'R': return 0xFFD01818;
            case 'D': return 0xFF600808;
        }
        return 0;
    }

    void drawFace(Canvas c, float cx, float cy, float size, int stage) {
        char[][] g = new char[16][];
        for (int y = 0; y < 16; y++) g[y] = BASE[y].toCharArray();
        for (int s = 0; s < stage; s++)
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++) { char d = DAMAGE[s][y].charAt(x); if (d != '.') g[y][x] = d; }
        if (stage >= 1 && (SystemClock.elapsedRealtime() / 400) % 12 == 0) { // blink
            for (int x : new int[]{5, 10}) g[7][x] = 'K';
        }
        float px = size / 16f;
        float jx = stage >= 4 ? rnd.nextInt(3) - 1 : 0; // wrecked = twitchy
        float ox = cx - size / 2 + jx * px * 0.5f, oy = cy - size / 2;
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int col = color(g[y][x]); if (col == 0) continue;
            p.setColor(col);
            c.drawRect(ox + x * px, oy + y * px, ox + (x + 1) * px, oy + (y + 1) * px, p);
        }
    }

    // ---- draw ----
    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        c.drawColor(DARK);
        p.setColor(RED); c.drawRect(0, 0, w, 3, p);
        float cell = w / 5f;
        long secs = (SystemClock.elapsedRealtime() - start) / 1000;
        String time = secs >= 3600 ? String.format("%d:%02d:%02d", secs / 3600, secs / 60 % 60, secs % 60)
                                   : String.format("%d:%02d", secs / 60, secs % 60);
        boolean flashing = SystemClock.elapsedRealtime() < pumpFlash;
        cellBox(c, 0, cell, h);
        stat(c, 0 * cell, cell, h, health < 0 ? "??" : health + "%", "HEALTH", health >= 0 && health <= 15 ? RED : ORANGE);
        cellBox(c, 1 * cell, cell, h);
        stat(c, 1 * cell, cell, h, String.valueOf((int) (ammo / 0.8)), "AMMO", ORANGE);
        drawFace(c, 2.5f * cell, h / 2f + 1, Math.min(cell, h) - 8, stage(secs / 60));
        cellBox(c, 3 * cell, cell, h);
        stat(c, 3 * cell, cell, h, time, "TIME", secs >= 3600 ? RED : ORANGE);
        // RELOAD button
        p.setColor(flashing ? ORANGE : BLACK);
        c.drawRect(4 * cell + 4, 8, w - 4, h - 4, p);
        p.setColor(flashing ? BONE : RED);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4);
        c.drawRect(4 * cell + 4, 8, w - 4, h - 4, p);
        p.setStyle(Paint.Style.FILL);
        text(c, "RELOAD", 4.5f * cell, h / 2f + 4, h * 0.2f, flashing ? BLACK : ORANGE);
        text(c, "⟳", 4.5f * cell, h * 0.85f, h * 0.18f, flashing ? BLACK : BONE);
        // status strip
        if (status != null && SystemClock.elapsedRealtime() < statusUntil) {
            p.setColor(0xE0000000); c.drawRect(0, 3, 4 * cell, h * 0.34f, p);
            text(c, status, 2 * cell, h * 0.27f, h * 0.2f, BONE);
        }
        if (flashing || (status != null && SystemClock.elapsedRealtime() < statusUntil) || stage(secs / 60) >= 4) postInvalidateDelayed(80);
    }

    void cellBox(Canvas c, float x, float cell, int h) {
        p.setColor(BLACK); c.drawRect(x + 4, 8, x + cell - 4, h - 4, p);
    }

    void stat(Canvas c, float x, float cell, int h, String big, String label, int col) {
        text(c, big, x + cell / 2, h * 0.58f, h * 0.36f, col);
        text(c, label, x + cell / 2, h * 0.88f, h * 0.17f, GREY);
    }

    void text(Canvas c, String s, float cx, float baseline, float size, int col) {
        p.setTextSize(size); p.setColor(col); p.setTextAlign(Paint.Align.CENTER);
        float max = getWidth() / 5f - 10;
        if (p.measureText(s) > max && s.length() > 8) p.setTextSize(size * max / p.measureText(s));
        c.drawText(s, cx, baseline, p);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP && e.getX() > getWidth() * 4f / 5f && onReload != null) onReload.run();
        return true;
    }

    // ---- shotgun pump: two synthesized clacks, no sample files ----
    void pump() {
        pumpFlash = SystemClock.elapsedRealtime() + 350;
        invalidate();
        new Thread(() -> {
            int sr = 22050, n = sr * 45 / 100;
            short[] buf = new short[n];
            Random r = new Random(7);
            clack(buf, r, 0, sr, 0.9, 0.55);           // "chk" — pump back
            clack(buf, r, sr * 20 / 100, sr, 1.0, 0.35); // "CHK" — pump forward, lower
            AudioTrack t = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(n * 2).setTransferMode(AudioTrack.MODE_STATIC).build();
            t.write(buf, 0, n);
            t.play();
            try { Thread.sleep(600); } catch (InterruptedException ignored) {}
            t.release();
        }).start();
    }

    // filtered noise burst + low thump, fast decay
    static void clack(short[] buf, Random r, int at, int sr, double amp, double bright) {
        int len = sr * 9 / 100; double lp = 0;
        for (int i = 0; i < len && at + i < buf.length; i++) {
            double env = Math.exp(-i / (sr * 0.012));
            lp += bright * ((r.nextDouble() * 2 - 1) - lp);
            double thump = Math.sin(2 * Math.PI * 110 * i / sr) * Math.exp(-i / (sr * 0.03));
            double v = amp * (lp * env * 0.9 + thump * 0.5);
            buf[at + i] = (short) Math.max(-32767, Math.min(32767, buf[at + i] + v * 26000));
        }
    }
}
