package com.example.myfrouta.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import com.example.myfrouta.R;

public class DiceFaceView extends View {
    private final Paint pipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int value = 1;

    public DiceFaceView(Context context) {
        super(context);
        init();
    }

    public DiceFaceView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public DiceFaceView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setBackgroundResource(R.drawable.dice_face_panel);
        setWillNotDraw(false);
        pipPaint.setColor(Color.rgb(7, 26, 51));
        pipPaint.setStyle(Paint.Style.FILL);
    }

    public void setValue(int value) {
        this.value = Math.max(1, Math.min(6, value));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float faceSize = Math.min(getWidth(), getHeight());
        if (faceSize <= 0f) {
            return;
        }

        float centerX = getWidth() / 2f;
        float centerY = getHeight() / 2f;
        float offset = faceSize * 0.23f;
        float radius = Math.max(dp(2), faceSize * 0.08f);

        float left = centerX - offset;
        float right = centerX + offset;
        float top = centerY - offset;
        float bottom = centerY + offset;

        if (value == 1 || value == 3 || value == 5) {
            drawPip(canvas, centerX, centerY, radius);
        }
        if (value >= 2) {
            drawPip(canvas, left, top, radius);
            drawPip(canvas, right, bottom, radius);
        }
        if (value >= 4) {
            drawPip(canvas, right, top, radius);
            drawPip(canvas, left, bottom, radius);
        }
        if (value == 6) {
            drawPip(canvas, left, centerY, radius);
            drawPip(canvas, right, centerY, radius);
        }
    }

    private void drawPip(Canvas canvas, float x, float y, float radius) {
        canvas.drawCircle(x, y, radius, pipPaint);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
