package com.stampcam.app.ui;

import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaFormat;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.slider.Slider;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.stampcam.app.R;
import com.stampcam.app.model.CameraSettings;

public class SettingsFragment extends Fragment {

    public interface OnSettingsClosedListener {
        void onSettingsSaved(CameraSettings updatedSettings, boolean rebindCameraRequired);
        void onSettingsCancelled();
    }

    private CameraSettings settings;
    private OnSettingsClosedListener listener;

    public static SettingsFragment newInstance(CameraSettings settings, OnSettingsClosedListener listener) {
        SettingsFragment fragment = new SettingsFragment();
        fragment.settings = settings;
        fragment.listener = listener;
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (settings == null) {
            settings = CameraSettings.load(requireContext());
        }

        View topBar = view.findViewById(R.id.settingsTopBar);
        final int baseTopPad = topBar.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            topBar.setPadding(
                    topBar.getPaddingLeft(),
                    baseTopPad + insets.top,
                    topBar.getPaddingRight(),
                    topBar.getPaddingBottom()
            );
            return windowInsets;
        });

        MaterialButton btnResetDefaults = view.findViewById(R.id.btnResetDefaults);
        MaterialButton btnBack = view.findViewById(R.id.btnBackSettings);
        MaterialButton btnApply = view.findViewById(R.id.btnApplySettings);

        ChipGroup chipRes = view.findViewById(R.id.chipGroupResolution);
        ChipGroup chipFps = view.findViewById(R.id.chipGroupFps);
        ChipGroup chipCodec = view.findViewById(R.id.chipGroupCodec);
        ChipGroup chipBitrate = view.findViewById(R.id.chipGroupBitrate);
        ChipGroup chipTimer = view.findViewById(R.id.chipGroupTimer);
        TextInputLayout layoutCustomTimer = view.findViewById(R.id.layoutCustomTimer);
        TextInputEditText etCustomTimerSeconds = view.findViewById(R.id.etCustomTimerSeconds);
        ChipGroup chipOrient = view.findViewById(R.id.chipGroupOrientation);
        SwitchMaterial switchAudio = view.findViewById(R.id.switchRecordAudio);

        SwitchMaterial switchDateTime = view.findViewById(R.id.switchShowDateTime);
        ChipGroup chipDateFmt = view.findViewById(R.id.chipGroupDateFormat);
        SwitchMaterial switchGps = view.findViewById(R.id.switchShowGps);
        SwitchMaterial switchAddress = view.findViewById(R.id.switchShowAddress);
        TextInputEditText etCustomText = view.findViewById(R.id.etCustomText);

        TextView tvFontSizeLabel = view.findViewById(R.id.tvFontSizeLabel);
        Slider sliderFontSize = view.findViewById(R.id.sliderFontSize);
        ChipGroup chipColor = view.findViewById(R.id.chipGroupColor);
        ChipGroup chipTextStyle = view.findViewById(R.id.chipGroupTextStyle);
        ChipGroup chipFontFamily = view.findViewById(R.id.chipGroupFontFamily);
        ChipGroup chipPosition = view.findViewById(R.id.chipGroupPosition);
        SwitchMaterial switchStampBg = view.findViewById(R.id.switchStampBg);
        TextView tvBgAlphaLabel = view.findViewById(R.id.tvBgAlphaLabel);
        Slider sliderBgAlpha = view.findViewById(R.id.sliderBgAlpha);

        switch (settings.resolutionKey) {
            case "SD": chipRes.check(R.id.chipResSD); break;
            case "HD": chipRes.check(R.id.chipResHD); break;
            case "QHD": chipRes.check(R.id.chipResQHD); break;
            case "UHD": chipRes.check(R.id.chipResUHD); break;
            case "FHD":
            default: chipRes.check(R.id.chipResFHD); break;
        }

        if (settings.fps == 24) chipFps.check(R.id.chipFps24);
        else if (settings.fps == 30) chipFps.check(R.id.chipFps30);
        else if (settings.fps == 60) chipFps.check(R.id.chipFps60);
        else chipFps.check(R.id.chipFpsAuto);

        if (MediaFormat.MIMETYPE_VIDEO_HEVC.equals(settings.codecMimeType)) {
            chipCodec.check(R.id.chipCodecHevc);
        } else if (MediaFormat.MIMETYPE_VIDEO_AVC.equals(settings.codecMimeType)) {
            chipCodec.check(R.id.chipCodecAvc);
        } else {
            chipCodec.check(R.id.chipCodecAuto);
        }

        switch (settings.bitrateMbps) {
            case 2: chipBitrate.check(R.id.chipBitrate2); break;
            case 5: chipBitrate.check(R.id.chipBitrate5); break;
            case 10: chipBitrate.check(R.id.chipBitrate10); break;
            case 20: chipBitrate.check(R.id.chipBitrate20); break;
            case 50: chipBitrate.check(R.id.chipBitrate50); break;
            default: chipBitrate.check(R.id.chipBitrateAuto); break;
        }

        if (settings.timerSeconds == 0) {
            chipTimer.check(R.id.chipTimer0);
            layoutCustomTimer.setVisibility(View.GONE);
        } else if (settings.timerSeconds == 3) {
            chipTimer.check(R.id.chipTimer3);
            layoutCustomTimer.setVisibility(View.GONE);
        } else if (settings.timerSeconds == 5) {
            chipTimer.check(R.id.chipTimer5);
            layoutCustomTimer.setVisibility(View.GONE);
        } else if (settings.timerSeconds == 10) {
            chipTimer.check(R.id.chipTimer10);
            layoutCustomTimer.setVisibility(View.GONE);
        } else {
            chipTimer.check(R.id.chipTimerCustom);
            layoutCustomTimer.setVisibility(View.VISIBLE);
            etCustomTimerSeconds.setText(String.valueOf(settings.timerSeconds));
        }

        chipTimer.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chipTimerCustom)) {
                layoutCustomTimer.setVisibility(View.VISIBLE);
            } else {
                layoutCustomTimer.setVisibility(View.GONE);
            }
        });

        switch (settings.orientationMode) {
            case PORTRAIT: chipOrient.check(R.id.chipOrientPortrait); break;
            case LANDSCAPE: chipOrient.check(R.id.chipOrientLandscape); break;
            case AUTO:
            default: chipOrient.check(R.id.chipOrientAuto); break;
        }

        switchAudio.setChecked(settings.recordAudio);
        switchDateTime.setChecked(settings.showDateTime);

        if ("dd/MM/yyyy hh:mm a".equals(settings.dateTimePattern)) {
            chipDateFmt.check(R.id.chipDateUs);
        } else if ("EEE, MMM dd yyyy HH:mm".equals(settings.dateTimePattern)) {
            chipDateFmt.check(R.id.chipDateFull);
        } else {
            chipDateFmt.check(R.id.chipDateIso);
        }

        switchGps.setChecked(settings.showGps);
        switchAddress.setChecked(settings.showAddress);
        etCustomText.setText(settings.customText);

        sliderFontSize.setValue(Math.max(12f, Math.min(36f, settings.stampFontSizeSp)));
        tvFontSizeLabel.setText(String.format("Font Size: %d sp", (int) sliderFontSize.getValue()));
        sliderFontSize.addOnChangeListener((slider, value, fromUser) ->
                tvFontSizeLabel.setText(String.format("Font Size: %d sp", (int) value)));

        if (settings.stampColor == Color.YELLOW) chipColor.check(R.id.chipColorYellow);
        else if (settings.stampColor == Color.CYAN) chipColor.check(R.id.chipColorCyan);
        else if (settings.stampColor == Color.GREEN) chipColor.check(R.id.chipColorGreen);
        else if (settings.stampColor == Color.rgb(255, 165, 0)) chipColor.check(R.id.chipColorOrange);
        else if (settings.stampColor == Color.RED) chipColor.check(R.id.chipColorRed);
        else chipColor.check(R.id.chipColorWhite);

        switch (settings.stampTextStyle) {
            case Typeface.NORMAL: chipTextStyle.check(R.id.chipStyleNormal); break;
            case Typeface.ITALIC: chipTextStyle.check(R.id.chipStyleItalic); break;
            case Typeface.BOLD_ITALIC: chipTextStyle.check(R.id.chipStyleBoldItalic); break;
            case Typeface.BOLD:
            default: chipTextStyle.check(R.id.chipStyleBold); break;
        }

        switch (settings.fontFamily) {
            case MONOSPACE: chipFontFamily.check(R.id.chipFontMono); break;
            case SERIF: chipFontFamily.check(R.id.chipFontSerif); break;
            case SANS_SERIF:
            default: chipFontFamily.check(R.id.chipFontSans); break;
        }

        switch (settings.stampPosition) {
            case BOTTOM_RIGHT: chipPosition.check(R.id.chipPosBR); break;
            case TOP_LEFT: chipPosition.check(R.id.chipPosTL); break;
            case TOP_RIGHT: chipPosition.check(R.id.chipPosTR); break;
            case BOTTOM_LEFT:
            default: chipPosition.check(R.id.chipPosBL); break;
        }

        switchStampBg.setChecked(settings.stampBackgroundEnabled);
        int pct = Math.round((settings.stampBackgroundAlpha / 255f) * 20f) * 5;
        pct = Math.max(0, Math.min(100, pct));
        sliderBgAlpha.setValue(pct);
        sliderBgAlpha.setEnabled(settings.stampBackgroundEnabled);
        tvBgAlphaLabel.setText(String.format("Background Opacity: %d%%", pct));

        switchStampBg.setOnCheckedChangeListener((btn, isChecked) -> sliderBgAlpha.setEnabled(isChecked));
        sliderBgAlpha.addOnChangeListener((slider, value, fromUser) ->
                tvBgAlphaLabel.setText(String.format("Background Opacity: %d%%", (int) value)));

        btnResetDefaults.setOnClickListener(v ->
                new AlertDialog.Builder(requireContext())
                        .setTitle("Restore Defaults")
                        .setMessage("Reset all camera, focus, flash, timer, and stamp settings to their default values?")
                        .setPositiveButton("Reset", (dialog, which) -> {
                            CameraSettings defaults = new CameraSettings();
                            defaults.save(requireContext());
                            settings = defaults;
                            Toast.makeText(requireContext(), "All settings restored to default", Toast.LENGTH_SHORT).show();
                            if (listener != null) {
                                listener.onSettingsSaved(settings, true);
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show()
        );

        btnBack.setOnClickListener(v -> {
            if (listener != null) {
                listener.onSettingsCancelled();
            }
        });

        btnApply.setOnClickListener(v -> {
            String prevRes = settings.resolutionKey;
            int prevFps = settings.fps;
            String prevCodec = settings.codecMimeType;
            int prevBitrate = settings.bitrateMbps;
            CameraSettings.OrientationMode prevOrient = settings.orientationMode;

            int resId = chipRes.getCheckedChipId();
            if (resId == R.id.chipResSD) settings.resolutionKey = "SD";
            else if (resId == R.id.chipResHD) settings.resolutionKey = "HD";
            else if (resId == R.id.chipResQHD) settings.resolutionKey = "QHD";
            else if (resId == R.id.chipResUHD) settings.resolutionKey = "UHD";
            else settings.resolutionKey = "FHD";

            int fpsId = chipFps.getCheckedChipId();
            if (fpsId == R.id.chipFps24) settings.fps = 24;
            else if (fpsId == R.id.chipFps30) settings.fps = 30;
            else if (fpsId == R.id.chipFps60) settings.fps = 60;
            else settings.fps = 0;

            int codecId = chipCodec.getCheckedChipId();
            if (codecId == R.id.chipCodecHevc) settings.codecMimeType = MediaFormat.MIMETYPE_VIDEO_HEVC;
            else if (codecId == R.id.chipCodecAvc) settings.codecMimeType = MediaFormat.MIMETYPE_VIDEO_AVC;
            else settings.codecMimeType = "";

            int brId = chipBitrate.getCheckedChipId();
            if (brId == R.id.chipBitrate2) settings.bitrateMbps = 2;
            else if (brId == R.id.chipBitrate5) settings.bitrateMbps = 5;
            else if (brId == R.id.chipBitrate10) settings.bitrateMbps = 10;
            else if (brId == R.id.chipBitrate20) settings.bitrateMbps = 20;
            else if (brId == R.id.chipBitrate50) settings.bitrateMbps = 50;
            else settings.bitrateMbps = 0;

            int timerId = chipTimer.getCheckedChipId();
            if (timerId == R.id.chipTimer3) settings.timerSeconds = 3;
            else if (timerId == R.id.chipTimer5) settings.timerSeconds = 5;
            else if (timerId == R.id.chipTimer10) settings.timerSeconds = 10;
            else if (timerId == R.id.chipTimerCustom) {
                String raw = etCustomTimerSeconds.getText() != null
                        ? etCustomTimerSeconds.getText().toString().trim() : "";
                int parsed = 0;
                try {
                    parsed = Integer.parseInt(raw);
                } catch (NumberFormatException ignored) {
                }
                settings.timerSeconds = Math.max(1, Math.min(3600, parsed > 0 ? parsed : 15));
            } else {
                settings.timerSeconds = 0;
            }

            int orientId = chipOrient.getCheckedChipId();
            if (orientId == R.id.chipOrientPortrait) settings.orientationMode = CameraSettings.OrientationMode.PORTRAIT;
            else if (orientId == R.id.chipOrientLandscape) settings.orientationMode = CameraSettings.OrientationMode.LANDSCAPE;
            else settings.orientationMode = CameraSettings.OrientationMode.AUTO;

            settings.recordAudio = switchAudio.isChecked();

            settings.showDateTime = switchDateTime.isChecked();
            int dateFmtId = chipDateFmt.getCheckedChipId();
            if (dateFmtId == R.id.chipDateUs) settings.dateTimePattern = "dd/MM/yyyy hh:mm a";
            else if (dateFmtId == R.id.chipDateFull) settings.dateTimePattern = "EEE, MMM dd yyyy HH:mm";
            else settings.dateTimePattern = "yyyy-MM-dd HH:mm";

            settings.showGps = switchGps.isChecked();
            settings.showAddress = switchAddress.isChecked();
            settings.customText = etCustomText.getText() != null ? etCustomText.getText().toString().trim() : "";

            settings.stampFontSizeSp = sliderFontSize.getValue();

            int colorId = chipColor.getCheckedChipId();
            if (colorId == R.id.chipColorYellow) settings.stampColor = Color.YELLOW;
            else if (colorId == R.id.chipColorCyan) settings.stampColor = Color.CYAN;
            else if (colorId == R.id.chipColorGreen) settings.stampColor = Color.GREEN;
            else if (colorId == R.id.chipColorOrange) settings.stampColor = Color.rgb(255, 165, 0);
            else if (colorId == R.id.chipColorRed) settings.stampColor = Color.RED;
            else settings.stampColor = Color.WHITE;

            int styleId = chipTextStyle.getCheckedChipId();
            if (styleId == R.id.chipStyleNormal) settings.stampTextStyle = Typeface.NORMAL;
            else if (styleId == R.id.chipStyleItalic) settings.stampTextStyle = Typeface.ITALIC;
            else if (styleId == R.id.chipStyleBoldItalic) settings.stampTextStyle = Typeface.BOLD_ITALIC;
            else settings.stampTextStyle = Typeface.BOLD;

            int fontId = chipFontFamily.getCheckedChipId();
            if (fontId == R.id.chipFontMono) settings.fontFamily = CameraSettings.FontFamilyOption.MONOSPACE;
            else if (fontId == R.id.chipFontSerif) settings.fontFamily = CameraSettings.FontFamilyOption.SERIF;
            else settings.fontFamily = CameraSettings.FontFamilyOption.SANS_SERIF;

            int posId = chipPosition.getCheckedChipId();
            if (posId == R.id.chipPosBR) settings.stampPosition = CameraSettings.StampPosition.BOTTOM_RIGHT;
            else if (posId == R.id.chipPosTL) settings.stampPosition = CameraSettings.StampPosition.TOP_LEFT;
            else if (posId == R.id.chipPosTR) settings.stampPosition = CameraSettings.StampPosition.TOP_RIGHT;
            else settings.stampPosition = CameraSettings.StampPosition.BOTTOM_LEFT;

            settings.stampBackgroundEnabled = switchStampBg.isChecked();
            settings.stampBackgroundAlpha = Math.round((sliderBgAlpha.getValue() / 100f) * 255f);
            settings.save(requireContext());

            boolean rebindRequired = !prevRes.equals(settings.resolutionKey)
                    || prevFps != settings.fps
                    || !prevCodec.equals(settings.codecMimeType)
                    || prevBitrate != settings.bitrateMbps
                    || prevOrient != settings.orientationMode;

            if (listener != null) {
                listener.onSettingsSaved(settings, rebindRequired);
            }
        });
    }
}
