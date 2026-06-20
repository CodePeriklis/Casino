package com.example.myfrouta.view;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import com.example.myfrouta.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// Custom Plinko board: draws pegs/slots and animates the ball to the backend-selected result.
public class PlinkoBoardView extends View {

    public interface OnDropFinishedListener {
        // Called after the visual drop finishes so the Activity can reveal payout/balance.
        void onDropFinished();
    }

    private static final int SLOT_COUNT = 10;
    private static final int BLUE = Color.rgb(51, 51, 153);
    private static final int DEEP_BLUE = Color.rgb(12, 16, 82);
    private static final int ORANGE = Color.rgb(255, 167, 0);
    private static final long NORMAL_DROP_DURATION_MS = 3600L;
    private static final long JACKPOT_DROP_DURATION_MS = 4300L;

    private final Paint boardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pegPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint slotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint jackpotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ballPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF boardRect = new RectF();
    private final RectF scratchRect = new RectF();
    private final Rect sourceRect = new Rect();
    private final Path ballClipPath = new Path();

    private double[] multipliers = new double[]{
            0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 1.0, 1.5, 2.5, 3.5
    };
    private double jackpotMultiplier = 20.0;
    private Bitmap ballBitmap;
    private ValueAnimator activeAnimator;
    private OnDropFinishedListener listener;

    private float ballX;
    private float ballY;
    private float ballRadius;
    private int highlightedSlot = -1;
    private boolean jackpotHighlighted;
    private float glowPhase;

    public PlinkoBoardView(Context context) {
        super(context);
        init();
    }

    public PlinkoBoardView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public PlinkoBoardView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        // Software layer is required for Paint shadowLayer glows to render consistently.
        setLayerType(LAYER_TYPE_SOFTWARE, null);

