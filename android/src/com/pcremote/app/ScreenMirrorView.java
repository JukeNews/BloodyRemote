package com.pcremote.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

public class ScreenMirrorView extends View {
    public interface Listener {
        // action: 0=click, 3=double; button: 0=left, 1=right
        void onTapPc(int pcX, int pcY, int button, int action);
        void onZoomChanged(float scale);
    }

    private Bitmap bitmap;
    private int pcW = 1920;
    private int pcH = 1200;
    private boolean rightClickMode = false;
    private Listener listener;

    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint();
    private final Matrix baseMatrix = new Matrix();
    private final Matrix drawMatrix = new Matrix();
    private final Matrix invMatrix = new Matrix();
    private final float[] tmpPts = new float[2];

    private float userScale = 1.0f;
    private float panX = 0f;
    private float panY = 0f;
    private static final float MIN_SCALE = 1.0f;
    private static final float MAX_SCALE = 5.0f;

    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;

    private float lastPanX = 0f;
    private float lastPanY = 0f;
    private boolean multiTouchPanning = false;
    private float prevFocusX = 0f;
    private float prevFocusY = 0f;

    public ScreenMirrorView(Context ctx) {
        super(ctx);
        bgPaint.setColor(Color.BLACK);

        scaleDetector = new ScaleGestureDetector(ctx, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(ScaleGestureDetector d) {
                prevFocusX = d.getFocusX();
                prevFocusY = d.getFocusY();
                return true;
            }

            @Override
            public boolean onScale(ScaleGestureDetector d) {
                float factor = d.getScaleFactor();
                float oldScale = userScale;
                float newScale = clamp(oldScale * factor, MIN_SCALE, MAX_SCALE);
                float applied = newScale / oldScale;

                float fx = d.getFocusX();
                float fy = d.getFocusY();
                float cx = getWidth() * 0.5f;
                float cy = getHeight() * 0.5f;

                // Keep pinch focal point anchored + support 2-finger pan simultaneously
                float dxFocus = fx - prevFocusX;
                float dyFocus = fy - prevFocusY;
                prevFocusX = fx;
                prevFocusY = fy;

                panX = (panX + cx - fx) * applied + (fx - cx) + dxFocus;
                panY = (panY + cy - fy) * applied + (fy - cy) + dyFocus;
                userScale = newScale;
                clampPan();
                updateMatrix();
                invalidate();
                if (listener != null && Math.abs(newScale - oldScale) > 0.01f) {
                    listener.onZoomChanged(userScale);
                }
                return true;
            }
        });

        gestureDetector = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                dispatchPcTap(e.getX(), e.getY(), rightClickMode ? 1 : 0, 0);
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                dispatchPcTap(e.getX(), e.getY(), 0, 3);
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                dispatchPcTap(e.getX(), e.getY(), 1, 0);
            }
        });
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    public void setPcSize(int w, int h) {
        if (w > 0 && h > 0) {
            this.pcW = w;
            this.pcH = h;
        }
    }

    public void setRightClickMode(boolean enabled) {
        this.rightClickMode = enabled;
    }

    public float getZoomScale() {
        return userScale;
    }

    public void setFrame(Bitmap bmp) {
        if (bmp == null) return;
        boolean sizeChanged = (bitmap == null || bitmap.getWidth() != bmp.getWidth() || bitmap.getHeight() != bmp.getHeight());
        this.bitmap = bmp;
        if (sizeChanged) {
            updateMatrix();
        }
        invalidate();
    }

    public void resetZoom() {
        userScale = 1.0f;
        panX = 0f;
        panY = 0f;
        updateMatrix();
        invalidate();
        if (listener != null) listener.onZoomChanged(userScale);
    }

    private void dispatchPcTap(float viewX, float viewY, int button, int action) {
        if (bitmap == null || listener == null) return;
        updateMatrix();
        if (!drawMatrix.invert(invMatrix)) return;
        tmpPts[0] = viewX;
        tmpPts[1] = viewY;
        invMatrix.mapPoints(tmpPts);

        float bx = tmpPts[0];
        float by = tmpPts[1];
        float bw = bitmap.getWidth();
        float bh = bitmap.getHeight();
        if (bx < 0f || by < 0f || bx > bw || by > bh) return;

        int pcX = Math.round(clamp(bx / bw, 0f, 1f) * pcW);
        int pcY = Math.round(clamp(by / bh, 0f, 1f) * pcH);
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        listener.onTapPc(pcX, pcY, button, action);
    }

    private void updateMatrix() {
        baseMatrix.reset();
        drawMatrix.reset();
        if (bitmap == null || getWidth() <= 0 || getHeight() <= 0) return;

        float vw = getWidth();
        float vh = getHeight();
        float bw = bitmap.getWidth();
        float bh = bitmap.getHeight();

        float fitScale = Math.min(vw / bw, vh / bh);
        float tx = (vw - bw * fitScale) * 0.5f;
        float ty = (vh - bh * fitScale) * 0.5f;
        baseMatrix.setScale(fitScale, fitScale);
        baseMatrix.postTranslate(tx, ty);

        drawMatrix.set(baseMatrix);
        drawMatrix.postScale(userScale, userScale, vw * 0.5f, vh * 0.5f);
        drawMatrix.postTranslate(panX, panY);
    }

    private void clampPan() {
        if (bitmap == null || getWidth() <= 0 || getHeight() <= 0) return;
        if (userScale <= 1.001f) {
            userScale = 1.0f;
            panX = 0f;
            panY = 0f;
            return;
        }
        float vw = getWidth();
        float vh = getHeight();
        float bw = bitmap.getWidth();
        float bh = bitmap.getHeight();
        float fitScale = Math.min(vw / bw, vh / bh);
        float dispW = bw * fitScale * userScale;
        float dispH = bh * fitScale * userScale;

        float maxPanX = Math.max(0f, (dispW - vw) * 0.5f);
        float maxPanY = Math.max(0f, (dispH - vh) * 0.5f);
        panX = clamp(panX, -maxPanX, maxPanX);
        panY = clamp(panY, -maxPanY, maxPanY);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        clampPan();
        updateMatrix();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawRect(0, 0, getWidth(), getHeight(), bgPaint);
        if (bitmap != null && !bitmap.isRecycled()) {
            canvas.drawBitmap(bitmap, drawMatrix, paint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        scaleDetector.onTouchEvent(ev);
        gestureDetector.onTouchEvent(ev);

        int action = ev.getActionMasked();
        int count = ev.getPointerCount();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                lastPanX = ev.getX();
                lastPanY = ev.getY();
                multiTouchPanning = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                break;

            case MotionEvent.ACTION_POINTER_DOWN:
                multiTouchPanning = true;
                break;

            case MotionEvent.ACTION_MOVE:
                if (!scaleDetector.isInProgress() && count == 1 && !multiTouchPanning && userScale > 1.01f) {
                    float dx = ev.getX() - lastPanX;
                    float dy = ev.getY() - lastPanY;
                    panX += dx;
                    panY += dy;
                    clampPan();
                    updateMatrix();
                    invalidate();
                }
                if (count == 1) {
                    lastPanX = ev.getX();
                    lastPanY = ev.getY();
                }
                break;

            case MotionEvent.ACTION_POINTER_UP:
                if (count == 2) {
                    int remaining = ev.getActionIndex() == 0 ? 1 : 0;
                    lastPanX = ev.getX(remaining);
                    lastPanY = ev.getY(remaining);
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                multiTouchPanning = false;
                break;
        }
        return true;
    }
}
