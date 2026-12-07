package com.example.printtrack.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Container supporting pinch-to-zoom, double-tap zoom toggle, and panning when zoomed.
 */
public class PinchZoomLayout extends FrameLayout {

    private static final float MIN_SCALE = 1.0f;
    private static final float MAX_SCALE = 3.5f;

    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;

    private float scaleFactor = MIN_SCALE;
    private float translateX = 0f;
    private float translateY = 0f;
    private float lastTouchX = 0f;
    private float lastTouchY = 0f;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private boolean isDragging = false;

    public PinchZoomLayout(@NonNull Context context) {
        this(context, null);
    }

    public PinchZoomLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public PinchZoomLayout(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(@NonNull ScaleGestureDetector detector) {
                float nextScale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, scaleFactor * detector.getScaleFactor()));
                if (nextScale != scaleFactor) {
                    scaleFactor = nextScale;
                    applyTransform();
                }
                return true;
            }
        });

        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                if (scaleFactor > 1.05f) {
                    scaleFactor = MIN_SCALE;
                    translateX = 0f;
                    translateY = 0f;
                } else {
                    scaleFactor = 2.0f;
                }
                applyTransform();
                return true;
            }
        });
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        scaleDetector.onTouchEvent(ev);
        gestureDetector.onTouchEvent(ev);
        if (ev.getPointerCount() > 1 || scaleDetector.isInProgress() || scaleFactor > 1.01f) {
            lastTouchX = ev.getX();
            lastTouchY = ev.getY();
            activePointerId = ev.getPointerId(0);
            isDragging = false;
            return true;
        }
        return super.onInterceptTouchEvent(ev);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);

        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                lastTouchX = event.getX();
                lastTouchY = event.getY();
                activePointerId = event.getPointerId(0);
                isDragging = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (!scaleDetector.isInProgress() && scaleFactor > 1.01f) {
                    int idx = event.findPointerIndex(activePointerId);
                    if (idx >= 0) {
                        float x = event.getX(idx);
                        float y = event.getY(idx);
                        if (isDragging) {
                            translateX += (x - lastTouchX);
                            translateY += (y - lastTouchY);
                            applyTransform();
                        }
                        lastTouchX = x;
                        lastTouchY = y;
                        isDragging = true;
                    }
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                int pointerIndex = event.getActionIndex();
                int pointerId = event.getPointerId(pointerIndex);
                if (pointerId == activePointerId) {
                    int newIndex = pointerIndex == 0 ? 1 : 0;
                    if (newIndex < event.getPointerCount()) {
                        lastTouchX = event.getX(newIndex);
                        lastTouchY = event.getY(newIndex);
                        activePointerId = event.getPointerId(newIndex);
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                activePointerId = MotionEvent.INVALID_POINTER_ID;
                isDragging = false;
                break;
        }
        return true;
    }

    private void applyTransform() {
        View child = getChildCount() > 0 ? getChildAt(0) : null;
        if (child == null) {
            return;
        }
        if (scaleFactor <= 1.01f) {
            scaleFactor = MIN_SCALE;
            translateX = 0f;
            translateY = 0f;
        } else {
            float maxOffsetX = Math.max(0f, (child.getWidth() * (scaleFactor - 1f)) / 2f);
            float maxOffsetY = Math.max(0f, (child.getHeight() * (scaleFactor - 1f)) / 2f);
            translateX = Math.max(-maxOffsetX, Math.min(maxOffsetX, translateX));
            translateY = Math.max(-maxOffsetY, Math.min(maxOffsetY, translateY));
        }

        child.setScaleX(scaleFactor);
        child.setScaleY(scaleFactor);
        child.setTranslationX(translateX);
        child.setTranslationY(translateY);
    }
}