        boardPaint.setStyle(Paint.Style.FILL);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(2));
        borderPaint.setColor(ORANGE);
        borderPaint.setShadowLayer(dp(8), 0f, 0f, Color.argb(190, 255, 167, 0));

        pegPaint.setStyle(Paint.Style.FILL);
        pegPaint.setColor(Color.rgb(120, 220, 255));
        pegPaint.setShadowLayer(dp(8), 0f, 0f, Color.argb(210, 255, 167, 0));

        textPaint.setColor(Color.WHITE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);

        jackpotPaint.setStyle(Paint.Style.FILL);
        jackpotPaint.setColor(Color.rgb(220, 38, 38));
        jackpotPaint.setShadowLayer(dp(14), 0f, 0f, Color.argb(230, 255, 100, 0));

        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(dp(3));
        glowPaint.setColor(Color.WHITE);
        glowPaint.setShadowLayer(dp(16), 0f, 0f, Color.argb(230, 255, 167, 0));

        ballBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.plinko_ball);
        if (ballBitmap != null) {
            sourceRect.set(0, 0, ballBitmap.getWidth(), ballBitmap.getHeight());
        }
    }

    public void setBoardValues(double[] newMultipliers, double newJackpotMultiplier) {
        // Store backend multiplier indexes 0..9; drawing maps bigger end values to the edges.
        if (newMultipliers != null && newMultipliers.length >= SLOT_COUNT) {
            multipliers = new double[SLOT_COUNT];
            System.arraycopy(newMultipliers, 0, multipliers, 0, SLOT_COUNT);
        }

        if (newJackpotMultiplier > 0.0) {
            jackpotMultiplier = newJackpotMultiplier;
        }

        highlightedSlot = -1;
        jackpotHighlighted = false;
        invalidate();
    }

    public void setOnDropFinishedListener(OnDropFinishedListener listener) {
        this.listener = listener;
    }

    public void resetBall() {
        // Return the board to its idle state before a new server response is animated.
        cancelAnimation();
        computeBoardRect();
        ballRadius = computeBallRadius();
        ballX = boardRect.centerX();
        ballY = boardRect.top + boardRect.height() * 0.09f;
        highlightedSlot = -1;
        jackpotHighlighted = false;
        glowPhase = 0f;
        invalidate();
    }

    public void startDropToSlot(int selectedIndex) {
        // Backend selectedIndex stays unchanged; convert it to the current visual slot position.
        if (selectedIndex < 0 || selectedIndex >= SLOT_COUNT) {
            return;
        }

        int visualSlot = visualSlotForBackendIndex(selectedIndex);

        cancelAnimation();
        computeBoardRect();
        ballRadius = computeBallRadius();
        highlightedSlot = -1;
        jackpotHighlighted = false;

        List<PointF> points = buildNormalPath(visualSlot);
        animateAlong(points, NORMAL_DROP_DURATION_MS, () -> {
            highlightedSlot = visualSlot;
            jackpotHighlighted = false;
            glowPhase = 1f;
            invalidate();
            notifyFinished();
        });
    }

    public void startJackpotDrop() {
        // Jackpot has a separate side-pocket path instead of using one of the 10 bottom slots.
        cancelAnimation();
        computeBoardRect();
        ballRadius = computeBallRadius();
        highlightedSlot = -1;
        jackpotHighlighted = false;

        List<PointF> points = buildJackpotPath();
        animateAlong(points, JACKPOT_DROP_DURATION_MS, () -> {
            highlightedSlot = -1;
            jackpotHighlighted = true;
            glowPhase = 1f;
            invalidate();
            notifyFinished();
        });
    }

    public int getSlotColor(double multiplier, double maxMultiplier) {
        // Color communicates multiplier strength without changing the backend probabilities.
        if (Math.abs(multiplier) < 0.0001) {
            return Color.rgb(25, 34, 68);
        }
        if (Math.abs(multiplier - maxMultiplier) < 0.0001) {
            return Color.rgb(215, 38, 56);
        }
        if (multiplier <= 0.5) {
            return Color.rgb(0, 178, 216);
        }
        if (multiplier <= 1.5) {
            return Color.rgb(64, 185, 96);
        }
        if (multiplier <= 2.5) {
            return ORANGE;
        }
        return Color.rgb(235, 82, 26);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        resetBall();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        // Recompute geometry from current view bounds so orientation/layout changes stay correct.
        computeBoardRect();
        if (ballRadius <= 0f) {
            ballRadius = computeBallRadius();
        }

        drawBoard(canvas);
        drawPegs(canvas);
        drawJackpotPocket(canvas);
        drawSlots(canvas);
        drawBall(canvas);
    }

    private void drawBoard(Canvas canvas) {
        // Draw the dark blue casino board with a glowing orange border.
        boardPaint.setShader(new LinearGradient(
                boardRect.left,
                boardRect.top,
                boardRect.right,
                boardRect.bottom,
                new int[]{
                        Color.argb(238, 16, 20, 90),
                        Color.argb(232, 51, 51, 153),
                        Color.argb(238, 7, 10, 52)
                },
                null,
                Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(boardRect, dp(18), dp(18), boardPaint);
        boardPaint.setShader(null);
        canvas.drawRoundRect(boardRect, dp(18), dp(18), borderPaint);
    }

    private void drawPegs(Canvas canvas) {
        // Pegs are decorative/scripted; they do not run physics or decide the result.
        int rows = 8;
        float startY = boardRect.top + boardRect.height() * 0.17f;
        float rowGap = boardRect.height() * 0.071f;
        float pegRadius = Math.max(dp(3), Math.min(dp(6), boardRect.width() * 0.012f));

        for (int row = 0; row < rows; row++) {
            int count = row + 3;
            float spacing = boardRect.width() / (count + 1.8f);
            float y = startY + row * rowGap;
            float startX = boardRect.centerX() - spacing * (count - 1) / 2f;

            for (int col = 0; col < count; col++) {
                float x = startX + col * spacing;
                int alpha = 185 + (row % 2) * 40;
                pegPaint.setColor(Color.argb(alpha, 120, 225, 255));
                canvas.drawCircle(x, y, pegRadius, pegPaint);
            }
        }
    }

    private void drawSlots(Canvas canvas) {
        // Draw visual pockets with high-end multiplier array values on the outer edges.
        float maxMultiplier = (float) maxMultiplier();
        float gap = dp(2);
        float slotTop = getSlotTop();
        float slotBottom = boardRect.bottom - dp(10);
        float slotWidth = boardRect.width() / SLOT_COUNT;

        for (int index = 0; index < SLOT_COUNT; index++) {
            float left = boardRect.left + index * slotWidth + gap;
            float right = boardRect.left + (index + 1) * slotWidth - gap;
            scratchRect.set(left, slotTop, right, slotBottom);

            double slotMultiplier = multipliers[backendIndexForVisualSlot(index)];
            int slotColor = getSlotColor(slotMultiplier, maxMultiplier);
            slotPaint.setStyle(Paint.Style.FILL);
            slotPaint.setColor(slotColor);
            slotPaint.setShadowLayer(
                    highlightedSlot == index ? dp(14) : dp(4),
                    0f,
                    0f,
                    highlightedSlot == index
                            ? Color.argb(230, 255, 255, 255)
                            : Color.argb(115, 255, 167, 0)
            );
            canvas.drawRoundRect(scratchRect, dp(7), dp(7), slotPaint);

            if (highlightedSlot == index) {
                float inset = dp(2) + glowPhase * dp(2);
                scratchRect.inset(inset, inset);
                canvas.drawRoundRect(scratchRect, dp(7), dp(7), glowPaint);
                scratchRect.inset(-inset, -inset);
            }

            textPaint.setTextSize(sp(10));
            textPaint.setColor(textColorForSlot(slotColor));
            drawCenteredText(canvas, multiplierLabel(slotMultiplier), scratchRect, textPaint);
        }
    }

    private void drawJackpotPocket(Canvas canvas) {
        // The jackpot pocket is intentionally separate from the normal multiplier slots.
        float cx = boardRect.left + boardRect.width() * 0.76f;
        float cy = boardRect.top + boardRect.height() * 0.30f;
        float radius = Math.max(dp(22), Math.min(dp(34), boardRect.width() * 0.07f));

        float pulse = jackpotHighlighted ? dp(7) : dp(3);
        jackpotPaint.setShadowLayer(
                jackpotHighlighted ? dp(24) : dp(14),
                0f,
                0f,
                jackpotHighlighted
                        ? Color.argb(255, 255, 207, 36)
                        : Color.argb(220, 255, 92, 0)
        );
        scratchRect.set(cx - radius, cy - radius * 0.72f, cx + radius, cy + radius * 0.72f);
        canvas.drawOval(scratchRect, jackpotPaint);

        glowPaint.setStrokeWidth(dp(2));
        scratchRect.inset(-pulse, -pulse);
        canvas.drawOval(scratchRect, glowPaint);
        scratchRect.inset(pulse, pulse);

        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(sp(8));
        drawCenteredText(canvas, "JACKPOT", scratchRect, textPaint, -dp(5));

        textPaint.setTextSize(sp(10));
        textPaint.setColor(Color.rgb(255, 235, 120));
        drawCenteredText(canvas, multiplierLabel(jackpotMultiplier), scratchRect, textPaint, dp(8));

        if (jackpotHighlighted) {
            drawJackpotSparks(canvas, cx, cy, radius);
        }
    }

    private void drawJackpotSparks(Canvas canvas, float cx, float cy, float radius) {
        // Extra particles make the rare jackpot result visually distinct.
        Paint sparkPaint = glowPaint;
        sparkPaint.setStyle(Paint.Style.FILL);
        sparkPaint.setStrokeWidth(dp(1));
        sparkPaint.setColor(Color.rgb(255, 214, 64));

        for (int i = 0; i < 9; i++) {
            double angle = (Math.PI * 2.0 * i) / 9.0;
            float distance = radius + dp(12 + (i % 3) * 4);
            float x = cx + (float) Math.cos(angle) * distance;
            float y = cy + (float) Math.sin(angle) * distance * 0.72f;
            canvas.drawCircle(x, y, dp(2), sparkPaint);
        }

        sparkPaint.setStyle(Paint.Style.STROKE);
    }

    private void drawBall(Canvas canvas) {
        // Ball position is controlled by the scripted path, not by collision physics.
        if (ballX <= 0f || ballY <= 0f) {
            ballX = boardRect.centerX();
            ballY = boardRect.top + boardRect.height() * 0.09f;
        }

        Paint haloPaint = glowPaint;
        haloPaint.setStyle(Paint.Style.FILL);
        haloPaint.setColor(Color.argb(115, 255, 167, 0));
        haloPaint.setShadowLayer(dp(18), 0f, 0f, Color.argb(225, 255, 167, 0));
        canvas.drawCircle(ballX, ballY, ballRadius * 1.05f, haloPaint);
        haloPaint.setStyle(Paint.Style.STROKE);

        scratchRect.set(
                ballX - ballRadius,
                ballY - ballRadius,
                ballX + ballRadius,
                ballY + ballRadius
        );

        if (ballBitmap != null) {
            canvas.save();
            ballClipPath.reset();
            ballClipPath.addCircle(ballX, ballY, ballRadius, Path.Direction.CW);
            canvas.clipPath(ballClipPath);
            canvas.drawBitmap(ballBitmap, sourceRect, scratchRect, ballPaint);
            canvas.restore();
        } else {
            slotPaint.setShader(new LinearGradient(
                    scratchRect.left,
                    scratchRect.top,
                    scratchRect.right,
                    scratchRect.bottom,
                    Color.WHITE,
                    ORANGE,
                    Shader.TileMode.CLAMP
            ));
            canvas.drawOval(scratchRect, slotPaint);
            slotPaint.setShader(null);
        }
    }

    private void animateAlong(List<PointF> points, long durationMs, Runnable onFinish) {
        // Move linearly between scripted path points and add a small bounce arc per segment.
        if (points.size() < 2) {
            onFinish.run();
            return;
        }

        activeAnimator = ValueAnimator.ofFloat(0f, points.size() - 1f);
        activeAnimator.setDuration(durationMs);
        activeAnimator.setInterpolator(new LinearInterpolator());
        activeAnimator.addUpdateListener(animation -> {
            float value = (Float) animation.getAnimatedValue();
            int segment = Math.min(points.size() - 2, (int) value);
            float local = value - segment;
            PointF start = points.get(segment);
            PointF end = points.get(segment + 1);
            float bounce = (float) Math.sin(local * Math.PI) * dp(segment % 2 == 0 ? 9 : 6);

            ballX = lerp(start.x, end.x, local);
            ballY = lerp(start.y, end.y, local) - bounce;
            glowPhase = local;
            invalidate();
        });
        activeAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                PointF last = points.get(points.size() - 1);
                ballX = last.x;
                ballY = last.y;
                activeAnimator = null;
                onFinish.run();
            }
        });
        activeAnimator.start();
    }

    private List<PointF> buildNormalPath(int selectedIndex) {
        // The path wiggles around pegs but steadily converges to the requested bottom slot.
        List<PointF> points = new ArrayList<>();
        float startX = boardRect.centerX();
        float startY = boardRect.top + boardRect.height() * 0.09f;
        float targetX = getSlotCenterX(selectedIndex);
        float targetY = getSlotTop() + (boardRect.bottom - getSlotTop()) * 0.43f;

        points.add(new PointF(startX, startY));

        int rows = 8;
        for (int row = 0; row < rows; row++) {
            float progress = (row + 1f) / (rows + 1f);
            float y = boardRect.top + boardRect.height() * (0.18f + row * 0.074f);
            float pullToTarget = 0.20f + progress * 0.70f;
            float x = lerp(startX, targetX, pullToTarget);
            float direction = ((selectedIndex + row) % 2 == 0) ? -1f : 1f;
            float wiggle = direction * boardRect.width() * (0.050f - progress * 0.025f);
            x = clamp(x + wiggle, boardRect.left + ballRadius, boardRect.right - ballRadius);
            points.add(new PointF(x, y));
        }

        points.add(new PointF(targetX, targetY));
        return points;
    }

    private List<PointF> buildJackpotPath() {
        // Jackpot follows a side-pocket route in the upper-right board area.
        List<PointF> points = new ArrayList<>();
        float startX = boardRect.centerX();
        float startY = boardRect.top + boardRect.height() * 0.09f;
        float jackpotX = boardRect.left + boardRect.width() * 0.76f;
        float jackpotY = boardRect.top + boardRect.height() * 0.30f;

        points.add(new PointF(startX, startY));
        points.add(new PointF(boardRect.centerX() + boardRect.width() * 0.09f, boardRect.top + boardRect.height() * 0.16f));
        points.add(new PointF(boardRect.centerX() - boardRect.width() * 0.05f, boardRect.top + boardRect.height() * 0.24f));
        points.add(new PointF(boardRect.left + boardRect.width() * 0.62f, boardRect.top + boardRect.height() * 0.22f));
        points.add(new PointF(boardRect.left + boardRect.width() * 0.70f, boardRect.top + boardRect.height() * 0.36f));
        points.add(new PointF(jackpotX, jackpotY));
        return points;
    }

    private void computeBoardRect() {
        // Keep a small inset so glows and strokes are not clipped by the View bounds.
        boardRect.set(
                dp(8),
                dp(4),
                Math.max(dp(8), getWidth() - dp(8)),
                Math.max(dp(4), getHeight() - dp(4))
        );
    }

    private float computeBallRadius() {
        float byWidth = boardRect.width() * 0.044f;
        float byHeight = boardRect.height() * 0.035f;
        return clamp(Math.min(byWidth, byHeight), dp(13), dp(24));
    }

    private float getSlotTop() {
        // Bottom 20% of the board is reserved for multiplier slots.
        return boardRect.top + boardRect.height() * 0.80f;
    }

    private float getSlotCenterX(int selectedIndex) {
        float slotWidth = boardRect.width() / SLOT_COUNT;
        return boardRect.left + slotWidth * selectedIndex + slotWidth / 2f;
    }

    private int visualSlotForBackendIndex(int backendIndex) {
        // Backend index 9 goes left edge, 8 goes right edge, 7 goes next left, and so on.
        int stepsFromEnd = (SLOT_COUNT - 1) - backendIndex;
        if (stepsFromEnd % 2 == 0) {
            return stepsFromEnd / 2;
        }
        return (SLOT_COUNT - 1) - (stepsFromEnd / 2);
    }

    private int backendIndexForVisualSlot(int visualSlot) {
        // Inverse of visualSlotForBackendIndex(): visual slots read 9,7,5,3,1,0,2,4,6,8.
        if (visualSlot < SLOT_COUNT / 2) {
            return (SLOT_COUNT - 1) - visualSlot * 2;
        }
        return (visualSlot - SLOT_COUNT / 2) * 2;
    }

    private double maxMultiplier() {
        // Used only for coloring, not for probability or payout decisions.
        double max = 0.0;
        for (double multiplier : multipliers) {
            max = Math.max(max, multiplier);
        }
        return max;
    }

    private String multiplierLabel(double multiplier) {
        // Slot labels use compact casino-style xN notation.
        if (Math.abs(multiplier) < 0.0001) {
            return "x0";
        }
        return String.format(Locale.US, "x%.1f", multiplier);
    }

    private int textColorForSlot(int slotColor) {
        int red = Color.red(slotColor);
        int green = Color.green(slotColor);
        int blue = Color.blue(slotColor);
        double luminance = (0.299 * red + 0.587 * green + 0.114 * blue) / 255.0;
        return luminance > 0.62 ? DEEP_BLUE : Color.WHITE;
    }

    private void drawCenteredText(Canvas canvas, String text, RectF bounds, Paint paint) {
        drawCenteredText(canvas, text, bounds, paint, 0f);
    }

    private void drawCenteredText(Canvas canvas, String text, RectF bounds, Paint paint, float yOffset) {
        Paint.FontMetrics metrics = paint.getFontMetrics();
        float y = bounds.centerY() - (metrics.ascent + metrics.descent) / 2f + yOffset;
        canvas.drawText(text, bounds.centerX(), y, paint);
    }

    private float lerp(float start, float end, float t) {
        return start + (end - start) * t;
    }

    private float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private void cancelAnimation() {
        // Remove listeners before canceling so stale animations cannot report completion.
        if (activeAnimator != null) {
            activeAnimator.removeAllUpdateListeners();
            activeAnimator.removeAllListeners();
            activeAnimator.cancel();
            activeAnimator = null;
        }
    }

    private void notifyFinished() {
        if (listener != null) {
            listener.onDropFinished();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private float sp(int value) {
        return value * getResources().getDisplayMetrics().scaledDensity;
    }
}
