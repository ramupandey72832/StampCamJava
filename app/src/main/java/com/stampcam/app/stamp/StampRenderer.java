package com.stampcam.app.stamp;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Typeface;

import com.stampcam.app.model.CameraSettings;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class StampRenderer {

    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF bgRect = new RectF();

    // Cached stamp bitmap updated at most once per minute (or on settings/GPS/size change)
    private Bitmap cachedStampBitmap;
    private long cachedMinuteBucket = -1L;
    private String cachedCacheKey = "";
    private int cachedFrameMinDim = -1;

    public StampRenderer() {
        bgPaint.setStyle(Paint.Style.FILL);
    }

    public synchronized void invalidateCache() {
        cachedMinuteBucket = -1L;
        cachedCacheKey = "";
    }

    /**
     * Clears the OverlayEffect buffer canvas and draws the cached stamp bitmap,
     * compensating for buffer rotation and front-camera mirroring so the text is always upright.
     */
    public void drawOnOverlayCanvas(
            Canvas canvas,
            int bufferWidth,
            int bufferHeight,
            int rotationDegrees,
            boolean isMirroring,
            CameraSettings settings,
            String gpsText,
            String addressText
    ) {
        // Clear previous frame's overlay so text/backdrop never stacks or repeats
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);

        int uprightWidth;
        int uprightHeight;
        int normalizedRot = ((rotationDegrees % 360) + 360) % 360;

        if (normalizedRot == 90 || normalizedRot == 270) {
            uprightWidth = bufferHeight;
            uprightHeight = bufferWidth;
        } else {
            uprightWidth = bufferWidth;
            uprightHeight = bufferHeight;
        }

        Bitmap stampBitmap = getOrBuildStampBitmap(
                Math.min(uprightWidth, uprightHeight), settings, gpsText, addressText);
        if (stampBitmap == null) {
            return;
        }

        canvas.save();
        switch (normalizedRot) {
            case 90:
                canvas.translate(0f, bufferHeight);
                canvas.rotate(-90f);
                break;
            case 180:
                canvas.translate(bufferWidth, bufferHeight);
                canvas.rotate(180f);
                break;
            case 270:
                canvas.translate(bufferWidth, 0f);
                canvas.rotate(90f);
                break;
            case 0:
            default:
                break;
        }

        if (isMirroring) {
            canvas.scale(-1f, 1f, uprightWidth / 2f, uprightHeight / 2f);
        }

        drawPositionedBitmap(canvas, stampBitmap, uprightWidth, uprightHeight, settings);
        canvas.restore();
    }

    /**
     * Draws the stamp directly onto an upright captured photo Bitmap.
     */
    public void drawOnPhotoBitmap(
            Bitmap bitmap,
            CameraSettings settings,
            String gpsText,
            String addressText
    ) {
        if (bitmap == null) {
            return;
        }
        Bitmap stampBitmap = buildStampBitmap(
                Math.min(bitmap.getWidth(), bitmap.getHeight()), settings, gpsText, addressText);
        if (stampBitmap == null) {
            return;
        }
        Canvas canvas = new Canvas(bitmap);
        drawPositionedBitmap(canvas, stampBitmap, bitmap.getWidth(), bitmap.getHeight(), settings);
        stampBitmap.recycle();
    }

    private synchronized Bitmap getOrBuildStampBitmap(
            int minDim,
            CameraSettings settings,
            String gpsText,
            String addressText
    ) {
        long currentMinute = System.currentTimeMillis() / 60_000L;
        String key = buildCacheKey(settings, gpsText, addressText);

        if (cachedStampBitmap != null
                && !cachedStampBitmap.isRecycled()
                && cachedMinuteBucket == currentMinute
                && cachedFrameMinDim == minDim
                && Objects.equals(cachedCacheKey, key)) {
            return cachedStampBitmap;
        }

        if (cachedStampBitmap != null && !cachedStampBitmap.isRecycled()) {
            cachedStampBitmap.recycle();
        }
        cachedStampBitmap = buildStampBitmap(minDim, settings, gpsText, addressText);
        cachedMinuteBucket = currentMinute;
        cachedFrameMinDim = minDim;
        cachedCacheKey = key;
        return cachedStampBitmap;
    }

    private String buildCacheKey(CameraSettings s, String gpsText, String addressText) {
        return s.showDateTime + "|" + s.dateTimePattern + "|"
                + s.showGps + "|" + gpsText + "|"
                + s.showAddress + "|" + addressText + "|"
                + s.customText + "|"
                + s.stampFontSizeSp + "|" + s.stampColor + "|"
                + s.stampTextStyle + "|" + s.fontFamily.name() + "|"
                + s.stampPosition.name() + "|"
                + s.stampBackgroundEnabled + "|" + s.stampBackgroundAlpha;
    }

    private List<String> buildLines(CameraSettings settings, String gpsText, String addressText) {
        List<String> lines = new ArrayList<>();
        if (settings.showDateTime) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(settings.dateTimePattern, Locale.getDefault());
                lines.add(sdf.format(new Date()));
            } catch (IllegalArgumentException e) {
                SimpleDateFormat fallback = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
                lines.add(fallback.format(new Date()));
            }
        }
        if (settings.showGps && gpsText != null && !gpsText.trim().isEmpty()) {
            lines.add(gpsText.trim());
            if (settings.showAddress && addressText != null && !addressText.trim().isEmpty()) {
                lines.add(addressText.trim());
            }
        }
        if (settings.customText != null && !settings.customText.trim().isEmpty()) {
            lines.add(settings.customText.trim());
        }
        return lines;
    }

    private Bitmap buildStampBitmap(
            int minDim,
            CameraSettings settings,
            String gpsText,
            String addressText
    ) {
        List<String> lines = buildLines(settings, gpsText, addressText);
        if (lines.isEmpty()) {
            return null;
        }

        float scaleFactor = minDim / 1080f;
        float textSizePx = settings.stampFontSizeSp * 2.2f * Math.max(0.5f, scaleFactor);

        Typeface typeface = Typeface.create(settings.fontFamily.baseTypeface, settings.stampTextStyle);
        textPaint.setTypeface(typeface);
        textPaint.setTextSize(textSizePx);
        textPaint.setColor(settings.stampColor);
        textPaint.setShadowLayer(textSizePx * 0.12f, 2f, 2f, Color.argb(190, 0, 0, 0));

        float paddingH = textSizePx * 0.65f;
        float paddingV = textSizePx * 0.45f;
        float lineSpacing = textSizePx * 1.28f;

        float maxLineWidth = 0f;
        for (String line : lines) {
            float w = textPaint.measureText(line);
            if (w > maxLineWidth) {
                maxLineWidth = w;
            }
        }

        int boxWidth = Math.max(1, (int) Math.ceil(maxLineWidth + paddingH * 2f));
        int boxHeight = Math.max(1, (int) Math.ceil(
                (lines.size() * lineSpacing) - (lineSpacing - textSizePx) + paddingV * 2f));

        Bitmap bmp = Bitmap.createBitmap(boxWidth, boxHeight, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        if (settings.stampBackgroundEnabled && settings.stampBackgroundAlpha > 0) {
            int alpha = Math.max(0, Math.min(255, settings.stampBackgroundAlpha));
            bgPaint.setColor(Color.argb(alpha, 0, 0, 0));
            bgRect.set(0f, 0f, boxWidth, boxHeight);
            float radius = textSizePx * 0.45f;
            c.drawRoundRect(bgRect, radius, radius, bgPaint);
        }

        boolean alignRight = settings.stampPosition == CameraSettings.StampPosition.TOP_RIGHT
                || settings.stampPosition == CameraSettings.StampPosition.BOTTOM_RIGHT;

        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baselineY = paddingV - fm.ascent;

        for (String line : lines) {
            float x = alignRight
                    ? (boxWidth - paddingH - textPaint.measureText(line))
                    : paddingH;
            c.drawText(line, x, baselineY, textPaint);
            baselineY += lineSpacing;
        }
        return bmp;
    }

    private void drawPositionedBitmap(
            Canvas canvas,
            Bitmap stampBitmap,
            int width,
            int height,
            CameraSettings settings
    ) {
        float minDim = Math.min(width, height);
        float margin = minDim * 0.035f;
        int boxWidth = stampBitmap.getWidth();
        int boxHeight = stampBitmap.getHeight();

        float left;
        float top;
        switch (settings.stampPosition) {
            case TOP_LEFT:
                left = margin;
                top = margin;
                break;
            case TOP_RIGHT:
                left = width - margin - boxWidth;
                top = margin;
                break;
            case BOTTOM_RIGHT:
                left = width - margin - boxWidth;
                top = height - margin - boxHeight;
                break;
            case BOTTOM_LEFT:
            default:
                left = margin;
                top = height - margin - boxHeight;
                break;
        }

        left = Math.max(margin * 0.5f, Math.min(left, width - boxWidth - margin * 0.5f));
        top = Math.max(margin * 0.5f, Math.min(top, height - boxHeight - margin * 0.5f));

        canvas.drawBitmap(stampBitmap, left, top, bitmapPaint);
    }
}
