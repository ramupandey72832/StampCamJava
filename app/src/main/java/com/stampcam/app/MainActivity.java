package com.stampcam.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraMetadata;
import android.hardware.camera2.CaptureRequest;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.util.Range;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.camera2.interop.Camera2CameraControl;
import androidx.camera.camera2.interop.Camera2CameraInfo;
import androidx.camera.camera2.interop.CaptureRequestOptions;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraEffect;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.DynamicRange;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.MeteringPointFactory;
import androidx.camera.core.Preview;
import androidx.camera.core.UseCaseGroup;
import androidx.camera.core.ViewPort;
import androidx.camera.core.ZoomState;
import androidx.camera.effects.OverlayEffect;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.FallbackStrategy;
import androidx.camera.video.MediaStoreOutputOptions;
import androidx.camera.video.PendingRecording;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentContainerView;

import com.google.android.material.button.MaterialButton;
import com.google.common.util.concurrent.ListenableFuture;
import com.stampcam.app.location.LocationHelper;
import com.stampcam.app.model.CameraSettings;
import com.stampcam.app.stamp.StampRenderer;
import com.stampcam.app.ui.SettingsFragment;

import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "StampCam";

    private PreviewView previewView;
    private View focusIndicator;
    private TextView tvSpecBadge;
    private TextView tvTimerBadge;
    private TextView tvRecordingTimer;
    private TextView tvModePhoto;
    private TextView tvModeVideo;
    private TextView btnQuickFocus;
    private View btnShutter;
    private LinearLayout countdownOverlay;
    private TextView tvCountdownNumber;
    private FragmentContainerView settingsFragmentContainer;

    // Zoom & Manual Focus UI
    private SeekBar seekZoom;
    private TextView tvZoomLevel;
    private LinearLayout manualFocusBar;
    private SeekBar seekManualFocus;
    private TextView tvManualFocusValue;

    private CameraSettings settings;
    private LocationHelper locationHelper;
    private StampRenderer stampRenderer;

    private ProcessCameraProvider cameraProvider;
    private Camera boundCamera;
    private Preview preview;
    private ImageCapture imageCapture;
    private VideoCapture<Recorder> videoCapture;
    private OverlayEffect overlayEffect;
    private Recording activeRecording;

    private ScaleGestureDetector scaleGestureDetector;
    private boolean isDraggingZoomSeekBar = false;
    private float minZoomRatio = 1.0f;
    private float maxZoomRatio = 1.0f;
    private float currentZoomRatio = 1.0f;
    private float maxManualFocusDistance = 0.0f;
    private float manualFocusDistance = 0.0f;

    private boolean isVideoMode = true;
    private boolean isSettingsOpen = false;
    private CountDownTimer activeCountdown;
    private long recordingStartMillis = 0L;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private HandlerThread overlayThread;
    private Handler overlayHandler;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private Uri lastSavedMediaUri = null;

    private final Runnable recordingTimerRunnable = new Runnable() {
        @Override
        public void run() {
            if (activeRecording != null) {
                long elapsedSec = (System.currentTimeMillis() - recordingStartMillis) / 1000L;
                long mins = elapsedSec / 60L;
                long secs = elapsedSec % 60L;
                tvRecordingTimer.setText(String.format(Locale.US, "● REC %02d:%02d", mins, secs));
                mainHandler.postDelayed(this, 500L);
            }
        }
    };

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (hasCameraPermission()) {
                    locationHelper.startUpdates();
                    startCamera();
                } else {
                    Toast.makeText(this, "Camera permission is required.", Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applySystemBarInsets();

        overlayThread = new HandlerThread("StampOverlayThread");
        overlayThread.start();
        overlayHandler = new Handler(overlayThread.getLooper());

        settings = CameraSettings.load(this);
        stampRenderer = new StampRenderer();
        locationHelper = new LocationHelper(this);

        bindViews();
        setupTouchToZoomAndFocus();
        applyOrientationPreference();
        updateHud();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (isSettingsOpen) {
                    closeSettingsFragment(false);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        if (hasAllRequiredPermissions()) {
            locationHelper.startUpdates();
            startCamera();
        } else {
            requestMissingPermissions();
        }
    }

    private void applySystemBarInsets() {
        View root = findViewById(R.id.rootContainer);
        View topBar = findViewById(R.id.topBar);
        View bottomControls = findViewById(R.id.bottomControls);
        final int baseBottomPadding = bottomControls.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            ViewGroup.MarginLayoutParams topLp = (ViewGroup.MarginLayoutParams) topBar.getLayoutParams();
            topLp.topMargin = insets.top + Math.round(12 * getResources().getDisplayMetrics().density);
            topBar.setLayoutParams(topLp);

            bottomControls.setPadding(
                    bottomControls.getPaddingLeft(),
                    bottomControls.getPaddingTop(),
                    bottomControls.getPaddingRight(),
                    baseBottomPadding + insets.bottom
            );
            return windowInsets;
        });
    }

    private void bindViews() {
        previewView = findViewById(R.id.previewView);
        focusIndicator = findViewById(R.id.focusIndicator);
        tvSpecBadge = findViewById(R.id.tvSpecBadge);
        tvTimerBadge = findViewById(R.id.tvTimerBadge);
        tvRecordingTimer = findViewById(R.id.tvRecordingTimer);
        tvModePhoto = findViewById(R.id.tvModePhoto);
        tvModeVideo = findViewById(R.id.tvModeVideo);
        btnQuickFocus = findViewById(R.id.btnQuickFocus);
        btnShutter = findViewById(R.id.btnShutter);
        countdownOverlay = findViewById(R.id.countdownOverlay);
        tvCountdownNumber = findViewById(R.id.tvCountdownNumber);
        settingsFragmentContainer = findViewById(R.id.settingsFragmentContainer);

        seekZoom = findViewById(R.id.seekZoom);
        tvZoomLevel = findViewById(R.id.tvZoomLevel);
        TextView btnZoomOut = findViewById(R.id.btnZoomOut);
        TextView btnZoomIn = findViewById(R.id.btnZoomIn);

        manualFocusBar = findViewById(R.id.manualFocusBar);
        seekManualFocus = findViewById(R.id.seekManualFocus);
        tvManualFocusValue = findViewById(R.id.tvManualFocusValue);

        LinearLayout btnQuickTimer = findViewById(R.id.btnQuickTimer);
        ImageButton btnSettings = findViewById(R.id.btnSettings);
        ImageButton btnMoreOptions = findViewById(R.id.btnMoreOptions);
        ImageButton btnSwitchCamera = findViewById(R.id.btnSwitchCamera);
        ImageButton btnGallery = findViewById(R.id.btnGallery);
        MaterialButton btnCancelCountdown = findViewById(R.id.btnCancelCountdown);

        tvModePhoto.setOnClickListener(v -> {
            if (activeRecording == null) {
                isVideoMode = false;
                updateModeUi();
            }
        });

        tvModeVideo.setOnClickListener(v -> {
            if (activeRecording == null) {
                isVideoMode = true;
                updateModeUi();
            }
        });

        btnQuickFocus.setOnClickListener(v -> showAutoFocusDialog());

        btnQuickTimer.setOnClickListener(v -> {
            if (activeRecording != null || activeCountdown != null) return;
            if (settings.timerSeconds == 0) settings.timerSeconds = 3;
            else if (settings.timerSeconds == 3) settings.timerSeconds = 5;
            else if (settings.timerSeconds == 5) settings.timerSeconds = 10;
            else settings.timerSeconds = 0;
            settings.save(this);
            updateHud();
        });

        btnZoomOut.setOnClickListener(v -> stepZoom(-0.5f));
        btnZoomIn.setOnClickListener(v -> stepZoom(0.5f));
        tvZoomLevel.setOnClickListener(v -> setZoomRatioSafe(1.0f));

        seekZoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && boundCamera != null) {
                    float linearZoom = progress / 100f;
                    boundCamera.getCameraControl().setLinearZoom(linearZoom);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                isDraggingZoomSeekBar = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                isDraggingZoomSeekBar = false;
            }
        });

        seekManualFocus.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && maxManualFocusDistance > 0f) {
                    manualFocusDistance = (progress / 100f) * maxManualFocusDistance;
                    tvManualFocusValue.setText(String.format(Locale.US, "%.1fD", manualFocusDistance));
                    applyCamera2Controls();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        btnSettings.setOnClickListener(v -> openSettingsFragment());
        btnMoreOptions.setOnClickListener(this::showMoreOptionsMenu);

        btnSwitchCamera.setOnClickListener(v -> {
            if (activeRecording != null) {
                Toast.makeText(this, "Stop recording before switching camera", Toast.LENGTH_SHORT).show();
                return;
            }
            settings.isFrontCamera = !settings.isFrontCamera;
            settings.save(this);
            bindCameraUseCases();
        });

        btnGallery.setOnClickListener(v -> openGallery());
        btnCancelCountdown.setOnClickListener(v -> cancelCountdown());
        btnShutter.setOnClickListener(v -> onShutterPressed());
        updateModeUi();
        updateFocusUi();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupTouchToZoomAndFocus() {
        scaleGestureDetector = new ScaleGestureDetector(this,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(@NonNull ScaleGestureDetector detector) {
                        if (boundCamera == null) return false;
                        float nextZoom = currentZoomRatio * detector.getScaleFactor();
                        setZoomRatioSafe(nextZoom);
                        return true;
                    }
                });

        previewView.setOnTouchListener((v, event) -> {
            scaleGestureDetector.onTouchEvent(event);

            if (event.getAction() == MotionEvent.ACTION_UP && !scaleGestureDetector.isInProgress()) {
                triggerTapToFocus(event.getX(), event.getY());
            }
            return true;
        });
    }

    private void triggerTapToFocus(float x, float y) {
        if (boundCamera == null) return;
        if (settings.afMode == CameraMetadata.CONTROL_AF_MODE_OFF) {
            Toast.makeText(this, "Manual focus active (use MF slider)", Toast.LENGTH_SHORT).show();
            return;
        }

        MeteringPointFactory factory = previewView.getMeteringPointFactory();
        MeteringPoint point = factory.createPoint(x, y);
        FocusMeteringAction action = new FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF | FocusMeteringAction.FLAG_AE
        ).setAutoCancelDuration(3, TimeUnit.SECONDS).build();

        boundCamera.getCameraControl().startFocusAndMetering(action);
        showFocusIndicatorAt(x, y);
    }

    private void showFocusIndicatorAt(float x, float y) {
        float halfSize = focusIndicator.getWidth() > 0
                ? focusIndicator.getWidth() / 2f
                : 32f * getResources().getDisplayMetrics().density;

        focusIndicator.setX(previewView.getX() + x - halfSize);
        focusIndicator.setY(previewView.getY() + y - halfSize);
        focusIndicator.setScaleX(1.3f);
        focusIndicator.setScaleY(1.3f);
        focusIndicator.setAlpha(1f);
        focusIndicator.setVisibility(View.VISIBLE);

        focusIndicator.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(180)
                .withEndAction(() -> focusIndicator.animate()
                        .alpha(0f)
                        .setStartDelay(650)
                        .setDuration(250)
                        .withEndAction(() -> focusIndicator.setVisibility(View.GONE))
                        .start())
                .start();
    }

    private void observeZoomState() {
        if (boundCamera == null) return;
        boundCamera.getCameraInfo().getZoomState().observe(this, this::onZoomStateChanged);
    }

    private void onZoomStateChanged(ZoomState zoomState) {
        if (zoomState == null) return;
        minZoomRatio = zoomState.getMinZoomRatio();
        maxZoomRatio = zoomState.getMaxZoomRatio();
        currentZoomRatio = zoomState.getZoomRatio();

        tvZoomLevel.setText(String.format(Locale.US, "%.1fx", currentZoomRatio));
        if (!isDraggingZoomSeekBar) {
            seekZoom.setProgress(Math.round(zoomState.getLinearZoom() * 100f));
        }
    }

    private void stepZoom(float delta) {
        if (boundCamera == null) return;
        setZoomRatioSafe(currentZoomRatio + delta);
    }

    private void setZoomRatioSafe(float targetRatio) {
        if (boundCamera == null) return;
        float clamped = Math.max(minZoomRatio, Math.min(maxZoomRatio, targetRatio));
        boundCamera.getCameraControl().setZoomRatio(clamped);
    }

    @SuppressLint("UnsafeOptInUsageError")
    private void queryManualFocusCapabilities() {
        maxManualFocusDistance = 0.0f;
        if (boundCamera == null) return;
        try {
            Float minFocusDist = Camera2CameraInfo.from(boundCamera.getCameraInfo())
                    .getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE);
            if (minFocusDist != null && minFocusDist > 0f) {
                maxManualFocusDistance = minFocusDist;
                manualFocusDistance = Math.min(manualFocusDistance, maxManualFocusDistance);
                int progress = Math.round((manualFocusDistance / maxManualFocusDistance) * 100f);
                seekManualFocus.setProgress(progress);
                tvManualFocusValue.setText(String.format(Locale.US, "%.1fD", manualFocusDistance));
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to read minimum focus distance", e);
        }
        updateFocusUi();
    }

    private void updateFocusUi() {
        String shortLabel;
        switch (settings.afMode) {
            case CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO:
                shortLabel = "AF-C (Vid)";
                break;
            case CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE:
                shortLabel = "AF-C (Pic)";
                break;
            case CameraMetadata.CONTROL_AF_MODE_AUTO:
                shortLabel = "AF-S";
                break;
            case CameraMetadata.CONTROL_AF_MODE_MACRO:
                shortLabel = "Macro";
                break;
            case CameraMetadata.CONTROL_AF_MODE_EDOF:
                shortLabel = "EDOF";
                break;
            case CameraMetadata.CONTROL_AF_MODE_OFF:
                shortLabel = "MF";
                break;
            default:
                shortLabel = "AF";
                break;
        }
        btnQuickFocus.setText(shortLabel);

        boolean showMf = settings.afMode == CameraMetadata.CONTROL_AF_MODE_OFF
                && maxManualFocusDistance > 0f;
        manualFocusBar.setVisibility(showMf ? View.VISIBLE : View.GONE);
    }

    private void openSettingsFragment() {
        if (activeRecording != null) {
            Toast.makeText(this, "Stop recording before changing settings", Toast.LENGTH_SHORT).show();
            return;
        }
        if (isSettingsOpen) return;

        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        isSettingsOpen = true;
        settingsFragmentContainer.setVisibility(View.VISIBLE);

        SettingsFragment fragment = SettingsFragment.newInstance(settings,
                new SettingsFragment.OnSettingsClosedListener() {
                    @Override
                    public void onSettingsSaved(CameraSettings updatedSettings, boolean rebindCameraRequired) {
                        settings = updatedSettings;
                        stampRenderer.invalidateCache();
                        applyOrientationPreference();
                        updateHud();
                        updateFocusUi();
                        closeSettingsFragment(true);
                    }

                    @Override
                    public void onSettingsCancelled() {
                        closeSettingsFragment(true);
                    }
                });

        getSupportFragmentManager().beginTransaction()
                .replace(R.id.settingsFragmentContainer, fragment)
                .commit();
    }

    private void closeSettingsFragment(boolean rebindCamera) {
        Fragment current = getSupportFragmentManager().findFragmentById(R.id.settingsFragmentContainer);
        if (current != null) {
            getSupportFragmentManager().beginTransaction().remove(current).commit();
        }
        settingsFragmentContainer.setVisibility(View.GONE);
        isSettingsOpen = false;
        if (rebindCamera && hasCameraPermission()) {
            bindCameraUseCases();
        }
    }

    private void showMoreOptionsMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add(0, 1, 1, "Flashlight Mode (" + settings.flashMode.label + ")");
        popup.getMenu().add(0, 2, 2, "Focus Mode (" + btnQuickFocus.getText() + ")");
        popup.getMenu().add(0, 3, 3, "Photo Mode (" + settings.photoMode.label + ")");
        popup.getMenu().add(0, 4, 4, "White Balance");
        popup.getMenu().add(0, 5, 5, "Scene Mode");

        popup.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: showFlashModeDialog(); return true;
                case 2: showAutoFocusDialog(); return true;
                case 3: showPhotoModeDialog(); return true;
                case 4: showWhiteBalanceDialog(); return true;
                case 5: showSceneModeDialog(); return true;
                default: return false;
            }
        });
        popup.show();
    }

    private void showFlashModeDialog() {
        final CameraSettings.FlashModeOption[] options = CameraSettings.FlashModeOption.values();
        String[] labels = new String[options.length];
        int checked = 0;
        for (int i = 0; i < options.length; i++) {
            labels[i] = options[i].label;
            if (options[i] == settings.flashMode) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("Flashlight Mode")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    settings.flashMode = options[which];
                    settings.save(this);
                    applyFlashAndTorch();
                    d.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAutoFocusDialog() {
        final String[] labels = {
                "Continuous Video (AF-C)",
                "Continuous Picture (AF-C)",
                "Single Auto (AF-S)",
                "Macro (Close-up)",
                "EDOF (Extended Depth)",
                "Manual Focus (MF)"
        };
        final int[] values = {
                CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
                CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
                CameraMetadata.CONTROL_AF_MODE_AUTO,
                CameraMetadata.CONTROL_AF_MODE_MACRO,
                CameraMetadata.CONTROL_AF_MODE_EDOF,
                CameraMetadata.CONTROL_AF_MODE_OFF
        };
        int checked = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == settings.afMode) { checked = i; break; }
        }
        new AlertDialog.Builder(this)
                .setTitle("Focus Mode")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    settings.afMode = values[which];
                    settings.save(this);
                    updateFocusUi();
                    applyCamera2Controls();
                    if (settings.afMode == CameraMetadata.CONTROL_AF_MODE_OFF
                            && maxManualFocusDistance <= 0f) {
                        Toast.makeText(this, "Manual focus slider not supported on this lens.", Toast.LENGTH_SHORT).show();
                    }
                    d.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPhotoModeDialog() {
        final CameraSettings.PhotoModeOption[] options = CameraSettings.PhotoModeOption.values();
        String[] labels = new String[options.length];
        int checked = 0;
        for (int i = 0; i < options.length; i++) {
            labels[i] = options[i].label;
            if (options[i] == settings.photoMode) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("Photo Mode")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    settings.photoMode = options[which];
                    settings.save(this);
                    if (activeRecording == null) {
                        bindCameraUseCases();
                    } else {
                        applyCamera2Controls();
                    }
                    d.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showWhiteBalanceDialog() {
        final String[] labels = {
                "Auto", "Warm (Incandescent)", "Fluorescent", "Warm Fluorescent",
                "Daylight", "Cloudy Daylight", "Twilight", "Shade"
        };
        final int[] values = {
                CameraMetadata.CONTROL_AWB_MODE_AUTO,
                CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT,
                CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT,
                CameraMetadata.CONTROL_AWB_MODE_WARM_FLUORESCENT,
                CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT,
                CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
                CameraMetadata.CONTROL_AWB_MODE_TWILIGHT,
                CameraMetadata.CONTROL_AWB_MODE_SHADE
        };
        int checked = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == settings.awbMode) { checked = i; break; }
        }
        new AlertDialog.Builder(this)
                .setTitle("White Balance")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    settings.awbMode = values[which];
                    settings.save(this);
                    applyCamera2Controls();
                    d.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showSceneModeDialog() {
        final String[] labels = {
                "Auto (Off)", "Landscape", "Action", "Beach", "Night",
                "Sunset", "Firework", "Steady Photo", "Sports", "Party", "Candle Light"
        };
        final int[] values = {
                CameraMetadata.CONTROL_SCENE_MODE_DISABLED,
                CameraMetadata.CONTROL_SCENE_MODE_LANDSCAPE,
                CameraMetadata.CONTROL_SCENE_MODE_ACTION,
                CameraMetadata.CONTROL_SCENE_MODE_BEACH,
                CameraMetadata.CONTROL_SCENE_MODE_NIGHT,
                CameraMetadata.CONTROL_SCENE_MODE_SUNSET,
                CameraMetadata.CONTROL_SCENE_MODE_FIREWORKS,
                CameraMetadata.CONTROL_SCENE_MODE_STEADYPHOTO,
                CameraMetadata.CONTROL_SCENE_MODE_SPORTS,
                CameraMetadata.CONTROL_SCENE_MODE_PARTY,
                CameraMetadata.CONTROL_SCENE_MODE_CANDLELIGHT
        };
        int checked = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == settings.sceneMode) { checked = i; break; }
        }
        new AlertDialog.Builder(this)
                .setTitle("Scene Mode")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    settings.sceneMode = values[which];
                    settings.save(this);
                    applyCamera2Controls();
                    d.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void applyFlashAndTorch() {
        if (imageCapture != null) {
            switch (settings.flashMode) {
                case AUTO:
                    imageCapture.setFlashMode(ImageCapture.FLASH_MODE_AUTO);
                    break;
                case ON:
                    imageCapture.setFlashMode(ImageCapture.FLASH_MODE_ON);
                    break;
                case OFF:
                case TORCH:
                default:
                    imageCapture.setFlashMode(ImageCapture.FLASH_MODE_OFF);
                    break;
            }
        }
        if (boundCamera != null && boundCamera.getCameraInfo().hasFlashUnit()) {
            boundCamera.getCameraControl().enableTorch(
                    settings.flashMode == CameraSettings.FlashModeOption.TORCH);
        }
    }

    @SuppressLint("UnsafeOptInUsageError")
    private void applyCamera2Controls() {
        if (boundCamera == null) return;
        CaptureRequestOptions.Builder builder = new CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, settings.afMode)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, settings.awbMode);

        if (settings.afMode == CameraMetadata.CONTROL_AF_MODE_OFF && maxManualFocusDistance > 0f) {
            builder.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, manualFocusDistance);
        }

        if (settings.photoMode == CameraSettings.PhotoModeOption.HDR) {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_USE_SCENE_MODE);
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_SCENE_MODE, CameraMetadata.CONTROL_SCENE_MODE_HDR);
        } else if (settings.sceneMode != CameraMetadata.CONTROL_SCENE_MODE_DISABLED) {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_USE_SCENE_MODE);
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_SCENE_MODE, settings.sceneMode);
        } else {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO);
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_SCENE_MODE, CameraMetadata.CONTROL_SCENE_MODE_DISABLED);
        }

        Camera2CameraControl.from(boundCamera.getCameraControl())
                .setCaptureRequestOptions(builder.build());
    }

    private void onShutterPressed() {
        if (activeRecording != null) {
            stopVideoRecording();
            return;
        }
        if (activeCountdown != null) {
            return;
        }
        if (settings.timerSeconds > 0) {
            startCountdown(settings.timerSeconds);
        } else {
            executeCaptureOrRecord();
        }
    }

    private void startCountdown(int seconds) {
        countdownOverlay.setVisibility(View.VISIBLE);
        tvCountdownNumber.setText(String.valueOf(seconds));
        activeCountdown = new CountDownTimer(seconds * 1000L, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                int remaining = (int) Math.ceil(millisUntilFinished / 1000.0);
                tvCountdownNumber.setText(String.valueOf(Math.max(1, remaining)));
            }

            @Override
            public void onFinish() {
                countdownOverlay.setVisibility(View.GONE);
                activeCountdown = null;
                executeCaptureOrRecord();
            }
        }.start();
    }

    private void cancelCountdown() {
        if (activeCountdown != null) {
            activeCountdown.cancel();
            activeCountdown = null;
        }
        countdownOverlay.setVisibility(View.GONE);
    }

    private void executeCaptureOrRecord() {
        if (isVideoMode) {
            startVideoRecording();
        } else {
            captureStampedPhoto();
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                if (!isSettingsOpen) {
                    bindCameraUseCases();
                }
            } catch (ExecutionException | InterruptedException e) {
                Log.e(TAG, "Camera initialization failed", e);
                Toast.makeText(this, "Camera failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindCameraUseCases() {
        if (cameraProvider == null) return;

        cameraProvider.unbindAll();
        if (overlayEffect != null) {
            overlayEffect.close();
            overlayEffect = null;
        }

        CameraSelector cameraSelector = settings.isFrontCamera
                ? CameraSelector.DEFAULT_FRONT_CAMERA
                : CameraSelector.DEFAULT_BACK_CAMERA;

        int rotation = getTargetRotation();

        preview = new Preview.Builder()
                .setTargetRotation(rotation)
                .build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        int captureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY;
        if (settings.photoMode == CameraSettings.PhotoModeOption.SRO) {
            captureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY;
        }

        imageCapture = new ImageCapture.Builder()
                .setCaptureMode(captureMode)
                .setTargetRotation(rotation)
                .build();

        QualitySelector qualitySelector = QualitySelector.fromOrderedList(
                Arrays.asList(settings.getCameraXQuality(), Quality.FHD, Quality.HD, Quality.SD),
                FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
        );

        Recorder.Builder recorderBuilder = new Recorder.Builder()
                .setQualitySelector(qualitySelector);

        if (settings.getBitrateBps() > 0) {
            recorderBuilder.setTargetVideoEncodingBitRate(settings.getBitrateBps());
        }

        Recorder recorder = recorderBuilder.build();
        VideoCapture.Builder<Recorder> vcBuilder = new VideoCapture.Builder<>(recorder)
                .setTargetRotation(rotation);

        if (MediaFormat.MIMETYPE_VIDEO_HEVC.equals(settings.codecMimeType)) {
            vcBuilder.setDynamicRange(DynamicRange.HLG_10_BIT);
        } else if (MediaFormat.MIMETYPE_VIDEO_AVC.equals(settings.codecMimeType)) {
            vcBuilder.setDynamicRange(DynamicRange.SDR);
        }

        if (settings.fps > 0) {
            vcBuilder.setTargetFrameRate(new Range<>(settings.fps, settings.fps));
        }
        videoCapture = vcBuilder.build();

        overlayEffect = new OverlayEffect(
                CameraEffect.PREVIEW | CameraEffect.VIDEO_CAPTURE,
                0,
                overlayHandler,
                throwable -> Log.e(TAG, "OverlayEffect error", throwable)
        );

        overlayEffect.setOnDrawListener(frame -> {
            Canvas canvas = frame.getOverlayCanvas();
            stampRenderer.drawOnOverlayCanvas(
                    canvas,
                    canvas.getWidth(),
                    canvas.getHeight(),
                    frame.getRotationDegrees(),
                    frame.isMirroring(),
                    settings,
                    locationHelper.getCurrentGpsText(),
                    locationHelper.getCurrentAddressText()
            );
            return true;
        });

        UseCaseGroup.Builder groupBuilder = new UseCaseGroup.Builder()
                .addUseCase(preview)
                .addUseCase(imageCapture)
                .addUseCase(videoCapture)
                .addEffect(overlayEffect);

        ViewPort viewPort = previewView.getViewPort();
        if (viewPort != null) {
            groupBuilder.setViewPort(viewPort);
        }

        try {
            boundCamera = cameraProvider.bindToLifecycle(this, cameraSelector, groupBuilder.build());
        } catch (IllegalArgumentException e) {
            Log.w(TAG, "Exact settings unsupported on this lens, falling back to Auto codec/FPS", e);
            Toast.makeText(this, "Requested FPS/Codec unsupported on this camera; using default.", Toast.LENGTH_SHORT).show();
            bindFallbackUseCases(cameraSelector, rotation, qualitySelector);
        }

        observeZoomState();
        queryManualFocusCapabilities();
        applyFlashAndTorch();
        applyCamera2Controls();
    }

    private void bindFallbackUseCases(CameraSelector selector, int rotation, QualitySelector qualitySelector) {
        cameraProvider.unbindAll();
        Recorder fallbackRecorder = new Recorder.Builder()
                .setQualitySelector(qualitySelector)
                .build();
        videoCapture = new VideoCapture.Builder<>(fallbackRecorder)
                .setTargetRotation(rotation)
                .build();

        UseCaseGroup.Builder groupBuilder = new UseCaseGroup.Builder()
                .addUseCase(preview)
                .addUseCase(imageCapture)
                .addUseCase(videoCapture)
                .addEffect(overlayEffect);

        ViewPort viewPort = previewView.getViewPort();
        if (viewPort != null) {
            groupBuilder.setViewPort(viewPort);
        }
        boundCamera = cameraProvider.bindToLifecycle(this, selector, groupBuilder.build());
    }

    private void captureStampedPhoto() {
        if (imageCapture == null) return;

        final String gpsSnapshot = locationHelper.getCurrentGpsText();
        final String addrSnapshot = locationHelper.getCurrentAddressText();
        final boolean mirror = settings.isFrontCamera;

        imageCapture.takePicture(ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageCapturedCallback() {
                    @Override
                    public void onCaptureSuccess(@NonNull ImageProxy image) {
                        int rotationDegrees = image.getImageInfo().getRotationDegrees();
                        Bitmap rawBitmap = image.toBitmap();
                        image.close();

                        ioExecutor.execute(() -> {
                            Bitmap upright = transformBitmap(rawBitmap, rotationDegrees, mirror);
                            Bitmap mutable = upright.isMutable()
                                    ? upright
                                    : upright.copy(Bitmap.Config.ARGB_8888, true);
                            if (upright != rawBitmap) {
                                rawBitmap.recycle();
                            }

                            stampRenderer.drawOnPhotoBitmap(mutable, settings, gpsSnapshot, addrSnapshot);
                            Uri savedUri = saveBitmapToGallery(mutable);
                            mutable.recycle();

                            mainHandler.post(() -> {
                                if (savedUri != null) {
                                    lastSavedMediaUri = savedUri;
                                    Toast.makeText(MainActivity.this, "Photo saved!", Toast.LENGTH_SHORT).show();
                                } else {
                                    Toast.makeText(MainActivity.this, "Failed to save photo", Toast.LENGTH_SHORT).show();
                                }
                            });
                        });
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        Log.e(TAG, "Photo capture failed", exception);
                        Toast.makeText(MainActivity.this, "Capture error: " + exception.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private Bitmap transformBitmap(Bitmap source, int rotationDegrees, boolean mirrorHorizontally) {
        if (rotationDegrees == 0 && !mirrorHorizontally) {
            return source;
        }
        Matrix matrix = new Matrix();
        if (rotationDegrees != 0) {
            matrix.postRotate(rotationDegrees);
        }
        if (mirrorHorizontally) {
            matrix.postScale(-1f, 1f);
        }
        return Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
    }

    private Uri saveBitmapToGallery(Bitmap bitmap) {
        String name = "IMG_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".jpg";
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/StampCam");
        }

        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) return null;

        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) return null;
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out);
            return uri;
        } catch (IOException e) {
            Log.e(TAG, "Error writing photo to MediaStore", e);
            return null;
        }
    }

    private void startVideoRecording() {
        if (videoCapture == null) return;

        String name = "VID_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".mp4";
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/StampCam");
        }

        MediaStoreOutputOptions outputOptions = new MediaStoreOutputOptions.Builder(
                getContentResolver(),
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(values).build();

        PendingRecording pending = videoCapture.getOutput()
                .prepareRecording(this, outputOptions);

        if (settings.recordAudio && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            pending.withAudioEnabled();
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(this), event -> {
            if (event instanceof VideoRecordEvent.Start) {
                recordingStartMillis = System.currentTimeMillis();
                tvRecordingTimer.setVisibility(View.VISIBLE);
                btnShutter.setBackgroundResource(R.drawable.bg_shutter_recording);
                mainHandler.post(recordingTimerRunnable);
            } else if (event instanceof VideoRecordEvent.Finalize) {
                VideoRecordEvent.Finalize finalizeEvent = (VideoRecordEvent.Finalize) event;
                activeRecording = null;
                mainHandler.removeCallbacks(recordingTimerRunnable);
                tvRecordingTimer.setVisibility(View.GONE);
                updateModeUi();

                if (!finalizeEvent.hasError()) {
                    lastSavedMediaUri = finalizeEvent.getOutputResults().getOutputUri();
                    Toast.makeText(this, "Video saved!", Toast.LENGTH_SHORT).show();
                } else {
                    Log.e(TAG, "Video recording error: " + finalizeEvent.getError(), finalizeEvent.getCause());
                    Toast.makeText(this, "Recording error: " + finalizeEvent.getError(), Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void stopVideoRecording() {
        if (activeRecording != null) {
            activeRecording.stop();
        }
    }

    private void applyOrientationPreference() {
        setRequestedOrientation(settings.orientationMode.activityOrientation);
    }

    private int getTargetRotation() {
        if (settings.orientationMode == CameraSettings.OrientationMode.PORTRAIT) {
            return Surface.ROTATION_0;
        } else if (settings.orientationMode == CameraSettings.OrientationMode.LANDSCAPE) {
            return Surface.ROTATION_90;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && getDisplay() != null) {
            return getDisplay().getRotation();
        }
        return getWindowManager().getDefaultDisplay().getRotation();
    }

    private void updateModeUi() {
        if (isVideoMode) {
            tvModeVideo.setTextColor(ContextCompat.getColor(this, R.color.accent_blue));
            tvModePhoto.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            btnShutter.setBackgroundResource(R.drawable.bg_shutter_video);
        } else {
            tvModePhoto.setTextColor(ContextCompat.getColor(this, R.color.accent_blue));
            tvModeVideo.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            btnShutter.setBackgroundResource(R.drawable.bg_shutter_photo);
        }
    }

    private void updateHud() {
        String fpsText = settings.fps > 0 ? settings.fps + "fps" : "Auto fps";
        String brText = settings.bitrateMbps > 0 ? settings.bitrateMbps + "Mbps" : "Auto BR";
        tvSpecBadge.setText(String.format(Locale.US, "%s • %s • %s • %s • %s",
                settings.resolutionKey, fpsText, settings.getCodecShortLabel(), brText, settings.orientationMode.label));
        tvTimerBadge.setText(settings.timerSeconds > 0 ? settings.timerSeconds + "s" : "Off");
    }

    private void openGallery() {
        Intent intent = new Intent(Intent.ACTION_VIEW);
        if (lastSavedMediaUri != null) {
            intent.setData(lastSavedMediaUri);
        } else {
            intent.setType("image/*");
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "No gallery app found", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasAllRequiredPermissions() {
        boolean camera = hasCameraPermission();
        boolean audio = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        boolean loc = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        return camera && audio && loc;
    }

    private void requestMissingPermissions() {
        List<String> perms = new ArrayList<>();
        perms.add(Manifest.permission.CAMERA);
        perms.add(Manifest.permission.RECORD_AUDIO);
        perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
        perms.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            perms.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        }
        permissionLauncher.launch(perms.toArray(new String[0]));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (locationHelper != null && locationHelper.hasLocationPermission()) {
            locationHelper.startUpdates();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (locationHelper != null) {
            locationHelper.stopUpdates();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cancelCountdown();
        if (overlayEffect != null) {
            overlayEffect.close();
        }
        if (overlayThread != null) {
            overlayThread.quitSafely();
        }
        if (locationHelper != null) {
            locationHelper.shutdown();
        }
        ioExecutor.shutdown();
    }
}