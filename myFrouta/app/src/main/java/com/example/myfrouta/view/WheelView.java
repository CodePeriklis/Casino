package com.example.myfrouta.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

// Custom View that draws the multiplier wheel and exposes rotation targets for backend outcomes.
public class WheelView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] colors = {
            Color.rgb(111, 66, 193),
            Color.rgb(255, 193, 7),
            Color.rgb(236, 72, 153),
            Color.rgb(34, 211, 238),
            Color.rgb(124, 58, 237),
            Color.rgb(255, 112, 67),
            Color.rgb(46, 204, 113),
            Color.rgb(255, 235, 59)
    };
    private String[] labels = {"x0", "x1", "x2", "x5", "x0", "x3", "x1", "JACK"};
    private double[] segmentMultipliers = {0.0, 1.0, 2.0, 5.0, 0.0, 3.0, 1.0, 20.0};

    public WheelView(Context context) {
        super(context);
    }

    public WheelView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public WheelView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setWheelValues(double[] multipliers, int jackpotMultiplier) {
        // Rebuild the displayed segments from the backend risk multiplier array.
        if (multipliers == null || multipliers.length == 0) {
            return;
        }

        int jackpotSlots = jackpotMultiplier > 0 ? 1 : 0;
        labels = new String[multipliers.length + jackpotSlots];
        segmentMultipliers = new double[multipliers.length + jackpotSlots];

        for (int i = 0; i < multipliers.length; i++) {
            segmentMultipliers[i] = multipliers[i];
            labels[i] = formatMultiplier(multipliers[i]);
        }

        if (jackpotSlots == 1) {
            int index = labels.length - 1;
            segmentMultipliers[index] = jackpotMultiplier;
            labels[index] = "JACK x" + jackpotMultiplier;
        }

        invalidate();
    }

    public float rotationForMultiplier(double multiplier, float currentRotation, Random random) {
        // Pick a segment with the winning multiplier, then compute enough rotation for a full spin.
        int segmentIndex = pickSegmentIndex(multiplier, random);
        float sweep = 360f / segmentMultipliers.length;
        float segmentCenter = segmentIndex * sweep + sweep / 2f;
        float targetRotation = normalizeDegrees(270f - segmentCenter);
        float currentNormalized = normalizeDegrees(currentRotation);
        float delta = normalizeDegrees(targetRotation - currentNormalized);

        return currentRotation + 1440f + delta;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        // Keep the wheel square and centered regardless of the view's measured bounds.
        int size = Math.min(getWidth(), getHeight());
        float padding = 16f;
        float left = (getWidth() - size) / 2f + padding;
        float top = (getHeight() - size) / 2f + padding;
        float right = left + size - padding * 2f;
        float bottom = top + size - padding * 2f;

        RectF wheelRect = new RectF(left, top, right, bottom);
        float sweep = 360f / labels.length;

        for (int i = 0; i < labels.length; i++) {
            // Draw each segment and place its label along the segment center angle.
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(colors[i % colors.length]);
            canvas.drawArc(wheelRect, i * sweep, sweep, true, paint);

            paint.setColor(Color.WHITE);
            paint.setTextSize(labels.length > 9 ? 24f : 34f);
            paint.setFakeBoldText(true);
            paint.setTextAlign(Paint.Align.CENTER);

            float angle = (float) Math.toRadians(i * sweep + sweep / 2f);
            float radius = size * 0.28f;
            float cx = getWidth() / 2f + (float) Math.cos(angle) * radius;
            float cy = getHeight() / 2f + (float) Math.sin(angle) * radius;

            canvas.save();
            canvas.rotate(i * sweep + sweep / 2f + 90f, cx, cy);
            canvas.drawText(labels[i], cx, cy, paint);
            canvas.restore();
        }

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(10f);
        paint.setColor(Color.WHITE);
        canvas.drawOval(wheelRect, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, 34f, paint);

        paint.setColor(Color.rgb(111, 66, 193));
        canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, 22f, paint);
    }

    private int pickSegmentIndex(double multiplier, Random random) {
        // Some multipliers appear multiple times, so randomly choose one matching segment.
        List<Integer> matches = new ArrayList<>();

        for (int i = 0; i < segmentMultipliers.length; i++) {
            if (Math.abs(segmentMultipliers[i] - multiplier) < 0.0001) {
                matches.add(i);
            }
        }

        if (matches.isEmpty()) {
            return random.nextInt(segmentMultipliers.length);
        }

        return matches.get(random.nextInt(matches.size()));
    }

    private float normalizeDegrees(float degrees) {
        // Convert any rotation value into the 0..360 range used for target math.
        float normalized = degrees % 360f;
        return normalized < 0f ? normalized + 360f : normalized;
    }

    private String formatMultiplier(double multiplier) {
        // Whole-number multipliers look cleaner without a trailing decimal.
        if (Math.abs(multiplier - Math.rint(multiplier)) < 0.0001) {
            return String.format(Locale.US, "x%.0f", multiplier);
        }

        return String.format(Locale.US, "x%.1f", multiplier);
    }
}
