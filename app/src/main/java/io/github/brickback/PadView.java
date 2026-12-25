package io.github.brickback;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import io.github.brickback.core.Control;
import io.github.brickback.core.Engine;
import io.github.brickback.core.Profile;
import java.util.HashMap;
import java.util.Map;

/**
 * The control board. In play mode it follows every finger separately; in edit mode controls are
 * moved and resized, snapping on the studs of the plate.
 */
final class PadView extends View {
    interface Listener {
        void onTouched();
        void onEdit(Control c);
    }

    private final Listener listener;
    private Profile profile;
    private Engine engine;
    private boolean editing;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF(), tmp = new RectF();
    private final float d;

    /** Size of one stud: the board always fills the screen, so studs are not always square. */
    private float cw, ch, cell;

    private final Map<Integer, Control> fingers = new HashMap<>();

    // edit gesture
    private Control held;
    private boolean resizing, dragged;
    private float downX, downY;
    private int startX, startY, startW, startH;

    PadView(Context c, Listener listener) {
        super(c);
        this.listener = listener;
        d = getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        setBackgroundColor(Palette.PLATE);
    }

    void show(Profile p, Engine e, boolean editing) {
        profile = p;
        engine = e;
        this.editing = editing;
        fingers.clear();
        held = null;
        layoutGrid();
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { layoutGrid(); }

    private void layoutGrid() {
        if (profile == null) return;
        cw = getWidth() / (float) profile.cols();
        ch = getHeight() / (float) profile.rows();
        cell = Math.min(cw, ch);
    }

    private RectF bounds(Control c, RectF out) {
        float m = 3 * d;
        out.set(c.x * cw + m, c.y * ch + m, (c.x + c.w) * cw - m, (c.y + c.h) * ch - m);
        return out;
    }

    // ---- drawing ----

    @Override
    protected void onDraw(Canvas g) {
        if (profile == null) return;
        fill.setColor(Palette.PLATE_STUD);
        for (int y = 0; y < profile.rows(); y++) {
            for (int x = 0; x < profile.cols(); x++) {
                g.drawCircle((x + 0.5f) * cw, (y + 0.5f) * ch, cell * 0.29f, fill);
            }
        }
        for (Control c : profile.controls) if (c != held) drawControl(g, c);
        if (held != null) drawControl(g, held);
        if (engine != null && !editing) {
            // A sequence ends by itself: keep looking while one is running, to switch its button off.
            for (Control c : profile.controls) {
                if (c.type == Control.Type.BUTTON && c.action == Control.Action.SEQUENCE && engine.isOn(c)) { postInvalidateDelayed(100); break; }
            }
        }
    }

    private void drawControl(Canvas g, Control c) {
        bounds(c, r);
        int color = Palette.brick(c.color);
        switch (c.type) {
            case SLIDER: drawSlider(g, c, color); break;
            case JOYSTICK: drawJoystick(g, c, color); break;
            default: drawButton(g, c, color);
        }
        if (!editing) return;
        bounds(c, r);
        boolean bad = c == held && !profile.free(c);
        line.setColor(bad ? Palette.STOP : c == held ? Palette.ACCENT : 0x80FFFFFF);
        line.setStrokeWidth((c == held ? 3 : 1.5f) * d);
        g.drawRoundRect(r, 8 * d, 8 * d, line);
        float s = Math.min(14 * d, cell * 0.6f);
        fill.setColor(Palette.ACCENT);
        g.drawCircle(r.right - s * 0.6f, r.bottom - s * 0.6f, s * 0.6f, fill);
    }

    /** A brick seen from slightly above: darker lower edge, sunk when pressed. */
    private void brick(Canvas g, RectF b, int color, boolean down) {
        float edge = Math.min(6 * d, b.height() * 0.14f), rad = 7 * d;
        fill.setColor(Palette.shade(color, 0.62f));
        g.drawRoundRect(b, rad, rad, fill);
        fill.setColor(down ? Palette.shade(color, 0.86f) : color);
        tmp.set(b.left, b.top + (down ? edge * 0.7f : 0), b.right, b.bottom - (down ? edge * 0.3f : edge));
        g.drawRoundRect(tmp, rad, rad, fill);
    }

    private void drawButton(Canvas g, Control c, int color) {
        boolean on = engine != null && !editing && engine.isOn(c);
        boolean stays = c.action == Control.Action.SEQUENCE || c.action == Control.Action.SOUND && c.loop
                || c.action == Control.Action.OUTPUT && c.toggle;
        boolean down = on || !editing && fingers.containsValue(c);
        brick(g, r, stays && !on && !editing ? Palette.shade(color, 0.7f) : color, down);
        int ink = Palette.on(stays && !on && !editing ? Palette.shade(color, 0.7f) : color);
        String s = c.label.isEmpty() ? "…" : c.label;
        label(g, s, r.centerX(), r.centerY() + (down ? 2 * d : 0), r.width() - 14 * d, Math.min(17 * d, r.height() * 0.32f), ink);
        if (stays) { // small light showing whether it is on
            fill.setColor(on ? 0xFFFFFFFF : 0x55000000);
            g.drawCircle(r.right - 11 * d, r.top + 11 * d + (down ? 3 * d : 0), 4 * d, fill);
        }
    }

    private void drawSlider(Canvas g, Control c, int color) {
        well(g);
        float v = engine == null || editing ? 0 : engine.y(c);
        boolean vert = c.vertical();
        float cap = 20 * d;
        String s = c.label;
        String pct = Math.round(v * 100) + " %";
        float size = Math.min(14 * d, r.width() * 0.19f);
        RectF track = track(c);
        float along = vert ? track.height() : track.width();
        float zero = c.forwardOnly ? 0 : 0.5f;
        float pos = c.forwardOnly ? v : (v + 1) / 2;
        // groove, and the part between zero and the thumb
        float th = 5 * d;
        fill.setColor(0xFF111415);
        if (vert) tmp.set(track.centerX() - th, track.top, track.centerX() + th, track.bottom);
        else tmp.set(track.left, track.centerY() - th, track.right, track.centerY() + th);
        g.drawRoundRect(tmp, th, th, fill);
        fill.setColor(color);
        float a = Math.min(zero, pos), b = Math.max(zero, pos);
        if (vert) tmp.set(track.centerX() - th, track.bottom - b * along, track.centerX() + th, track.bottom - a * along);
        else tmp.set(track.left + a * along, track.centerY() - th, track.left + b * along, track.centerY() + th);
        g.drawRect(tmp, fill);
        fill.setColor(Palette.MUTED);
        if (vert) g.drawRect(track.centerX() - 14 * d, track.bottom - zero * along - d, track.centerX() + 14 * d, track.bottom - zero * along + d, fill);
        else g.drawRect(track.left + zero * along - d, track.centerY() - 14 * d, track.left + zero * along + d, track.centerY() + 14 * d, fill);
        // thumb: a two-stud brick
        float cx = vert ? track.centerX() : track.left + pos * along, cy = vert ? track.bottom - pos * along : track.centerY();
        float tw = vert ? Math.min(r.width() * 0.72f, 76 * d) : 40 * d, tt = vert ? 40 * d : Math.min(track.height() * 0.95f, 76 * d);
        RectF thumb = new RectF(cx - tw / 2, cy - tt / 2, cx + tw / 2, cy + tt / 2);
        brick(g, thumb, color, false);
        fill.setColor(Palette.shade(color, 1.15f));
        float off = (vert ? tw : tt) / 4, sr = Math.min(9 * d, off * 0.7f);
        g.drawCircle(cx - (vert ? off : 0), cy - 2 * d - (vert ? 0 : off), sr, fill);
        g.drawCircle(cx + (vert ? off : 0), cy - 2 * d + (vert ? 0 : off), sr, fill);
        if (vert) {
            label(g, s, r.centerX(), r.top + cap * 0.75f, r.width() - 10 * d, size, Palette.TEXT);
            label(g, pct, r.centerX(), r.bottom - cap * 0.65f, r.width() - 10 * d, size, Palette.MUTED);
        } else {
            label(g, s.isEmpty() ? pct : s + "  " + pct, r.centerX(), r.top + cap * 0.65f, r.width() - 14 * d, Math.min(14 * d, r.height() * 0.2f), Palette.TEXT);
        }
    }

    private RectF track(Control c) {
        RectF b = bounds(c, new RectF());
        if (c.vertical()) return new RectF(b.left, b.top + 52 * d, b.right, b.bottom - 44 * d);
        return new RectF(b.left + 30 * d, b.top + 24 * d, b.right - 30 * d, b.bottom - 6 * d);
    }

    private void drawJoystick(Canvas g, Control c, int color) {
        well(g);
        label(g, c.label, r.centerX(), r.top + 14 * d, r.width() - 12 * d, 14 * d, Palette.TEXT);
        float[] j = stick(c);
        fill.setColor(0xFF111415);
        g.drawCircle(j[0], j[1], j[2], fill);
        line.setColor(Palette.LINE);
        line.setStrokeWidth(1.5f * d);
        g.drawLine(j[0] - j[2] * 0.85f, j[1], j[0] + j[2] * 0.85f, j[1], line);
        g.drawLine(j[0], j[1] - j[2] * 0.85f, j[0], j[1] + j[2] * 0.85f, line);
        float x = engine == null || editing ? 0 : engine.x(c), y = engine == null || editing ? 0 : engine.y(c);
        float len = (float) Math.hypot(x, y), k = len > 1 ? 1 / len : 1;
        float tr = j[2] * 0.36f, cx = j[0] + x * k * (j[2] - tr), cy = j[1] - y * k * (j[2] - tr);
        fill.setColor(Palette.shade(color, 0.62f));
        g.drawCircle(cx, cy + 4 * d, tr, fill);
        fill.setColor(color);
        g.drawCircle(cx, cy, tr, fill);
        fill.setColor(Palette.shade(color, 1.15f));
        g.drawCircle(cx, cy - d, tr * 0.6f, fill);
    }

    /** Centre x, centre y, radius. */
    private float[] stick(Control c) {
        RectF b = bounds(c, new RectF());
        float top = b.top + 26 * d;
        return new float[]{b.centerX(), (top + b.bottom - 6 * d) / 2, Math.min(b.width() - 12 * d, b.bottom - 6 * d - top) / 2};
    }

    private void well(Canvas g) {
        fill.setColor(Palette.CARD);
        g.drawRoundRect(r, 9 * d, 9 * d, fill);
    }

    private void label(Canvas g, String s, float cx, float cy, float width, float size, int color) {
        text.setColor(color);
        text.setTextSize(size);
        float w = text.measureText(s);
        if (w > width) text.setTextSize(Math.max(10 * d, size * width / w));
        CharSequence fit = TextUtils.ellipsize(s, text, width, TextUtils.TruncateAt.END);
        g.drawText(fit, 0, fit.length(), cx, cy - (text.ascent() + text.descent()) / 2, text);
    }

    // ---- touch ----

    private Control at(float x, float y) {
        for (int i = profile.controls.size() - 1; i >= 0; i--) {
            Control c = profile.controls.get(i);
            if (bounds(c, tmp).contains(x, y)) return c;
        }
        return null;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (profile == null) return false;
        return editing ? edit(e) : engine != null && play(e);
    }

    private boolean play(MotionEvent e) {
        int i = e.getActionIndex(), id = e.getPointerId(i);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                Control c = at(e.getX(i), e.getY(i));
                if (c == null || fingers.containsValue(c)) return true;
                fingers.put(id, c);
                if (c.type == Control.Type.BUTTON) {
                    engine.press(c, true, SystemClock.uptimeMillis());
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                } else {
                    follow(c, e.getX(i), e.getY(i));
                }
                break;
            }
            case MotionEvent.ACTION_MOVE:
                for (int p = 0; p < e.getPointerCount(); p++) {
                    Control c = fingers.get(e.getPointerId(p));
                    if (c != null && c.type != Control.Type.BUTTON) follow(c, e.getX(p), e.getY(p));
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                lift(fingers.remove(id));
                break;
            case MotionEvent.ACTION_CANCEL:
                for (Control c : fingers.values()) lift(c);
                fingers.clear();
                break;
            default:
                return true;
        }
        listener.onTouched();
        invalidate();
        return true;
    }

