package com.pcremote.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

public class TouchpadView extends View {
    public interface Listener {
        void onMove(int dx, int dy);
        void onScroll(int dx, int dy);
        void onClick(int button, int action); // button: 0=left,1=right; action: 0=click,1=down,2=up,3=double
    }

    private Listener listener;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private float lastX, lastY;
    private float scrollAccumX, scrollAccumY;
    private boolean moved;
    private boolean touching;
    private float touchX, touchY;
    private int maxPointers;
    private long lastTapTime;

    public TouchpadView(Context ctx) {
        super(ctx);
        bgPaint.setColor(UiKit.SURFACE);
        borderPaint.setColor(UiKit.BORDER);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1.2f));
        dotPaint.setColor(UiKit.BORDER);
        textPaint.setColor(UiKit.MUTED);
        textPaint.setTextSize(dp(13f));
        textPaint.setTextAlign(Paint.Align.CENTER);
        setContentDescription(ctx.getString(R.string.pad_one) + ". " + ctx.getString(R.string.pad_two));
        glowPaint.setColor(UiKit.withAlpha(UiKit.ACCENT, 0x33));
    }

    public void setListener(Listener l) { this.listener = l; }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    @Override
    protected void onDraw(Canvas canvas) {
        float r = dp(18f);
        rect.set(dp(1f), dp(1f), getWidth() - dp(1f), getHeight() - dp(1f));
        canvas.drawRoundRect(rect, r, r, bgPaint);
        canvas.drawRoundRect(rect, r, r, borderPaint);

        // Subtle tactile dot grid
        float step = dp(24f);
        float dotR = dp(1.1f);
        for (float y = step; y < getHeight() - step / 2; y += step) {
            for (float x = step; x < getWidth() - step / 2; x += step) {
                canvas.drawCircle(x, y, dotR, dotPaint);
            }
        }

        if (touching) {
            canvas.drawCircle(touchX, touchY, dp(28f), glowPaint);
        } else {
            canvas.drawText(getContext().getString(R.string.pad_one), getWidth()/2f, getHeight()/2f - dp(6), textPaint);
            canvas.drawText(getContext().getString(R.string.pad_two), getWidth()/2f, getHeight()/2f + dp(14), textPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        int count = e.getPointerCount();

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                touching = true;
                moved = false;
                maxPointers = 1;
                scrollAccumX = 0f;
                scrollAccumY = 0f;
                lastX = e.getX();
                lastY = e.getY();
                touchX = lastX;
                touchY = lastY;
                invalidate();
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                if (count > maxPointers) maxPointers = count;
                lastX = avgX(e);
                lastY = avgY(e);
                return true;

            case MotionEvent.ACTION_MOVE:
                float cx = avgX(e);
                float cy = avgY(e);
                float rawDx = cx - lastX;
                float rawDy = cy - lastY;
                lastX = cx;
                lastY = cy;
                touchX = cx;
                touchY = cy;

                if (Math.abs(rawDx) > 1.5f || Math.abs(rawDy) > 1.5f) {
                    moved = true;
                }

                if (count >= 2) {
                    scrollAccumX += rawDx;
                    scrollAccumY += rawDy;
                    float thresh = dp(18f);
                    int sy = (int) (scrollAccumY / thresh);
                    int sx = (int) (scrollAccumX / thresh);
                    if (sy != 0 || sx != 0) {
                        scrollAccumY -= sy * thresh;
                        scrollAccumX -= sx * thresh;
                        if (listener != null) listener.onScroll(sx, sy);
                    }
                } else {
                    float speed = (float) Math.hypot(rawDx, rawDy);
                    float gain = speed > 18f ? 2.4f : (speed > 7f ? 1.8f : 1.35f);
                    int dx = Math.round(rawDx * gain);
                    int dy = Math.round(rawDy * gain);
                    if ((dx != 0 || dy != 0) && listener != null) {
                        listener.onMove(dx, dy);
                    }
                }
                invalidate();
                return true;

            case MotionEvent.ACTION_POINTER_UP:
                if (count == 2) {
                    int remain = e.getActionIndex() == 0 ? 1 : 0;
                    lastX = e.getX(remain);
                    lastY = e.getY(remain);
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                touching = false;
                invalidate();
                if (!moved && action == MotionEvent.ACTION_UP && listener != null) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    if (maxPointers >= 2) {
                        listener.onClick(1, 0); // Right click
                    } else {
                        long now = System.currentTimeMillis();
                        if (now - lastTapTime < 260) {
                            listener.onClick(0, 3); // Double click
                            lastTapTime = 0;
                        } else {
                            listener.onClick(0, 0); // Left click
                            lastTapTime = now;
                        }
                    }
                }
                return true;
        }
        return super.onTouchEvent(e);
    }

    private float avgX(MotionEvent e) {
        float sum = 0;
        for (int i = 0; i < e.getPointerCount(); i++) sum += e.getX(i);
        return sum / e.getPointerCount();
    }

    private float avgY(MotionEvent e) {
        float sum = 0;
        for (int i = 0; i < e.getPointerCount(); i++) sum += e.getY(i);
        return sum / e.getPointerCount();
    }
}
