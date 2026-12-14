package com.stampcam.app.model;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.hardware.camera2.CameraMetadata;
import android.media.MediaFormat;

import androidx.camera.video.Quality;

public class CameraSettings {

    private static final String PREFS_NAME = "stamp_cam_prefs";

    public enum OrientationMode {
        AUTO("Auto", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
        PORTRAIT("Portrait", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
        LANDSCAPE("Landscape", ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);

        public final String label;
        public final int activityOrientation;

        OrientationMode(String label, int activityOrientation) {
            this.label = label;
            this.activityOrientation = activityOrientation;
        }
    }

    public enum StampPosition {
        BOTTOM_LEFT("Bottom Left"),
        BOTTOM_RIGHT("Bottom Right"),
        TOP_LEFT("Top Left"),
        TOP_RIGHT("Top Right");

        public final String label;

        StampPosition(String label) {
            this.label = label;
        }
    }

    public enum FontFamilyOption {
        SANS_SERIF("Sans Serif", Typeface.SANS_SERIF),
        MONOSPACE("Monospace", Typeface.MONOSPACE),
        SERIF("Serif", Typeface.SERIF);

        public final String label;
        public final Typeface baseTypeface;

        FontFamilyOption(String label, Typeface baseTypeface) {
            this.label = label;
            this.baseTypeface = baseTypeface;
        }
    }

    public enum FlashModeOption {
        OFF("Off"),
        AUTO("Auto"),
        ON("On"),
        TORCH("Torch");

        public final String label;

        FlashModeOption(String label) {
            this.label = label;
        }
    }

    public enum PhotoModeOption {
        STD("STD"),
        SRO("SRO (Fast)"),
        HDR("HDR");

        public final String label;

        PhotoModeOption(String label) {
            this.label = label;
        }
    }

    // Camera & Recording Settings
    public String resolutionKey = "FHD"; // UHD, QHD, FHD, HD, SD
    public int fps = 30;                 // 0 (Auto), 24, 30, 60
    public int timerSeconds = 0;         // 0 or any custom >= 1
    public String codecMimeType = MediaFormat.MIMETYPE_VIDEO_AVC;
    public int bitrateMbps = 10;         // 0 (Auto), 2, 5, 10, 20, 50
    public OrientationMode orientationMode = OrientationMode.AUTO;
    public boolean isFrontCamera = false;
    public boolean recordAudio = true;

    // 3-Dot Pro Camera Controls
    public FlashModeOption flashMode = FlashModeOption.OFF;
    public int afMode = CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO;
    public PhotoModeOption photoMode = PhotoModeOption.STD;
    public int awbMode = CameraMetadata.CONTROL_AWB_MODE_AUTO;
    public int sceneMode = CameraMetadata.CONTROL_SCENE_MODE_DISABLED;

    // Stamp Content Settings
    public boolean showGps = true;
    public boolean showAddress = true;
    public boolean showDateTime = true;
    public String dateTimePattern = "yyyy-MM-dd HH:mm";
    public String customText = "";

    // Stamp Style Settings
    public float stampFontSizeSp = 18f;  // 12f .. 36f
    public int stampColor = Color.WHITE;
    public int stampTextStyle = Typeface.BOLD;
    public FontFamilyOption fontFamily = FontFamilyOption.SANS_SERIF;
    public StampPosition stampPosition = StampPosition.BOTTOM_LEFT;
    public boolean stampBackgroundEnabled = true;
    public int stampBackgroundAlpha = 145; // 0 .. 255

    public Quality getCameraXQuality() {
        switch (resolutionKey) {
            case "UHD": return Quality.UHD;
            case "HD": return Quality.HD;
            case "SD": return Quality.SD;
            case "FHD":
            default: return Quality.FHD;
        }
    }

    public String getCodecShortLabel() {
        if (MediaFormat.MIMETYPE_VIDEO_HEVC.equals(codecMimeType)) {
            return "H.265";
        } else if (MediaFormat.MIMETYPE_VIDEO_AVC.equals(codecMimeType)) {
            return "H.264";
        }
        return "Auto";
    }

    public int getBitrateBps() {
        return bitrateMbps > 0 ? bitrateMbps * 1_000_000 : 0;
    }

    public void save(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putString("resolutionKey", resolutionKey)
                .putInt("fps", fps)
                .putInt("timerSeconds", timerSeconds)
                .putString("codecMimeType", codecMimeType)
                .putInt("bitrateMbps", bitrateMbps)
                .putString("orientationMode", orientationMode.name())
                .putBoolean("isFrontCamera", isFrontCamera)
                .putBoolean("recordAudio", recordAudio)
                .putString("flashMode", flashMode.name())
                .putInt("afMode", afMode)
                .putString("photoMode", photoMode.name())
                .putInt("awbMode", awbMode)
                .putInt("sceneMode", sceneMode)
                .putBoolean("showGps", showGps)
                .putBoolean("showAddress", showAddress)
                .putBoolean("showDateTime", showDateTime)
                .putString("dateTimePattern", dateTimePattern)
                .putString("customText", customText)
                .putFloat("stampFontSizeSp", stampFontSizeSp)
                .putInt("stampColor", stampColor)
                .putInt("stampTextStyle", stampTextStyle)
                .putString("fontFamily", fontFamily.name())
                .putString("stampPosition", stampPosition.name())
                .putBoolean("stampBackgroundEnabled", stampBackgroundEnabled)
                .putInt("stampBackgroundAlpha", stampBackgroundAlpha)
                .apply();
    }

    public static CameraSettings load(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        CameraSettings s = new CameraSettings();
        s.resolutionKey = prefs.getString("resolutionKey", "FHD");
        s.fps = prefs.getInt("fps", 30);
        s.timerSeconds = prefs.getInt("timerSeconds", 0);
        s.codecMimeType = prefs.getString("codecMimeType", MediaFormat.MIMETYPE_VIDEO_AVC);
        s.bitrateMbps = prefs.getInt("bitrateMbps", 10);
        try {
            s.orientationMode = OrientationMode.valueOf(
                    prefs.getString("orientationMode", OrientationMode.AUTO.name()));
        } catch (IllegalArgumentException ignored) {
            s.orientationMode = OrientationMode.AUTO;
        }
        s.isFrontCamera = prefs.getBoolean("isFrontCamera", false);
        s.recordAudio = prefs.getBoolean("recordAudio", true);

        try {
            s.flashMode = FlashModeOption.valueOf(
                    prefs.getString("flashMode", FlashModeOption.OFF.name()));
        } catch (IllegalArgumentException ignored) {
            s.flashMode = FlashModeOption.OFF;
        }
        s.afMode = prefs.getInt("afMode", CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO);
        try {
            s.photoMode = PhotoModeOption.valueOf(
                    prefs.getString("photoMode", PhotoModeOption.STD.name()));
        } catch (IllegalArgumentException ignored) {
            s.photoMode = PhotoModeOption.STD;
        }
        s.awbMode = prefs.getInt("awbMode", CameraMetadata.CONTROL_AWB_MODE_AUTO);
        s.sceneMode = prefs.getInt("sceneMode", CameraMetadata.CONTROL_SCENE_MODE_DISABLED);

        s.showGps = prefs.getBoolean("showGps", true);
        s.showAddress = prefs.getBoolean("showAddress", true);
        s.showDateTime = prefs.getBoolean("showDateTime", true);
        s.dateTimePattern = prefs.getString("dateTimePattern", "yyyy-MM-dd HH:mm");
        s.customText = prefs.getString("customText", "");

        s.stampFontSizeSp = prefs.getFloat("stampFontSizeSp", 18f);
        s.stampColor = prefs.getInt("stampColor", Color.WHITE);
        s.stampTextStyle = prefs.getInt("stampTextStyle", Typeface.BOLD);
        try {
            s.fontFamily = FontFamilyOption.valueOf(
                    prefs.getString("fontFamily", FontFamilyOption.SANS_SERIF.name()));
        } catch (IllegalArgumentException ignored) {
            s.fontFamily = FontFamilyOption.SANS_SERIF;
        }
        try {
            s.stampPosition = StampPosition.valueOf(
                    prefs.getString("stampPosition", StampPosition.BOTTOM_LEFT.name()));
        } catch (IllegalArgumentException ignored) {
            s.stampPosition = StampPosition.BOTTOM_LEFT;
        }
        s.stampBackgroundEnabled = prefs.getBoolean("stampBackgroundEnabled", true);
        s.stampBackgroundAlpha = prefs.getInt("stampBackgroundAlpha", 145);
        return s;
    }
}