    private void lift(Control c) {
        if (c == null) return;
        if (c.type == Control.Type.BUTTON) engine.press(c, false, SystemClock.uptimeMillis());
        else engine.release(c);
    }

    private void follow(Control c, float x, float y) {
        if (c.type == Control.Type.JOYSTICK) {
            float[] j = stick(c);
            float vx = (x - j[0]) / (j[2] * 0.75f), vy = (j[1] - y) / (j[2] * 0.75f);
            float len = (float) Math.hypot(vx, vy);
            if (len < 0.12f) { vx = 0; vy = 0; } else if (len > 1.42f) { vx *= 1.42f / len; vy *= 1.42f / len; }
            engine.move(c, vx, vy); // corners reach 100 % on both axes
            return;
        }
        RectF t = track(c);
        float p = c.vertical() ? (t.bottom - y) / t.height() : (x - t.left) / t.width();
        p = Math.max(0, Math.min(1, p));
        float v = c.forwardOnly ? p : p * 2 - 1;
        engine.move(c, 0, Math.abs(v) < 0.07f ? 0 : v);
    }

    private boolean edit(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                held = at(x, y);
                if (held == null) return true;
                bounds(held, tmp);
                float grab = Math.max(30 * d, cell);
                resizing = x > tmp.right - grab && y > tmp.bottom - grab;
                dragged = false;
                downX = x; downY = y;
                startX = held.x; startY = held.y; startW = held.w; startH = held.h;
                break;
            case MotionEvent.ACTION_MOVE:
                if (held == null) return true;
                if (!dragged && Math.hypot(x - downX, y - downY) < ViewConfiguration.get(getContext()).getScaledTouchSlop()) return true;
                dragged = true;
                int dx = Math.round((x - downX) / cw), dy = Math.round((y - downY) / ch);
                if (resizing) {
                    boolean stick = held.type == Control.Type.JOYSTICK;
                    held.w = within(startW + dx, stick ? 5 : 3, profile.cols() - held.x);
                    held.h = within(startH + dy, stick ? 5 : 2, profile.rows() - held.y);
                } else {
                    held.x = within(startX + dx, 0, profile.cols() - held.w);
                    held.y = within(startY + dy, 0, profile.rows() - held.h);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                Control c = held;
                held = null;
                if (c != null) {
                    if (!profile.free(c)) { c.x = startX; c.y = startY; c.w = startW; c.h = startH; }
                    if (!dragged && e.getActionMasked() == MotionEvent.ACTION_UP) listener.onEdit(c);
                }
                break;
            default:
        }
        invalidate();
        return true;
    }

    private static int within(int v, int lo, int hi) { return Math.max(Math.min(lo, hi), Math.min(hi, v)); }
}
