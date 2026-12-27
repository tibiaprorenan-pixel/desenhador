package com.desenhador;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;
import java.util.*;

public class DrawService extends AccessibilityService {
    private WindowManager wm;
    private LinearLayout panel;
    private View picker;
    private RectF area;
    private boolean running;
    private int job;

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() { stop(); }
    @Override public boolean onUnbind(Intent i) {
        stop(); closePicker();
        if (panel != null) wm.removeView(panel);
        panel = null;
        return false;
    }
    @Override protected void onServiceConnected() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        panel = new LinearLayout(this);
        add("Foto", () -> startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        add("Área", this::pick);
        add("Desenhar", this::draw);
        add("Parar", this::stop);
        add("↕", null);
        WindowManager.LayoutParams p = params(-2, -2);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        p.y = 80;
        // arrastar o botão ↕ move o painel
        panel.getChildAt(4).setOnTouchListener((v, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_MOVE) {
                p.y = Math.max(0, (int) ev.getRawY() - v.getHeight());
                wm.updateViewLayout(panel, p);
            }
            return true;
        });
        wm.addView(panel, p);
    }
    private void add(String text, Runnable r) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false);
        b.setMinWidth(0); b.setMinimumWidth(0);
        if (r != null) b.setOnClickListener(v -> r.run());
        panel.addView(b);
    }
    private WindowManager.LayoutParams params(int w, int h) {
        return new WindowManager.LayoutParams(w, h,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
    }
    private void say(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private void stop() { running = false; job++; }
    private void closePicker() { if (picker != null) wm.removeView(picker); picker = null; }

    private void pick() {
        stop(); closePicker();
        picker = new View(this) {
            float x0, y0, x1, y1, rx, ry;
            final Paint paint = new Paint();
            @Override protected void onDraw(Canvas c) {
                c.drawColor(0x33000000);
                paint.setColor(Color.RED); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(5);
                c.drawRect(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1), paint);
            }
            @Override public boolean onTouchEvent(MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    x0 = e.getX(); y0 = e.getY(); rx = e.getRawX(); ry = e.getRawY();
                }
                x1 = e.getX(); y1 = e.getY(); invalidate();
                if (e.getAction() == MotionEvent.ACTION_UP) {
                    RectF r = new RectF(rx, ry, e.getRawX(), e.getRawY());
                    r.sort();
                    if (r.width() > 50 && r.height() > 50) { area = r; closePicker(); say("Área marcada"); }
                }
                return true;
            }
        };
        wm.addView(picker, params(-1, -1));
    }

    private void draw() {
        if (area == null) { say("Marque a área primeiro"); return; }
        Bitmap src = BitmapFactory.decodeFile(getFileStreamPath("foto").getPath());
        if (src == null) { say("Escolha uma foto primeiro"); return; }
        stop(); closePicker();
        float k = 300f / Math.max(src.getWidth(), src.getHeight());
        int w = Math.max(3, (int) (src.getWidth() * k)), h = Math.max(3, (int) (src.getHeight() * k));
        List<List<int[]>> lines = trace(Bitmap.createScaledBitmap(src, w, h, true), w, h);
        if (lines.isEmpty()) { say("Nenhum traço encontrado"); return; }
        float s = Math.min(area.width() / w, area.height() / h);
        running = true;
        next(lines, 0, job, s, area.centerX() - w * s / 2, area.centerY() - h * s / 2);
    }
    private void next(List<List<int[]>> lines, int i, int id, float s, float dx, float dy) {
        if (!running || id != job) return;
        if (i >= lines.size()) { running = false; say("Desenho pronto"); return; }
        List<int[]> l = lines.get(i);
        Path path = new Path();
        path.moveTo(dx + l.get(0)[0] * s, dy + l.get(0)[1] * s);
        for (int n = 3; n < l.size(); n += 3) path.lineTo(dx + l.get(n)[0] * s, dy + l.get(n)[1] * s);
        int[] end = l.get(l.size() - 1);
        path.lineTo(dx + end[0] * s, dy + end[1] * s);
        GestureDescription g = new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path, 0, Math.min(5000, 60 + l.size() * 8))).build();
        boolean ok = dispatchGesture(g, new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription d) { next(lines, i + 1, id, s, dx, dy); }
            @Override public void onCancelled(GestureDescription d) { stop(); }
        }, null);
        if (!ok) { stop(); say("O celular recusou o toque"); }
    }

    private List<List<int[]>> trace(Bitmap b, int w, int h) {
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        float[] g = new float[w * h], m = new float[w * h];
        int[] dir = new int[w * h];
        for (int i = 0; i < px.length; i++) {
            int c = px[i], a = Color.alpha(c);
            g[i] = (.3f * Color.red(c) + .59f * Color.green(c) + .11f * Color.blue(c)) * a / 255 + 255 - a;
        }
        for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) {
            int k = y * w + x;
            float gx = g[k-w+1] + 2*g[k+1] + g[k+w+1] - g[k-w-1] - 2*g[k-1] - g[k+w-1];
            float gy = g[k+w-1] + 2*g[k+w] + g[k+w+1] - g[k-w-1] - 2*g[k-w] - g[k-w+1];
            m[k] = (float) Math.hypot(gx, gy);
            double an = (Math.toDegrees(Math.atan2(gy, gx)) + 180) % 180;
            dir[k] = an < 22.5 || an >= 157.5 ? 1 : an < 67.5 ? w + 1 : an < 112.5 ? w : w - 1;
        }
        boolean[] e = new boolean[w * h];
        for (int k = w; k < w * h - w; k++)
            e[k] = m[k] > 110 && m[k] >= m[k - dir[k]] && m[k] > m[k + dir[k]];
        List<List<int[]>> found = new ArrayList<>(), out = new ArrayList<>();
        for (int k = 0; k < e.length; k++) if (e[k]) {
            e[k] = false;
            List<int[]> line = walk(e, k, w);
            Collections.reverse(line);
            line.add(new int[]{k % w, k / w});
            line.addAll(walk(e, k, w));
            if (line.size() > 6) found.add(line);
        }
        int[] pos = {0, 0};
        while (!found.isEmpty()) {
            int best = 0; long bd = Long.MAX_VALUE;
            for (int i = 0; i < found.size(); i++) {
                int[] q = found.get(i).get(0);
                long d = (long) (q[0]-pos[0]) * (q[0]-pos[0]) + (long) (q[1]-pos[1]) * (q[1]-pos[1]);
                if (d < bd) { bd = d; best = i; }
            }
            List<int[]> l = found.remove(best);
            out.add(l);
            pos = l.get(l.size() - 1);
        }
        return out;
    }
    private List<int[]> walk(boolean[] e, int k, int w) {
        int[] nb = {1, w, -1, -w, w+1, w-1, -w-1, -w+1};
        List<int[]> out = new ArrayList<>();
        boolean more = true;
        while (more) {
            more = false;
            for (int o : nb) {
                int n = k + o;
                if (n >= 0 && n < e.length && e[n]) {
                    k = n; e[n] = false; out.add(new int[]{n % w, n / w}); more = true;
                    break;
                }
            }
        }
        return out;
    }
}
