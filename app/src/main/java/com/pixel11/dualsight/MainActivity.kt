package com.pixel11.dualsight

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Outline
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.MediaActionSound
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.pixel11.dualsight.camera.DualCameraController
import com.pixel11.dualsight.camera.ExposureInfo
import com.pixel11.dualsight.camera.HardwareProfileDiscovery
import com.pixel11.dualsight.data.ExifMetadata
import com.pixel11.dualsight.data.GalleryStore
import com.pixel11.dualsight.data.SettingsStore
import com.pixel11.dualsight.imaging.DualPhotoCompositor
import com.pixel11.dualsight.model.CameraHardwareProfile
import com.pixel11.dualsight.model.CaptureMode
import com.pixel11.dualsight.model.CaptureSpec
import com.pixel11.dualsight.model.ColorLook
import com.pixel11.dualsight.model.DiscoveredLens
import com.pixel11.dualsight.model.FlashRingMode
import com.pixel11.dualsight.model.HudOverlayMode
import com.pixel11.dualsight.model.LayoutMode
import com.pixel11.dualsight.model.LookTarget
import com.pixel11.dualsight.ui.DrawableFactory
import com.pixel11.dualsight.ui.GridOverlayView
import com.pixel11.dualsight.ui.HistogramView
import com.pixel11.dualsight.ui.RollAngleMath
import com.pixel11.dualsight.ui.SpiritLevelView
import com.pixel11.dualsight.ui.StageGestureController
import com.pixel11.dualsight.ui.StatusPillBanner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity(), SensorEventListener {

    // Core controllers & stores
    private lateinit var settings: SettingsStore
    private lateinit var galleryStore: GalleryStore
    private lateinit var cameraController: DualCameraController
    private lateinit var hardwareProfile: CameraHardwareProfile

    // Root & main containers
    private lateinit var rootLayout: LinearLayout
    private lateinit var topHud: LinearLayout
    private lateinit var stageCard: FrameLayout
    private lateinit var rearContainer: FrameLayout
    private lateinit var frontContainer: FrameLayout
    private lateinit var previewRear: PreviewView
    private lateinit var previewFront: PreviewView
    private lateinit var frozenRearOverlay: ImageView
    private lateinit var frozenFrontOverlay: ImageView
    private lateinit var ringLightBorderView: View
    private lateinit var gridOverlayView: GridOverlayView
    private lateinit var spiritLevelView: SpiritLevelView
    private lateinit var histogramView: HistogramView
    private lateinit var splitGradeBadge: TextView
    private lateinit var statusPillBanner: StatusPillBanner
    private lateinit var permissionOverlay: LinearLayout

    // Exposure (EV) control
    private lateinit var evControlBox: LinearLayout
    private lateinit var evValueLabel: TextView
    private lateinit var evSeekBar: SeekBar
    private var evTargetIsFront = false
    private var activeEvInfo = ExposureInfo(false, -6, 6, 0, 1f / 3f)

    // Creative / Polaroid HUD
    private lateinit var creativeActionRow: LinearLayout
    private lateinit var btnFreezePrimary: TextView
    private lateinit var btnEditCaption: TextView
    private lateinit var btnShareLatest: TextView
    private lateinit var polaroidFooterBar: LinearLayout
    private lateinit var polaroidExifText: TextView
    private lateinit var polaroidCaptionText: TextView

    // Interactive zoom & focus HUD
    private lateinit var liveZoomHudBadge: LinearLayout
    private lateinit var liveZoomNumberText: TextView
    private lateinit var liveZoomSensorText: TextView
    private lateinit var focusAssembly: LinearLayout
    private lateinit var focusRingCircle: FrameLayout
    private lateinit var focusZoomBubble: TextView
    private lateinit var focusTagTitle: TextView
    private lateinit var focusTagSub: TextView

    // Top popovers & quick review
    private lateinit var dropdownOverlayContainer: FrameLayout
    private lateinit var viewDropdownMenu: LinearLayout
    private lateinit var lookDropdownMenu: LinearLayout
    private lateinit var quickSettingsMenu: LinearLayout
    private lateinit var btnLookTargetToggle: TextView
    private lateinit var rowQuickTripleSave: TextView
    private lateinit var rowQuickMaxRes: TextView
    private lateinit var rowQuickHudMode: TextView
    private lateinit var rowQuickResetPip: TextView
    private lateinit var quickReviewDrawer: LinearLayout
    private lateinit var quickReviewImage: ImageView
    private lateinit var flashOverlay: View
    private lateinit var countdownLabel: TextView

    // Top bar controls
    private lateinit var btnViewDropdown: TextView
    private lateinit var btnLookDropdown: TextView
    private lateinit var btnFlashChip: FrameLayout
    private lateinit var btnFlashIcon: ImageView
    private lateinit var btnTimerChip: FrameLayout
    private lateinit var btnTimerIcon: ImageView
    private lateinit var btnTimerText: TextView
    private lateinit var btnQuickSettings: FrameLayout
    private lateinit var btnQuickSettingsIcon: ImageView

    // Bottom / side camera deck
    private lateinit var bottomDeck: LinearLayout
    private lateinit var zoomCapsuleLayout: LinearLayout
    private lateinit var lensScroll: HorizontalScrollView
    private lateinit var lensCardsRowLayout: LinearLayout
    private lateinit var modeStripRow: LinearLayout
    private lateinit var shutterRowContainer: FrameLayout
    private lateinit var leftControlsGroup: LinearLayout
    private lateinit var shutterOuterRing: FrameLayout
    private lateinit var shutterInnerDisc: View
    private lateinit var btnSwapCams: LinearLayout
    private lateinit var thumbView: ImageView
    private lateinit var photoCountBadge: TextView
    private lateinit var resolutionTelemetryBadge: TextView

    private val deckZoomButtons = mutableMapOf<Float, TextView>()
    private val lensRoleCards = mutableMapOf<String, LinearLayout>()
    private val lensRoleTopTexts = mutableMapOf<String, TextView>()
    private val lensRoleSubTexts = mutableMapOf<String, TextView>()
    private val modeTabs = mutableMapOf<CaptureMode, TextView>()
    private val viewMenuRows = mutableMapOf<LayoutMode, TextView>()
    private val lookMenuRows = mutableMapOf<ColorLook, TextView>()

    // Sensors
    private var sensorManager: SensorManager? = null
    private var gravitySensor: Sensor? = null
    private var currentRollDeg: Float = 0f

    // App state (backed by SettingsStore where appropriate)
    private var layoutMode: LayoutMode = LayoutMode.PIP_CARD
    private var rearLook: ColorLook = ColorLook.NATURAL
    private var frontLook: ColorLook = ColorLook.NATURAL
    private var lookTarget: LookTarget = LookTarget.BOTH
    private var captureMode: CaptureMode = CaptureMode.PHOTO
    private var flashRingMode: FlashRingMode = FlashRingMode.OFF
    private var hudOverlayMode: HudOverlayMode = HudOverlayMode.OFF
    private var proMaxResMode: Boolean = false
    private var tripleSaveEnabled: Boolean = false
    private var swapSlots: Boolean = false
    private var timerSeconds: Int = 0
    private var customCaption: String = SettingsStore.DEFAULT_CAPTION
    private var pipScale: Float = 1.0f

    private var selectedLensKey: String = "AUTO"
    private var currentZoom: Float = 1.0f
    private var rearDigitalScale: Float = 1.0f
    private var lastZoomApplyMs: Long = 0L

    private var isPrimaryFrozen: Boolean = false
    private var frozenPrimaryIsFront: Boolean = false
    private var frozenPrimaryBitmap: Bitmap? = null

    private var pipDragX: Float = 0f
    private var pipDragY: Float = 0f
    private var hasCustomPipPos: Boolean = false
    private var systemInsets: Insets = Insets.NONE

    private var captureCount: Int = 0
    private var lastSavedUri: Uri? = null
    private var lastPreviewBitmap: Bitmap? = null
    private var isCameraProviderReady: Boolean = false
    private var isCountdownActive: Boolean = false
    private var isCapturingPhoto: Boolean = false
    private var activeCountdownRunnable: Runnable? = null
    private var activeBurstRunnable: Runnable? = null
    private val isActivityDestroyed = AtomicBoolean(false)

    private val shutterSound = MediaActionSound()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private val hideZoomHudRunnable = Runnable {
        liveZoomHudBadge.animate().alpha(0f).setDuration(240).start()
    }

    private val hideEvRunnable = Runnable {
        if (!hudOverlayMode.showLevel) {
            evControlBox.animate().alpha(0f).setDuration(200).withEndAction {
                evControlBox.visibility = View.GONE
                evControlBox.alpha = 1f
            }.start()
        }
    }

    private val histogramTickRunnable = object : Runnable {
        override fun run() {
            if (isActivityDestroyed.get()) return
            if (histogramView.visibility == View.VISIBLE && !isCapturingPhoto) {
                val sampleBmp = captureSmallPreviewSample(previewRear)
                if (sampleBmp != null) {
                    runOnIoSafely {
                        val bins = DualPhotoCompositor.computeLuminanceBins(sampleBmp)
                        sampleBmp.recycle()
                        mainHandler.post {
                            if (!isActivityDestroyed.get()) {
                                histogramView.updateBins(bins)
                            }
                        }
                    }
                }
            }
            mainHandler.postDelayed(this, HISTOGRAM_INTERVAL_MS)
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionOverlay.visibility = View.GONE
            initializeCameraStack()
        } else {
            permissionOverlay.visibility = View.VISIBLE
            statusPillBanner.showMessage("Camera permission is required for Dual Sight", 3000L, "#88EF4444")
        }
    }

    private fun dp(value: Int): Int = DrawableFactory.dp(this, value)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureWindow()

        settings = SettingsStore(this)
        galleryStore = GalleryStore(contentResolver)
        cameraController = DualCameraController(this)
        hardwareProfile = HardwareProfileDiscovery.discover(this)
        restorePersistedSettings()

        shutterSound.load(MediaActionSound.SHUTTER_CLICK)
        shutterSound.load(MediaActionSound.FOCUS_COMPLETE)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        buildAppUI()
        applyPersistedUiState()
        setupBackNavigation()
        updateOrientationLayout(resources.configuration.orientation)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            permissionOverlay.visibility = View.GONE
            initializeCameraStack()
        } else {
            permissionOverlay.visibility = View.VISIBLE
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun configureWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun restorePersistedSettings() {
        layoutMode = settings.layoutMode
        rearLook = settings.rearLook
        frontLook = settings.frontLook
        lookTarget = settings.lookTarget
        captureMode = settings.captureMode
        hudOverlayMode = settings.hudOverlayMode
        proMaxResMode = settings.proMaxResMode
        tripleSaveEnabled = settings.tripleSaveEnabled
        swapSlots = settings.swapSlots
        timerSeconds = settings.timerSeconds
        customCaption = settings.customCaption
        pipScale = settings.pipScale
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    isCountdownActive -> cancelCountdown(showFeedback = true)
                    quickReviewDrawer.visibility == View.VISIBLE -> {
                        quickReviewDrawer.visibility = View.GONE
                    }
                    dropdownOverlayContainer.visibility == View.VISIBLE -> {
                        dropdownOverlayContainer.visibility = View.GONE
                    }
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        gravitySensor?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        mainHandler.removeCallbacks(histogramTickRunnable)
        mainHandler.postDelayed(histogramTickRunnable, HISTOGRAM_INTERVAL_MS)
        applyFlashAndRingState(showBanner = false)
        refreshGalleryState()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            permissionOverlay.visibility = View.GONE
            if (!isCameraProviderReady) {
                initializeCameraStack()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
        mainHandler.removeCallbacks(histogramTickRunnable)
        cancelCountdown(showFeedback = false)
        cancelBurstIfActive()
        cameraController.setTorch(false)
        setScreenBrightnessOverride(false)
    }

    override fun onDestroy() {
        isActivityDestroyed.set(true)
        mainHandler.removeCallbacksAndMessages(null)
        statusPillBanner.clearPending()
        cameraController.unbindAll()
        shutterSound.release()
        ioExecutor.shutdown()
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (dropdownOverlayContainer.visibility == View.VISIBLE) {
                dropdownOverlayContainer.visibility = View.GONE
                return true
            }
            if (quickReviewDrawer.visibility == View.VISIBLE) {
                quickReviewDrawer.visibility = View.GONE
                return true
            }
            triggerPixelShutterSequence(shutterInnerDisc)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || spiritLevelView.visibility != View.VISIBLE) return
        val rawAngle = RollAngleMath.computeDisplayRollDegrees(
            gx = event.values[0],
            gy = event.values[1],
            displayRotation = getCurrentDisplayRotation()
        )
        currentRollDeg = RollAngleMath.smoothAngle(currentRollDeg, rawAngle, alpha = 0.22f)
        spiritLevelView.updateAngle(currentRollDeg)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateOrientationLayout(newConfig.orientation)
        cameraController.updateTargetRotation(getCurrentDisplayRotation())
    }

    private fun getCurrentDisplayRotation(): Int {
        return display?.rotation ?: Surface.ROTATION_0
    }

    // -------------------------------------------------------------------------
    // UI Construction
    // -------------------------------------------------------------------------

    private fun buildAppUI() {
        rootLayout = LinearLayout(this).apply {
            setBackgroundColor(Color.parseColor("#07080C"))
        }

        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { _, windowInsets ->
            val bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            if (bars != systemInsets) {
                systemInsets = bars
                applyRootPadding(resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
            }
            windowInsets
        }

        buildTopHud()
        buildStageCard()
        buildBottomDeck()

        attachStageGestures()
        setContentView(rootLayout)
    }

    private fun buildTopHud() {
        topHud = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = DrawableFactory.pill(this@MainActivity, "#1A1E2B", 24, "#2BFFFFFF", 1)
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }

        btnViewDropdown = TextView(this).apply {
            text = "View: ${layoutMode.label} ▾"
            textSize = 11.5f
            maxLines = 1
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = DrawableFactory.ripplePill(this@MainActivity, "#2D3347", 19, "#3DFFFFFF", 1)
            setPadding(dp(12), dp(0), dp(12), dp(0))
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                toggleTopPopover(PopoverType.VIEW)
            }
        }

        btnLookDropdown = TextView(this).apply {
            text = "Look: ${rearLook.label} ▾"
            textSize = 11.5f
            maxLines = 1
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = DrawableFactory.ripplePill(this@MainActivity, "#252B3C", 19, "#2BFFFFFF", 1)
            setPadding(dp(12), dp(0), dp(12), dp(0))
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                toggleTopPopover(PopoverType.LOOK)
            }
        }

        btnFlashIcon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setImageDrawable(DrawableFactory.tintedIcon(this@MainActivity, R.drawable.ic_flash, Color.WHITE))
        }
        btnFlashChip = FrameLayout(this).apply {
            contentDescription = "Flash and Ring-Light"
            background = DrawableFactory.rippleCircle(this@MainActivity, "#252B3C", "#2BFFFFFF", 1)
            addView(btnFlashIcon, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                flashRingMode = flashRingMode.next()
                applyFlashAndRingState(showBanner = true)
            }
        }

        btnTimerIcon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setImageDrawable(DrawableFactory.tintedIcon(this@MainActivity, R.drawable.ic_timer, Color.WHITE))
        }
        btnTimerText = TextView(this).apply {
            textSize = 11f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        btnTimerChip = FrameLayout(this).apply {
            contentDescription = "Self-timer"
            background = DrawableFactory.rippleCircle(this@MainActivity, "#252B3C", "#2BFFFFFF", 1)
            addView(btnTimerIcon, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            addView(btnTimerText, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                timerSeconds = when (timerSeconds) {
                    0 -> 3
                    3 -> 5
                    else -> 0
                }
                settings.timerSeconds = timerSeconds
                updateTimerChipUI()
                statusPillBanner.showMessage(if (timerSeconds == 0) "Timer Off" else "Self-Timer: ${timerSeconds}s")
            }
        }

        btnQuickSettingsIcon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setImageDrawable(DrawableFactory.tintedIcon(this@MainActivity, R.drawable.ic_tune, Color.WHITE))
        }
        btnQuickSettings = FrameLayout(this).apply {
            contentDescription = "Pro Quick Settings"
            background = DrawableFactory.rippleCircle(this@MainActivity, "#252B3C", "#2BFFFFFF", 1)
            addView(btnQuickSettingsIcon, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                toggleTopPopover(PopoverType.QUICK_SETTINGS)
            }
        }

        topHud.addView(
            btnViewDropdown,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)).apply { rightMargin = dp(6) }
        )
        topHud.addView(
            btnLookDropdown,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38))
        )
        topHud.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        topHud.addView(
            btnFlashChip,
            LinearLayout.LayoutParams(dp(38), dp(38)).apply { rightMargin = dp(6) }
        )
        topHud.addView(
            btnTimerChip,
            LinearLayout.LayoutParams(dp(38), dp(38)).apply { rightMargin = dp(6) }
        )
        topHud.addView(
            btnQuickSettings,
            LinearLayout.LayoutParams(dp(38), dp(38))
        )
    }

    private fun buildStageCard() {
        stageCard = FrameLayout(this).apply {
            background = DrawableFactory.pill(this@MainActivity, "#000000", 24, "#29FFFFFF", 1)
            clipChildren = true
            clipToPadding = true
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(24).toFloat())
                }
            }
        }

        rearContainer = FrameLayout(this).apply {
            clipChildren = true
            clipToPadding = true
            elevation = 0f
        }
        frontContainer = FrameLayout(this).apply {
            clipChildren = true
            clipToPadding = true
            elevation = dp(4).toFloat()
        }

        previewRear = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        previewFront = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }

        frozenRearOverlay = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        frozenFrontOverlay = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }

        ringLightBorderView = View(this).apply {
            background = DrawableFactory.pill(this@MainActivity, "#00000000", 22, "#FFFBEB", 7)
            visibility = View.GONE
        }

        rearContainer.addView(previewRear, matchParent())
        rearContainer.addView(frozenRearOverlay, matchParent())
        frontContainer.addView(previewFront, matchParent())
        frontContainer.addView(frozenFrontOverlay, matchParent())
        frontContainer.addView(ringLightBorderView, matchParent())

        stageCard.addView(rearContainer)
        stageCard.addView(frontContainer)

        stageCard.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if ((right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)) {
                stageCard.post { applyFrontCameraLayout() }
            }
        }

        buildPolaroidFooter()
        buildHudOverlays()
        buildExposureControl()
        buildCreativeActionRow()
        buildZoomAndFocusHud()
        buildStatusAndPermissionOverlays()
        buildTopPopovers()
        buildQuickReviewDrawer()

        countdownLabel = TextView(this).apply {
            text = "3"
            textSize = 68f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            gravity = Gravity.CENTER
            setShadowLayer(12f, 0f, 3f, Color.parseColor("#AA000000"))
            visibility = View.GONE
            elevation = dp(28).toFloat()
        }
        stageCard.addView(countdownLabel, matchParent())

        flashOverlay = View(this).apply {
            background = DrawableFactory.pill(this@MainActivity, "#FFFFFF", 24, "#3B82F6", 4)
            alpha = 0f
            isClickable = false
            elevation = dp(30).toFloat()
        }
        stageCard.addView(flashOverlay, matchParent())
    }

    private fun buildPolaroidFooter() {
        polaroidFooterBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setPadding(dp(14), dp(6), dp(14), dp(8))
            visibility = View.GONE
            elevation = dp(10).toFloat()
            setOnClickListener { promptCustomCaptionDialog() }
        }
        polaroidExifText = TextView(this).apply {
            text = formatPolaroidExifLine(currentZoom)
            textSize = 10.5f
            setTextColor(Color.parseColor("#334155"))
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        polaroidCaptionText = TextView(this).apply {
            text = customCaption
            textSize = 12.5f
            setTextColor(Color.parseColor("#0F172A"))
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
        }
        polaroidFooterBar.addView(polaroidExifText)
        polaroidFooterBar.addView(polaroidCaptionText)
        stageCard.addView(
            polaroidFooterBar,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(56), Gravity.BOTTOM)
        )
    }

    private fun buildHudOverlays() {
        gridOverlayView = GridOverlayView(this).apply {
            visibility = View.GONE
            elevation = dp(12).toFloat()
        }
        stageCard.addView(gridOverlayView, matchParent())

        spiritLevelView = SpiritLevelView(this).apply {
            visibility = View.GONE
            elevation = dp(14).toFloat()
            onLevelLocked = {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
        stageCard.addView(spiritLevelView, matchParent())

        val topLeftHudCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            elevation = dp(18).toFloat()
        }
        histogramView = HistogramView(this).apply {
            visibility = View.GONE
        }
        splitGradeBadge = TextView(this).apply {
            text = ""
            textSize = 9.5f
            setTextColor(Color.parseColor("#FDE047"))
            typeface = Typeface.MONOSPACE
            background = DrawableFactory.pill(this@MainActivity, "#99090A0F", 10, "#33FFFFFF", 1)
            setPadding(dp(8), dp(3), dp(8), dp(3))
            visibility = View.GONE
        }
        topLeftHudCol.addView(
            histogramView,
            LinearLayout.LayoutParams(dp(116), dp(52)).apply { bottomMargin = dp(4) }
        )
        topLeftHudCol.addView(
            splitGradeBadge,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        stageCard.addView(
            topLeftHudCol,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            ).apply {
                topMargin = dp(10)
                leftMargin = dp(12)
            }
        )

        resolutionTelemetryBadge = TextView(this).apply {
            text = "${hardwareProfile.deviceModel} • R:${hardwareProfile.rearSensorMp}MP • F:${hardwareProfile.frontSensorMp}MP"
            textSize = 10f
            setTextColor(Color.parseColor("#E2E8F0"))
            typeface = Typeface.MONOSPACE
            background = DrawableFactory.pill(this@MainActivity, "#88090A0F", 12, "#28FFFFFF", 1)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            elevation = dp(18).toFloat()
        }
        stageCard.addView(
            resolutionTelemetryBadge,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply {
                topMargin = dp(10)
                rightMargin = dp(12)
            }
        )
    }

    private fun buildExposureControl() {
        evControlBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = DrawableFactory.pill(this@MainActivity, "#B3090A0F", 18, "#44FACC15", 1)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            elevation = dp(19).toFloat()
            visibility = View.GONE
        }
        evValueLabel = TextView(this).apply {
            text = "R EV 0.0"
            textSize = 10f
            setTextColor(Color.parseColor("#FACC15"))
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
        }
        evSeekBar = SeekBar(this).apply {
            max = 12
            progress = 6
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val targetIndex = activeEvInfo.minIndex + progress
                        val appliedEv = cameraController.applyExposureIndex(evTargetIsFront, targetIndex)
                        if (appliedEv != null) {
                            updateEvLabel(evTargetIsFront, appliedEv)
                        }
                        scheduleEvAutoHide()
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                    mainHandler.removeCallbacks(hideEvRunnable)
                }
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    scheduleEvAutoHide()
                }
            })
        }
        evControlBox.addView(evValueLabel)
        evControlBox.addView(evSeekBar, LinearLayout.LayoutParams(dp(108), dp(28)))
        stageCard.addView(
            evControlBox,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL or Gravity.END
            ).apply {
                rightMargin = dp(10)
            }
        )
    }

    private fun buildCreativeActionRow() {
        creativeActionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            elevation = dp(20).toFloat()
            visibility = View.GONE
        }
        btnFreezePrimary = buildActionPill("Freeze Main", R.drawable.ic_freeze, "#CC1E293B", Color.WHITE) {
            toggleFreezePrimary()
        }
        btnEditCaption = buildActionPill("Caption", R.drawable.ic_edit, "#CC1E293B", Color.WHITE) {
            promptCustomCaptionDialog()
        }
        btnShareLatest = buildActionPill("Share", R.drawable.ic_share, "#FACC15", Color.BLACK) {
            shareLatestPhoto()
        }

        creativeActionRow.addView(
            btnFreezePrimary,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)).apply { rightMargin = dp(6) }
        )
        creativeActionRow.addView(
            btnEditCaption,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)).apply { rightMargin = dp(6) }
        )
        creativeActionRow.addView(
            btnShareLatest,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34))
        )

        stageCard.addView(
            creativeActionRow,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                bottomMargin = dp(66)
            }
        )
    }

    private fun buildActionPill(
        label: String,
        iconRes: Int,
        fillHex: String,
        textColor: Int,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            textSize = 11.5f
            setTextColor(textColor)
            gravity = Gravity.CENTER_VERTICAL
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = DrawableFactory.ripplePill(this@MainActivity, fillHex, 17, "#38FFFFFF", 1)
            setPadding(dp(11), 0, dp(12), 0)
            compoundDrawablePadding = dp(5)
            val icon = DrawableFactory.tintedIcon(this@MainActivity, iconRes, textColor)
            icon?.setBounds(0, 0, dp(14), dp(14))
            setCompoundDrawables(icon, null, null, null)
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            }
        }
    }

    private fun buildZoomAndFocusHud() {
        liveZoomHudBadge = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = DrawableFactory.pill(this@MainActivity, "#CC151822", 20, "#88FACC15", 1)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            elevation = dp(21).toFloat()
            alpha = 0f
        }
        liveZoomNumberText = TextView(this).apply {
            text = "1.0x"
            textSize = 17f
            setTextColor(Color.parseColor("#FACC15"))
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        liveZoomSensorText = TextView(this).apply {
            text = "WIDE • ${hardwareProfile.rearSensorMp}MP"
            textSize = 10f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.MONOSPACE
        }
        liveZoomHudBadge.addView(liveZoomNumberText)
        liveZoomHudBadge.addView(liveZoomSensorText)
        stageCard.addView(
            liveZoomHudBadge,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                bottomMargin = dp(20)
            }
        )

        focusAssembly = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = 0f
            elevation = dp(22).toFloat()
        }
        focusRingCircle = FrameLayout(this).apply {
            background = DrawableFactory.circle(this@MainActivity, "#18FACC15", "#FACC15", 2)
        }
        val focusBadgePill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = DrawableFactory.pill(this@MainActivity, "#CC151822", 20, "#66FACC15", 1)
            setPadding(dp(6), dp(5), dp(12), dp(5))
        }
        focusZoomBubble = TextView(this).apply {
            text = "1x"
            textSize = 11f
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = DrawableFactory.circle(this@MainActivity, "#FACC15")
        }
        val focusTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), 0, 0, 0)
        }
        focusTagTitle = TextView(this).apply {
            text = "WIDE"
            textSize = 11f
            setTextColor(Color.parseColor("#FDE047"))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        focusTagSub = TextView(this).apply {
            text = "AF • LOCKED"
            textSize = 9.5f
            setTextColor(Color.WHITE)
            typeface = Typeface.MONOSPACE
        }
        focusTextCol.addView(focusTagTitle)
        focusTextCol.addView(focusTagSub)
        focusBadgePill.addView(focusZoomBubble, LinearLayout.LayoutParams(dp(26), dp(26)))
        focusBadgePill.addView(focusTextCol)

        focusAssembly.addView(focusRingCircle, LinearLayout.LayoutParams(dp(64), dp(64)))
        focusAssembly.addView(
            focusBadgePill,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = dp(4)
            }
        )
        stageCard.addView(
            focusAssembly,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        )
    }

    private fun buildStatusAndPermissionOverlays() {
        statusPillBanner = StatusPillBanner(this).apply {
            elevation = dp(24).toFloat()
        }
        stageCard.addView(
            statusPillBanner,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = dp(42)
            }
        )

        permissionOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#EE0B0E17"))
            setPadding(dp(28), dp(28), dp(28), dp(28))
            elevation = dp(25).toFloat()
            visibility = View.GONE
            isClickable = true
        }
        val permTitle = TextView(this).apply {
            text = "Camera Access Required"
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        val permBody = TextView(this).apply {
            text = "Dual Sight Pro needs camera permission to stream both rear and front lenses simultaneously."
            textSize = 13f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(18))
        }
        val btnGrant = TextView(this).apply {
            text = "Grant Permission"
            textSize = 13f
            setTextColor(Color.BLACK)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            background = DrawableFactory.ripplePill(this@MainActivity, "#FACC15", 20)
            setPadding(dp(22), dp(11), dp(22), dp(11))
            setOnClickListener {
                if (shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                } else {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", packageName, null)
                    )
                    runCatching { startActivity(intent) }
                }
            }
        }
        permissionOverlay.addView(permTitle)
        permissionOverlay.addView(permBody)
        permissionOverlay.addView(btnGrant)
        stageCard.addView(permissionOverlay, matchParent())
    }

    private fun buildTopPopovers() {
        dropdownOverlayContainer = FrameLayout(this).apply {
            visibility = View.GONE
            elevation = dp(26).toFloat()
            setBackgroundColor(Color.parseColor("#38000000"))
            setOnClickListener { visibility = View.GONE }
        }

        // 1. View layout popover
        viewDropdownMenu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = DrawableFactory.pill(this@MainActivity, "#F2171B26", 18, "#38FFFFFF", 1)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            visibility = View.GONE
            isClickable = true
        }
        LayoutMode.entries.forEach { mode ->
            val row = TextView(this).apply {
                text = mode.label
                textSize = 13f
                setTextColor(Color.WHITE)
                setPadding(dp(14), dp(10), dp(20), dp(10))
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    layoutMode = mode
                    settings.layoutMode = mode
                    hasCustomPipPos = false
                    btnViewDropdown.text = "View: ${mode.label} ▾"
                    updatePopoverSelectionStyles()
                    dropdownOverlayContainer.visibility = View.GONE
                    applyFrontCameraLayout()
                }
            }
            viewMenuRows[mode] = row
            viewDropdownMenu.addView(row, LinearLayout.LayoutParams(dp(172), LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        // 2. Look / split-grade popover
        lookDropdownMenu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = DrawableFactory.pill(this@MainActivity, "#F2171B26", 18, "#38FFFFFF", 1)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            visibility = View.GONE
            isClickable = true
        }
        btnLookTargetToggle = TextView(this).apply {
            text = "${lookTarget.buttonLabel} ⇄"
            textSize = 11.5f
            setTextColor(Color.parseColor("#FACC15"))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = DrawableFactory.ripplePill(this@MainActivity, "#282E42", 12, "#55FACC15", 1)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                lookTarget = lookTarget.next()
                settings.lookTarget = lookTarget
                text = "${lookTarget.buttonLabel} ⇄"
                updatePopoverSelectionStyles()
            }
        }
        lookDropdownMenu.addView(
            btnLookTargetToggle,
            LinearLayout.LayoutParams(dp(182), LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) }
        )
        ColorLook.entries.forEach { look ->
            val row = TextView(this).apply {
                text = look.label
                textSize = 13f
                setTextColor(Color.WHITE)
                setPadding(dp(14), dp(9), dp(20), dp(9))
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    when (lookTarget) {
                        LookTarget.REAR_ONLY -> rearLook = look
                        LookTarget.FRONT_ONLY -> frontLook = look
                        LookTarget.BOTH -> {
                            rearLook = look
                            frontLook = look
                        }
                    }
                    settings.rearLook = rearLook
                    settings.frontLook = frontLook
                    updateLookButtonLabel()
                    updatePopoverSelectionStyles()
                    dropdownOverlayContainer.visibility = View.GONE
                    applyLiveLookFilter()
                }
            }
            lookMenuRows[look] = row
            lookDropdownMenu.addView(row, LinearLayout.LayoutParams(dp(182), LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        // 3. Pro Quick Settings popover
        quickSettingsMenu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = DrawableFactory.pill(this@MainActivity, "#F2171B26", 18, "#38FFFFFF", 1)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            visibility = View.GONE
            isClickable = true
        }
        rowQuickTripleSave = buildQuickSettingRow {
            tripleSaveEnabled = !tripleSaveEnabled
            settings.tripleSaveEnabled = tripleSaveEnabled
            updateQuickSettingsRowsUI()
            statusPillBanner.showMessage(
                if (tripleSaveEnabled) "3x Save On: Composite + Rear + Front" else "Single Composite Save"
            )
        }
        rowQuickMaxRes = buildQuickSettingRow {
            proMaxResMode = !proMaxResMode
            settings.proMaxResMode = proMaxResMode
            updateQuickSettingsRowsUI()
            statusPillBanner.showMessage(
                if (proMaxResMode) "4:3 Max Sensor Stream" else "16:9 Widescreen Stream"
            )
            bindDualCamerasSafely()
        }
        rowQuickHudMode = buildQuickSettingRow {
            hudOverlayMode = hudOverlayMode.next()
            settings.hudOverlayMode = hudOverlayMode
            applyHudOverlayState()
            updateQuickSettingsRowsUI()
            statusPillBanner.showMessage("Pro HUD: ${hudOverlayMode.label}")
        }
        rowQuickResetPip = buildQuickSettingRow {
            pipScale = 1.0f
            settings.pipScale = 1.0f
            hasCustomPipPos = false
            applyFrontCameraLayout()
            dropdownOverlayContainer.visibility = View.GONE
            statusPillBanner.showMessage("PiP size & position reset")
        }
        quickSettingsMenu.addView(rowQuickTripleSave, LinearLayout.LayoutParams(dp(224), LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
        quickSettingsMenu.addView(rowQuickMaxRes, LinearLayout.LayoutParams(dp(224), LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
        quickSettingsMenu.addView(rowQuickHudMode, LinearLayout.LayoutParams(dp(224), LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
        quickSettingsMenu.addView(rowQuickResetPip, LinearLayout.LayoutParams(dp(224), LinearLayout.LayoutParams.WRAP_CONTENT))

        dropdownOverlayContainer.addView(
            viewDropdownMenu,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
                topMargin = dp(8)
                leftMargin = dp(8)
            }
        )
        dropdownOverlayContainer.addView(
            lookDropdownMenu,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
                topMargin = dp(8)
                leftMargin = dp(8)
            }
        )
        dropdownOverlayContainer.addView(
            quickSettingsMenu,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
                topMargin = dp(8)
                rightMargin = dp(8)
            }
        )
        stageCard.addView(dropdownOverlayContainer, matchParent())
    }

    private fun buildQuickSettingRow(onClick: () -> Unit): TextView {
        return TextView(this).apply {
            textSize = 12.5f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            }
        }
    }

    private fun buildQuickReviewDrawer() {
        quickReviewDrawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = DrawableFactory.pill(this@MainActivity, "#F511141E", 24, "#38FFFFFF", 1)
            setPadding(dp(16), dp(16), dp(16), dp(14))
            visibility = View.GONE
            elevation = dp(27).toFloat()
            isClickable = true
        }
        quickReviewImage = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = DrawableFactory.pill(this@MainActivity, "#090B12", 14)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(14).toFloat())
                }
            }
        }
        val reviewBtnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        }

        val btnShare = buildActionPill("Share", R.drawable.ic_share, "#FACC15", Color.BLACK) {
            shareLatestPhoto()
        }
        val btnGallery = buildActionPill("Photos", R.drawable.ic_gallery, "#2563EB", Color.WHITE) {
            openLatestInGallery()
        }
        val btnDelete = FrameLayout(this).apply {
            contentDescription = "Delete photo"
            background = DrawableFactory.ripplePill(this@MainActivity, "#3B1E24", 17, "#66EF4444", 1)
            addView(
                ImageView(this@MainActivity).apply {
                    setImageDrawable(DrawableFactory.tintedIcon(this@MainActivity, R.drawable.ic_delete, Color.parseColor("#FCA5A5")))
                },
                FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
            )
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                confirmDeleteLatestPhoto()
            }
        }
        val btnClose = FrameLayout(this).apply {
            contentDescription = "Close preview"
            background = DrawableFactory.ripplePill(this@MainActivity, "#283044", 17, "#33FFFFFF", 1)
            addView(
                ImageView(this@MainActivity).apply {
                    setImageDrawable(DrawableFactory.tintedIcon(this@MainActivity, R.drawable.ic_close, Color.WHITE))
                },
                FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
            )
            setOnClickListener { quickReviewDrawer.visibility = View.GONE }
        }

        reviewBtnRow.addView(btnShare, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)).apply { rightMargin = dp(8) })
        reviewBtnRow.addView(btnGallery, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)).apply { rightMargin = dp(8) })
        reviewBtnRow.addView(btnDelete, LinearLayout.LayoutParams(dp(38), dp(38)).apply { rightMargin = dp(8) })
        reviewBtnRow.addView(btnClose, LinearLayout.LayoutParams(dp(38), dp(38)))

        quickReviewDrawer.addView(quickReviewImage, LinearLayout.LayoutParams(dp(250), dp(310)))
        quickReviewDrawer.addView(reviewBtnRow)
        stageCard.addView(
            quickReviewDrawer,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )
    }

    private fun buildBottomDeck() {
        bottomDeck = LinearLayout(this).apply {
            setBackgroundColor(Color.parseColor("#07080C"))
        }

        zoomCapsuleLayout = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = DrawableFactory.pill(this@MainActivity, "#161A25", 26, "#28FFFFFF", 1)
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }

        lensScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        lensCardsRowLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        lensScroll.addView(lensCardsRowLayout)

        modeStripRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        CaptureMode.entries.forEach { mode ->
            val tab = TextView(this).apply {
                text = mode.tabLabel
                textSize = 11f
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(5), dp(14), dp(5))
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    captureMode = mode
                    settings.captureMode = mode
                    if (captureMode != CaptureMode.FREEZE_BOOTH && isPrimaryFrozen) {
                        clearFrozenPrimary()
                    }
                    updateModeStripUI()
                    updateCreativeActionVisibility()
                }
            }
            modeTabs[mode] = tab
            modeStripRow.addView(
                tab,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)).apply {
                    leftMargin = dp(4)
                    rightMargin = dp(4)
                }
            )
        }

        shutterRowContainer = FrameLayout(this)

        leftControlsGroup = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val galleryWellFrame = FrameLayout(this)
        thumbView = ImageView(this).apply {
            contentDescription = "Open latest capture"
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = DrawableFactory.circle(this@MainActivity, "#1E293B", "#80FFFFFF", 2)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            setOnClickListener {
                if (lastPreviewBitmap != null) {
                    quickReviewImage.setImageBitmap(lastPreviewBitmap)
                    quickReviewDrawer.visibility =
                        if (quickReviewDrawer.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                } else {
                    statusPillBanner.showMessage("Tap shutter to capture your first Dual Sight photo")
                }
            }
        }
        photoCountBadge = TextView(this).apply {
            text = "0"
            textSize = 10f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = DrawableFactory.circle(this@MainActivity, "#2563EB", "#07080C", 2)
            visibility = View.GONE
        }
        galleryWellFrame.addView(thumbView, FrameLayout.LayoutParams(dp(50), dp(50), Gravity.CENTER))
        galleryWellFrame.addView(photoCountBadge, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP or Gravity.END))

        val btnAfFocus = FrameLayout(this).apply {
            contentDescription = "Center autofocus"
            background = DrawableFactory.rippleCircle(this@MainActivity, "#1F2330", "#33FFFFFF", 1)
            addView(
                ImageView(this@MainActivity).apply {
                    setImageDrawable(DrawableFactory.tintedIcon(this@MainActivity, R.drawable.ic_focus, Color.WHITE))
                },
                FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
            )
            setOnClickListener {
                triggerTapToFocus(stageCard.width / 2f, stageCard.height / 2f, focusFront = swapSlots)
            }
        }

        leftControlsGroup.addView(galleryWellFrame, LinearLayout.LayoutParams(dp(54), dp(54)))
        leftControlsGroup.addView(
            btnAfFocus,
            LinearLayout.LayoutParams(dp(46), dp(46)).apply { leftMargin = dp(10) }
        )

        shutterOuterRing = FrameLayout(this).apply {
            contentDescription = "Capture Dual Sight photo"
            background = DrawableFactory.circle(this@MainActivity, "#00000000", "#FFFFFF", 3)
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        shutterInnerDisc = View(this).apply {
            background = DrawableFactory.circle(this@MainActivity, "#F8FAFC", "#CBD5E1", 2)
        }
        shutterOuterRing.addView(shutterInnerDisc, matchParent())
        shutterOuterRing.setOnClickListener {
            triggerPixelShutterSequence(shutterInnerDisc)
        }

        btnSwapCams = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            contentDescription = "Swap rear and front cameras"
            background = DrawableFactory.ripplePill(this@MainActivity, "#1F2330", 24, "#33FFFFFF", 1)
            setPadding(dp(12), 0, dp(14), 0)
            addView(
                ImageView(this@MainActivity).apply {
                    setImageDrawable(DrawableFactory.tintedIcon(this@MainActivity, R.drawable.ic_swap, Color.WHITE))
                },
                LinearLayout.LayoutParams(dp(18), dp(18)).apply { rightMargin = dp(5) }
            )
            addView(
                TextView(this@MainActivity).apply {
                    text = "Swap"
                    textSize = 12.5f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                }
            )
            setOnClickListener {
                performSwapCameras()
            }
        }
    }

    private fun attachStageGestures() {
        StageGestureController(
            context = this,
            stageCard = stageCard,
            getIsFloatingLayout = { layoutMode.isFloating },
            getFloatingContainer = { if (swapSlots) rearContainer else frontContainer },
            getIsFrontAtPoint = { x, y ->
                val secondary = if (swapSlots) rearContainer else frontContainer
                val insideSecondary = x >= secondary.x && x <= secondary.x + secondary.width &&
                    y >= secondary.y && y <= secondary.y + secondary.height
                if (insideSecondary) !swapSlots else swapSlots
            },
            onTapToFocus = { x, y, isFront ->
                if (dropdownOverlayContainer.visibility == View.VISIBLE) {
                    dropdownOverlayContainer.visibility = View.GONE
                } else {
                    triggerTapToFocus(x, y, focusFront = isFront)
                }
            },
            onStagePinchZoom = { scaleFactor ->
                val nextZoom = (currentZoom * scaleFactor).coerceIn(hardwareProfile.minZoom, hardwareProfile.maxZoom)
                val now = SystemClock.uptimeMillis()
                if (now - lastZoomApplyMs >= 16L) {
                    lastZoomApplyMs = now
                    setZoomSmooth(nextZoom)
                }
            },
            onPipPinchResize = { scaleFactor ->
                pipScale = (pipScale * scaleFactor).coerceIn(0.72f, 1.45f)
                settings.pipScale = pipScale
                applyFrontCameraLayout()
            },
            onPipMoved = { newX, newY, snapFinal ->
                val secondary = if (swapSlots) rearContainer else frontContainer
                pipDragX = newX
                pipDragY = newY
                hasCustomPipPos = true
                if (snapFinal) {
                    secondary.animate().x(newX).y(newY).setDuration(180).start()
                } else {
                    secondary.animate().cancel()
                    secondary.x = newX
                    secondary.y = newY
                }
            },
            onPipDoubleTapSwap = {
                performSwapCameras()
                statusPillBanner.showMessage("Cameras swapped")
            }
        ).attach()
    }

    private fun applyPersistedUiState() {
        btnViewDropdown.text = "View: ${layoutMode.label} ▾"
        btnLookTargetToggle.text = "${lookTarget.buttonLabel} ⇄"
        polaroidCaptionText.text = customCaption
        updateLookButtonLabel()
        updateTimerChipUI()
        updateModeStripUI()
        applyHudOverlayState()
        updateQuickSettingsRowsUI()
        updatePopoverSelectionStyles()
        applyLiveLookFilter()
        updateCreativeActionVisibility()
    }

    // -------------------------------------------------------------------------
    // Camera Lifecycle & Controls
    // -------------------------------------------------------------------------

    private fun initializeCameraStack() {
        cameraController.initialize(
            onReady = {
                isCameraProviderReady = true
                bindDualCamerasSafely()
            },
            onError = { message ->
                statusPillBanner.showMessage(message, 3500L, "#88EF4444")
            }
        )
    }

    private fun bindDualCamerasSafely() {
        if (!isCameraProviderReady || isActivityDestroyed.get()) return
        cameraController.bindDualCameras(
            lifecycleOwner = this,
            previewRear = previewRear,
            previewFront = previewFront,
            proMaxResMode = proMaxResMode,
            profile = hardwareProfile,
            targetRotation = getCurrentDisplayRotation(),
            torchEnabled = flashRingMode.usesRearTorch
        ) { result ->
            if (isActivityDestroyed.get()) return@bindDualCameras

            frontContainer.visibility = if (result.isConcurrentActive) View.VISIBLE else View.GONE
            if (!result.isConcurrentActive && result.fallbackReason != null) {
                statusPillBanner.showMessage(result.fallbackReason, 3400L, "#88F59E0B")
            }

            setZoomSmooth(currentZoom, showHud = false)
            updateLiveResolutionBadge()
            syncEvControlForCamera(evTargetIsFront)
        }
    }

    private fun selectLensCard(lens: DiscoveredLens) {
        selectedLensKey = lens.key
        updateLensRoleCardsUI()
        setZoomSmooth(lens.targetZoom, showHud = true)
    }

    private fun setZoomSmooth(targetZoom: Float, showHud: Boolean = true) {
        val result = cameraController.applyZoom(
            targetZoom = targetZoom,
            minBound = hardwareProfile.minZoom,
            maxBound = hardwareProfile.maxZoom
        )
        currentZoom = result.requestedZoom
        rearDigitalScale = result.extraDigitalScale
        previewRear.scaleX = rearDigitalScale
        previewRear.scaleY = rearDigitalScale

        updateZoomButtonsUI()
        val matched = HardwareProfileDiscovery.resolveLensForZoom(hardwareProfile.lenses, currentZoom)
        if (matched != null && selectedLensKey != "AUTO") {
            selectedLensKey = matched.key
        }
        updateLensRoleCardsUI()

        polaroidExifText.text = formatPolaroidExifLine(currentZoom)
        updateLiveResolutionBadge()

        if (showHud) {
            val rounded = (currentZoom * 10f).roundToInt() / 10f
            liveZoomNumberText.text = "${rounded}x"
            val eqMm = (hardwareProfile.baseFocalLengthMm * currentZoom).roundToInt()
            val lensName = when {
                currentZoom < 0.92f -> "ULTRA-WIDE"
                currentZoom >= 2.8f -> "TELEPHOTO"
                else -> "WIDE"
            }
            liveZoomSensorText.text = "$lensName • ${eqMm}mm • ${hardwareProfile.rearSensorMp}MP"
            liveZoomHudBadge.animate().cancel()
            liveZoomHudBadge.alpha = 1f
            mainHandler.removeCallbacks(hideZoomHudRunnable)
            mainHandler.postDelayed(hideZoomHudRunnable, 1500L)
        }
    }

    private fun performSwapCameras() {
        btnSwapCams.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        swapSlots = !swapSlots
        settings.swapSlots = swapSlots
        if (isPrimaryFrozen) {
            clearFrozenPrimary()
        }
        applyFrontCameraLayout()
    }

    private fun triggerTapToFocus(stageX: Float, stageY: Float, focusFront: Boolean) {
        val effectiveFront = focusFront && cameraController.hasFrontCamera
        stageCard.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

        evTargetIsFront = effectiveFront
        syncEvControlForCamera(effectiveFront)
        if (activeEvInfo.supported) {
            evControlBox.animate().cancel()
            evControlBox.alpha = 1f
            evControlBox.visibility = View.VISIBLE
            scheduleEvAutoHide()
        }

        val maxAssX = (stageCard.width - dp(196)).coerceAtLeast(dp(8)).toFloat()
        val maxAssY = (stageCard.height - dp(72)).coerceAtLeast(dp(8)).toFloat()
        focusAssembly.animate().cancel()
        focusAssembly.x = (stageX - dp(32)).coerceIn(dp(8).toFloat(), maxAssX)
        focusAssembly.y = (stageY - dp(32)).coerceIn(dp(8).toFloat(), maxAssY)

        if (effectiveFront) {
            focusZoomBubble.text = "1x"
            focusTagTitle.text = "FRONT ${hardwareProfile.frontSensorMp}MP"
            focusTagSub.text = "AF • FOCUSING"
        } else {
            focusZoomBubble.text = HardwareProfileDiscovery.formatZoomLabel(currentZoom)
            focusTagTitle.text = when {
                currentZoom < 0.92f -> "ULTRA-WIDE"
                currentZoom >= 2.8f -> "TELEPHOTO"
                else -> "WIDE"
            }
            focusTagSub.text = "${hardwareProfile.rearSensorMp}MP • FOCUSING"
        }

        focusAssembly.scaleX = 1.16f
        focusAssembly.scaleY = 1.16f
        focusAssembly.alpha = 1f
        focusAssembly.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(130)
            .withEndAction {
                focusAssembly.animate().alpha(0f).setStartDelay(1300L).setDuration(240).start()
            }
            .start()

        val targetContainer = if (effectiveFront) frontContainer else rearContainer
        val targetPreview = if (effectiveFront) previewFront else previewRear
        val localX = stageX - targetContainer.x
        val localY = stageY - targetContainer.y

        cameraController.focusAt(targetPreview, localX, localY, effectiveFront) { focused ->
            if (isActivityDestroyed.get()) return@focusAt
            val mp = if (effectiveFront) hardwareProfile.frontSensorMp else hardwareProfile.rearSensorMp
            focusTagSub.text = if (focused) "${mp}MP • AF LOCKED" else "${mp}MP • AE/AF SET"
            if (focused) {
                shutterSound.play(MediaActionSound.FOCUS_COMPLETE)
            }
        }
    }

    private fun syncEvControlForCamera(isFront: Boolean) {
        activeEvInfo = cameraController.getExposureInfo(isFront)
        if (!activeEvInfo.supported) {
            evControlBox.visibility = View.GONE
            return
        }
        val span = (activeEvInfo.maxIndex - activeEvInfo.minIndex).coerceAtLeast(1)
        evSeekBar.max = span
        evSeekBar.progress = (activeEvInfo.currentIndex - activeEvInfo.minIndex).coerceIn(0, span)
        updateEvLabel(isFront, activeEvInfo.currentIndex * activeEvInfo.stepEv)
    }

    private fun updateEvLabel(isFront: Boolean, evValue: Float) {
        val camPrefix = if (isFront) "F" else "R"
        val sign = if (evValue >= 0f) "+" else ""
        evValueLabel.text = String.format(Locale.US, "%s EV %s%.1f", camPrefix, sign, evValue)
    }

    private fun scheduleEvAutoHide() {
        mainHandler.removeCallbacks(hideEvRunnable)
        if (!hudOverlayMode.showLevel) {
            mainHandler.postDelayed(hideEvRunnable, 4200L)
        }
    }

    // -------------------------------------------------------------------------
    // Capture & Background Compositing Pipeline
    // -------------------------------------------------------------------------

    private fun triggerPixelShutterSequence(shutterDisc: View) {
        // Allow tapping shutter during countdown to cancel it cleanly
        if (isCountdownActive) {
            cancelCountdown(showFeedback = true)
            return
        }
        if (isCapturingPhoto) return

        shutterDisc.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        shutterDisc.animate().scaleX(0.84f).scaleY(0.84f).setDuration(55).withEndAction {
            shutterDisc.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
        }.start()

        if (captureMode == CaptureMode.FREEZE_BOOTH && !isPrimaryFrozen) {
            toggleFreezePrimary()
            return
        }

        if (timerSeconds <= 0) {
            executeImmediateCapture()
        } else {
            startCountdown(timerSeconds)
        }
    }

    private fun startCountdown(seconds: Int) {
        isCountdownActive = true
        var remaining = seconds
        countdownLabel.visibility = View.VISIBLE
        countdownLabel.text = remaining.toString()

        val runnable = object : Runnable {
            override fun run() {
                if (!isCountdownActive || isActivityDestroyed.get()) return
                remaining -= 1
                if (remaining > 0) {
                    countdownLabel.text = remaining.toString()
                    countdownLabel.scaleX = 1.24f
                    countdownLabel.scaleY = 1.24f
                    countdownLabel.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
                    mainHandler.postDelayed(this, 1000L)
                } else {
                    isCountdownActive = false
                    activeCountdownRunnable = null
                    countdownLabel.visibility = View.GONE
                    executeImmediateCapture()
                }
            }
        }
        activeCountdownRunnable = runnable
        mainHandler.postDelayed(runnable, 1000L)
    }

    private fun cancelCountdown(showFeedback: Boolean) {
        activeCountdownRunnable?.let { mainHandler.removeCallbacks(it) }
        activeCountdownRunnable = null
        if (isCountdownActive) {
            isCountdownActive = false
            countdownLabel.visibility = View.GONE
            if (showFeedback) {
                statusPillBanner.showMessage("Timer cancelled")
            }
        }
    }

    private fun cancelBurstIfActive() {
        activeBurstRunnable?.let { mainHandler.removeCallbacks(it) }
        activeBurstRunnable = null
        if (captureMode == CaptureMode.BURST_4X && isCapturingPhoto) {
            isCapturingPhoto = false
            countdownLabel.visibility = View.GONE
        }
    }

    private fun executeImmediateCapture() {
        isCapturingPhoto = true
        shutterSound.play(MediaActionSound.SHUTTER_CLICK)

        flashOverlay.animate().cancel()
        flashOverlay.alpha = 0.85f
        flashOverlay.animate().alpha(0f).setDuration(170).start()

        val rearBmp = if (isPrimaryFrozen && !frozenPrimaryIsFront && frozenPrimaryBitmap != null) {
            frozenPrimaryBitmap?.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            previewRear.bitmap
        }
        val frontBmp = if (isPrimaryFrozen && frozenPrimaryIsFront && frozenPrimaryBitmap != null) {
            frozenPrimaryBitmap?.copy(Bitmap.Config.ARGB_8888, false)
        } else if (cameraController.hasFrontCamera) {
            previewFront.bitmap
        } else {
            null
        }

        if (captureMode == CaptureMode.BURST_4X) {
            captureBurstQuadToGallery(rearBmp, frontBmp)
            return
        }

        captureDualCompositeToGallery(rearBmp, frontBmp)
        if (isPrimaryFrozen) {
            clearFrozenPrimary()
        }
    }

    private fun captureDualCompositeToGallery(rearBmp: Bitmap?, frontBmp: Bitmap?) {
        if (rearBmp == null && frontBmp == null) {
            isCapturingPhoto = false
            statusPillBanner.showMessage("Camera sensors warming up — try again", 2000L)
            return
        }

        val spec = buildCurrentCaptureSpec()
        val saveTriple = tripleSaveEnabled
        val safeModel = hardwareProfile.deviceModel.replace(Regex("[^A-Za-z0-9]"), "").ifEmpty { "DualSight" }
        val exifMeta = ExifMetadata(
            model = hardwareProfile.deviceModel,
            focalLength35mm = spec.equivalentFocalMm,
            aperture = spec.aperture,
            userComment = spec.caption
        )

        runOnIoSafely(
            onRejected = {
                rearBmp?.recycle()
                frontBmp?.recycle()
                mainHandler.post { isCapturingPhoto = false }
            }
        ) {
            var combined: Bitmap? = null
            try {
                combined = DualPhotoCompositor.composeDualPhoto(rearBmp, frontBmp, spec)
                val ts = System.currentTimeMillis()
                val uri = galleryStore.saveJpeg(
                    bitmap = combined,
                    fileName = "${safeModel}_DualSight_$ts.jpg",
                    quality = 96,
                    exif = exifMeta
                )
                if (saveTriple) {
                    if (rearBmp != null) {
                        galleryStore.saveJpeg(rearBmp, "${safeModel}_Rear_$ts.jpg", 95, exifMeta)
                    }
                    if (frontBmp != null) {
                        galleryStore.saveJpeg(frontBmp, "${safeModel}_Front_$ts.jpg", 95, exifMeta)
                    }
                }
                val previewThumb = GalleryStore.createPreviewThumbnail(combined, maxDimension = 960)
                val outW = combined.width
                val outH = combined.height

                mainHandler.post {
                    if (isActivityDestroyed.get()) {
                        previewThumb.recycle()
                        return@post
                    }
                    if (uri != null) {
                        updateThumbnailAndCounter(uri, previewThumb, increment = true)
                        val msg = if (saveTriple) "3x Saved (Composite + Rear + Front)" else "Saved ${outW}×${outH}"
                        statusPillBanner.showMessage(msg)
                    } else {
                        previewThumb.recycle()
                        statusPillBanner.showMessage("Failed to save photo to Gallery", 2600L, "#88EF4444")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Dual composite capture failed", e)
                mainHandler.post {
                    if (!isActivityDestroyed.get()) {
                        statusPillBanner.showMessage("Capture failed: ${e.localizedMessage ?: "error"}", 2600L, "#88EF4444")
                    }
                }
            } finally {
                combined?.recycle()
                rearBmp?.recycle()
                frontBmp?.recycle()
                mainHandler.post { isCapturingPhoto = false }
            }
        }
    }

    private fun captureBurstQuadToGallery(firstRear: Bitmap?, firstFront: Bitmap?) {
        val rawPairs = mutableListOf<Pair<Bitmap?, Bitmap?>>()
        rawPairs.add(Pair(firstRear, firstFront))

        val capturedRearLook = rearLook
        val capturedFrontLook = frontLook
        val capturedSwap = swapSlots
        val capturedDigitalScale = rearDigitalScale
        val eqMm = (hardwareProfile.baseFocalLengthMm * currentZoom).roundToInt()

        countdownLabel.text = "1 / 4"
        countdownLabel.visibility = View.VISIBLE

        val burstRunner = object : Runnable {
            override fun run() {
                if (isActivityDestroyed.get() || !isCapturingPhoto) {
                    rawPairs.forEach { (r, f) -> r?.recycle(); f?.recycle() }
                    return
                }
                shutterSound.play(MediaActionSound.SHUTTER_CLICK)
                val rSnap = previewRear.bitmap
                val fSnap = if (cameraController.hasFrontCamera) previewFront.bitmap else null
                rawPairs.add(Pair(rSnap, fSnap))

                val count = rawPairs.size
                if (count < 4) {
                    countdownLabel.text = "$count / 4"
                    mainHandler.postDelayed(this, 240L)
                } else {
                    activeBurstRunnable = null
                    countdownLabel.visibility = View.GONE
                    val safeModel = hardwareProfile.deviceModel.replace(Regex("[^A-Za-z0-9]"), "").ifEmpty { "DualSight" }
                    val exifMeta = ExifMetadata(
                        model = hardwareProfile.deviceModel,
                        focalLength35mm = eqMm,
                        aperture = hardwareProfile.baseAperture,
                        userComment = "Burst 4x • $customCaption"
                    )

                    runOnIoSafely(
                        onRejected = {
                            rawPairs.forEach { (r, f) -> r?.recycle(); f?.recycle() }
                            mainHandler.post { isCapturingPhoto = false }
                        }
                    ) {
                        val frames = mutableListOf<Bitmap>()
                        var gridBmp: Bitmap? = null
                        try {
                            for ((r, f) in rawPairs) {
                                frames.add(
                                    DualPhotoCompositor.composeBurstFrame(
                                        rearBmp = r,
                                        frontBmp = f,
                                        rearLook = capturedRearLook,
                                        frontLook = capturedFrontLook,
                                        swapSlots = capturedSwap,
                                        rearDigitalScale = capturedDigitalScale
                                    )
                                )
                            }
                            gridBmp = DualPhotoCompositor.composeBurstGrid(frames)
                            val ts = System.currentTimeMillis()
                            val uri = galleryStore.saveJpeg(gridBmp, "${safeModel}_Burst4x_$ts.jpg", 95, exifMeta)
                            val previewThumb = GalleryStore.createPreviewThumbnail(gridBmp, maxDimension = 960)
                            mainHandler.post {
                                if (isActivityDestroyed.get()) {
                                    previewThumb.recycle()
                                    return@post
                                }
                                if (uri != null) {
                                    updateThumbnailAndCounter(uri, previewThumb, increment = true)
                                    statusPillBanner.showMessage("Burst 4x Grid Saved")
                                } else {
                                    previewThumb.recycle()
                                    statusPillBanner.showMessage("Failed to save Burst 4x", 2600L, "#88EF4444")
                                }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Burst 4x compositing failed", e)
                            mainHandler.post {
                                if (!isActivityDestroyed.get()) {
                                    statusPillBanner.showMessage("Burst capture failed", 2600L, "#88EF4444")
                                }
                            }
                        } finally {
                            gridBmp?.recycle()
                            frames.forEach { it.recycle() }
                            rawPairs.forEach { (r, f) -> r?.recycle(); f?.recycle() }
                            mainHandler.post { isCapturingPhoto = false }
                        }
                    }
                }
            }
        }
        activeBurstRunnable = burstRunner
        mainHandler.postDelayed(burstRunner, 240L)
    }

    private fun buildCurrentCaptureSpec(): CaptureSpec {
        val displayW = resources.displayMetrics.widthPixels.coerceAtLeast(1080)
        val stageW = stageCard.width.takeIf { it > 0 } ?: displayW
        val stageH = stageCard.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val targetShortEdge = max(displayW, hardwareProfile.bestRear16x9.height).coerceIn(1080, 2160)
        val scaleFactor = max(1.0f, targetShortEdge.toFloat() / stageW.toFloat()).coerceAtMost(2.5f)
        val outW = (stageW * scaleFactor).roundToInt()
        val outH = (stageH * scaleFactor).roundToInt()

        val primaryContainer = if (swapSlots) frontContainer else rearContainer
        val secondaryContainer = if (swapSlots) rearContainer else frontContainer

        val primaryRect = RectF(
            primaryContainer.x,
            primaryContainer.y,
            primaryContainer.x + primaryContainer.width,
            primaryContainer.y + primaryContainer.height
        )
        val secondaryRect = RectF(
            secondaryContainer.x,
            secondaryContainer.y,
            secondaryContainer.x + secondaryContainer.width,
            secondaryContainer.y + secondaryContainer.height
        )

        val dateStr = SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.US).format(Date())
        val eqMm = (hardwareProfile.baseFocalLengthMm * currentZoom).roundToInt()
        val apStr = String.format(Locale.US, "f/%.1f", hardwareProfile.baseAperture)

        return CaptureSpec(
            layoutMode = layoutMode,
            stageWidth = stageW,
            stageHeight = stageH,
            outputWidth = outW,
            outputHeight = outH,
            primaryRect = primaryRect,
            secondaryRect = secondaryRect,
            swapSlots = swapSlots,
            rearLook = rearLook,
            frontLook = frontLook,
            rearDigitalScale = rearDigitalScale,
            pipCornerRadiusPx = dp(22).toFloat(),
            polaroidCornerRadiusPx = dp(10).toFloat(),
            polaroidBorderStrokePx = dp(2).toFloat(),
            polaroidFooterHeightPx = dp(56).toFloat(),
            exifLine = "${hardwareProfile.deviceModel} • ${eqMm}mm $apStr • $dateStr",
            caption = customCaption,
            equivalentFocalMm = eqMm,
            aperture = hardwareProfile.baseAperture
        )
    }

    private fun updateThumbnailAndCounter(uri: Uri, previewThumb: Bitmap, increment: Boolean) {
        lastSavedUri = uri
        lastPreviewBitmap = previewThumb
        if (increment) {
            captureCount += 1
        }
        photoCountBadge.text = captureCount.toString()
        photoCountBadge.visibility = View.VISIBLE
        thumbView.setImageBitmap(previewThumb)
        thumbView.scaleX = 0.25f
        thumbView.scaleY = 0.25f
        thumbView.animate().scaleX(1f).scaleY(1f).setDuration(200).start()
    }

    // -------------------------------------------------------------------------
    // Gallery State, Share, Open, Delete
    // -------------------------------------------------------------------------

    private fun refreshGalleryState() {
        if (isCapturingPhoto || isActivityDestroyed.get()) return
        runOnIoSafely {
            val snapshot = galleryStore.queryGallerySnapshot()
            mainHandler.post {
                if (isCapturingPhoto || isActivityDestroyed.get()) return@post
                lastSavedUri = snapshot.latestUri
                captureCount = snapshot.count
                if (snapshot.latestUri == null) {
                    lastPreviewBitmap = null
                    thumbView.setImageDrawable(null)
                    photoCountBadge.visibility = View.GONE
                    quickReviewDrawer.visibility = View.GONE
                } else {
                    if (snapshot.thumbnail != null) {
                        lastPreviewBitmap = snapshot.thumbnail
                        thumbView.setImageBitmap(snapshot.thumbnail)
                    }
                    photoCountBadge.text = snapshot.count.toString()
                    photoCountBadge.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun shareLatestPhoto() {
        val uri = lastSavedUri
        if (uri == null) {
            statusPillBanner.showMessage("Capture a photo first to share")
            return
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, customCaption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(Intent.createChooser(shareIntent, "Share Dual Sight Photo")) }
    }

    private fun openLatestInGallery() {
        val uri = lastSavedUri ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "image/jpeg")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(intent) }
    }

    private fun confirmDeleteLatestPhoto() {
        val uri = lastSavedUri ?: return
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Delete Photo?")
            .setMessage("Remove this Dual Sight photo from your gallery?")
            .setPositiveButton("Delete") { _, _ ->
                runOnIoSafely {
                    val deleted = galleryStore.deleteMedia(uri)
                    mainHandler.post {
                        if (isActivityDestroyed.get()) return@post
                        if (deleted) {
                            quickReviewDrawer.visibility = View.GONE
                            statusPillBanner.showMessage("Photo deleted")
                            refreshGalleryState()
                        } else {
                            statusPillBanner.showMessage("Could not delete photo", 2400L, "#88EF4444")
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // -------------------------------------------------------------------------
    // Freeze Booth, Caption, Filters, Flash & HUD State
    // -------------------------------------------------------------------------

    private fun toggleFreezePrimary() {
        if (!isPrimaryFrozen) {
            val targetIsFront = swapSlots && cameraController.hasFrontCamera
            val sourcePreview = if (targetIsFront) previewFront else previewRear
            val targetOverlay = if (targetIsFront) frozenFrontOverlay else frozenRearOverlay
            val bmp = sourcePreview.bitmap
            if (bmp != null) {
                frozenPrimaryBitmap?.recycle()
                frozenPrimaryBitmap = bmp
                frozenPrimaryIsFront = targetIsFront
                targetOverlay.setImageBitmap(bmp)
                targetOverlay.visibility = View.VISIBLE
                isPrimaryFrozen = true
                btnFreezePrimary.text = "Frame Held ✓"
                btnFreezePrimary.background = DrawableFactory.ripplePill(this, "#FACC15", 17)
                btnFreezePrimary.setTextColor(Color.BLACK)
                statusPillBanner.showMessage("Main frame held — reposition & tap shutter", 2200L)
            }
        } else {
            clearFrozenPrimary()
            statusPillBanner.showMessage("Freeze released")
        }
    }

    private fun clearFrozenPrimary() {
        isPrimaryFrozen = false
        frozenRearOverlay.visibility = View.GONE
        frozenFrontOverlay.visibility = View.GONE
        frozenRearOverlay.setImageDrawable(null)
        frozenFrontOverlay.setImageDrawable(null)
        frozenPrimaryBitmap?.recycle()
        frozenPrimaryBitmap = null
        btnFreezePrimary.text = "Freeze Main"
        btnFreezePrimary.background = DrawableFactory.ripplePill(this, "#CC1E293B", 17, "#38FFFFFF", 1)
        btnFreezePrimary.setTextColor(Color.WHITE)
    }

    private fun promptCustomCaptionDialog() {
        val input = EditText(this).apply {
            setText(customCaption)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            hint = "Enter Polaroid caption or location..."
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Polaroid Story Caption")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val entered = input.text?.toString()?.trim()
                if (!entered.isNullOrEmpty()) {
                    customCaption = entered
                    settings.customCaption = entered
                    polaroidCaptionText.text = customCaption
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun applyLiveLookFilter() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            rearContainer.setRenderEffect(
                if (rearLook == ColorLook.NATURAL) null
                else RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(rearLook.toColorMatrix()))
            )
            frontContainer.setRenderEffect(
                if (frontLook == ColorLook.NATURAL) null
                else RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(frontLook.toColorMatrix()))
            )
        } else if (rearLook != ColorLook.NATURAL || frontLook != ColorLook.NATURAL) {
            statusPillBanner.showMessage("Filter applies on capture (Android 12+ required for live preview)", 2600L)
        }

        if (rearLook != ColorLook.NATURAL || frontLook != ColorLook.NATURAL) {
            splitGradeBadge.text = "R: ${rearLook.label} • F: ${frontLook.label}"
            splitGradeBadge.visibility = View.VISIBLE
        } else {
            splitGradeBadge.visibility = View.GONE
        }
    }

    private fun applyFlashAndRingState(showBanner: Boolean) {
        cameraController.setTorch(flashRingMode.usesRearTorch)
        ringLightBorderView.visibility = if (flashRingMode.usesSelfieRing) View.VISIBLE else View.GONE
        setScreenBrightnessOverride(flashRingMode.usesSelfieRing)

        val active = flashRingMode != FlashRingMode.OFF
        val iconRes = when (flashRingMode) {
            FlashRingMode.SELFIE_RING -> R.drawable.ic_ring_light
            else -> R.drawable.ic_flash
        }
        val tint = if (active) Color.BLACK else Color.WHITE
        btnFlashIcon.setImageDrawable(DrawableFactory.tintedIcon(this, iconRes, tint))
        btnFlashChip.background = if (active) {
            DrawableFactory.rippleCircle(this, "#F59E0B")
        } else {
            DrawableFactory.rippleCircle(this, "#252B3C", "#2BFFFFFF", 1)
        }
        if (showBanner) {
            statusPillBanner.showMessage(flashRingMode.statusLabel)
        }
    }

    private fun setScreenBrightnessOverride(maxBrightness: Boolean) {
        val lp = window.attributes
        lp.screenBrightness = if (maxBrightness) 1.0f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }

    private fun applyHudOverlayState() {
        gridOverlayView.visibility = if (hudOverlayMode.showGrid) View.VISIBLE else View.GONE
        spiritLevelView.visibility = if (hudOverlayMode.showLevel) View.VISIBLE else View.GONE
        histogramView.visibility = if (hudOverlayMode.showHistogram) View.VISIBLE else View.GONE
        if (hudOverlayMode.showLevel && activeEvInfo.supported) {
            mainHandler.removeCallbacks(hideEvRunnable)
            evControlBox.alpha = 1f
            evControlBox.visibility = View.VISIBLE
        } else if (!hudOverlayMode.showLevel) {
            evControlBox.visibility = View.GONE
        }
    }

    // -------------------------------------------------------------------------
    // Layout, Orientation & Dynamic Popover Positioning
    // -------------------------------------------------------------------------

    private enum class PopoverType { VIEW, LOOK, QUICK_SETTINGS }

    private fun toggleTopPopover(type: PopoverType) {
        val targetMenu = when (type) {
            PopoverType.VIEW -> viewDropdownMenu
            PopoverType.LOOK -> lookDropdownMenu
            PopoverType.QUICK_SETTINGS -> quickSettingsMenu
        }
        if (dropdownOverlayContainer.visibility == View.VISIBLE && targetMenu.visibility == View.VISIBLE) {
            dropdownOverlayContainer.visibility = View.GONE
            return
        }

        viewDropdownMenu.visibility = if (type == PopoverType.VIEW) View.VISIBLE else View.GONE
        lookDropdownMenu.visibility = if (type == PopoverType.LOOK) View.VISIBLE else View.GONE
        quickSettingsMenu.visibility = if (type == PopoverType.QUICK_SETTINGS) View.VISIBLE else View.GONE

        // Dynamically anchor Look dropdown right underneath btnLookDropdown
        if (type == PopoverType.LOOK) {
            val anchorX = btnLookDropdown.left.coerceIn(dp(8), max(dp(8), stageCard.width - dp(196)))
            (lookDropdownMenu.layoutParams as? FrameLayout.LayoutParams)?.leftMargin = anchorX
            lookDropdownMenu.requestLayout()
        } else if (type == PopoverType.VIEW) {
            val anchorX = btnViewDropdown.left.coerceIn(dp(8), max(dp(8), stageCard.width - dp(186)))
            (viewDropdownMenu.layoutParams as? FrameLayout.LayoutParams)?.leftMargin = anchorX
            viewDropdownMenu.requestLayout()
        }

        if (type == PopoverType.QUICK_SETTINGS) {
            updateQuickSettingsRowsUI()
        }

        dropdownOverlayContainer.visibility = View.VISIBLE
    }

    private fun updateQuickSettingsRowsUI() {
        rowQuickTripleSave.text = if (tripleSaveEnabled) "✓  3x Save (Comp + R + F)" else "    3x Save (Comp + R + F)"
        rowQuickTripleSave.background = if (tripleSaveEnabled) {
            DrawableFactory.pill(this, "#2B2F42", 12, "#66FACC15", 1)
        } else {
            DrawableFactory.ripplePill(this, "#1E2230", 12)
        }

        rowQuickMaxRes.text = if (proMaxResMode) "✓  Aspect: 4:3 Max Sensor" else "    Aspect: 16:9 Widescreen"
        rowQuickMaxRes.background = if (proMaxResMode) {
            DrawableFactory.pill(this, "#1D3244", 12, "#6638BDF8", 1)
        } else {
            DrawableFactory.ripplePill(this, "#1E2230", 12)
        }

        rowQuickHudMode.text = "    Pro HUD: ${hudOverlayMode.label}"
        rowQuickHudMode.background = if (hudOverlayMode != HudOverlayMode.OFF) {
            DrawableFactory.pill(this, "#19352D", 12, "#6634D399", 1)
        } else {
            DrawableFactory.ripplePill(this, "#1E2230", 12)
        }

        rowQuickResetPip.text = "    Reset PiP Size & Position"
        rowQuickResetPip.background = DrawableFactory.ripplePill(this, "#1E2230", 12)
        rowQuickResetPip.visibility = if (layoutMode.isFloating) View.VISIBLE else View.GONE

        val anyProActive = tripleSaveEnabled || proMaxResMode || hudOverlayMode != HudOverlayMode.OFF
        btnQuickSettings.background = if (anyProActive) {
            DrawableFactory.rippleCircle(this, "#34D399")
        } else {
            DrawableFactory.rippleCircle(this, "#252B3C", "#2BFFFFFF", 1)
        }
        btnQuickSettingsIcon.setImageDrawable(
            DrawableFactory.tintedIcon(this, R.drawable.ic_tune, if (anyProActive) Color.BLACK else Color.WHITE)
        )
    }

    private fun updateTimerChipUI() {
        if (timerSeconds == 0) {
            btnTimerIcon.visibility = View.VISIBLE
            btnTimerText.visibility = View.GONE
            btnTimerChip.background = DrawableFactory.rippleCircle(this, "#252B3C", "#2BFFFFFF", 1)
        } else {
            btnTimerIcon.visibility = View.GONE
            btnTimerText.visibility = View.VISIBLE
            btnTimerText.text = "${timerSeconds}s"
            btnTimerChip.background = DrawableFactory.rippleCircle(this, "#3B82F6")
        }
    }

    private fun updateLookButtonLabel() {
        btnLookDropdown.text = if (rearLook == frontLook) {
            "Look: ${rearLook.label} ▾"
        } else {
            "Look: Split ▾"
        }
    }

    private fun updatePopoverSelectionStyles() {
        viewMenuRows.forEach { (mode, tv) ->
            if (mode == layoutMode) {
                tv.background = DrawableFactory.pill(this, "#343B52", 12)
                tv.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            } else {
                tv.background = null
                tv.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            }
        }

        val activeLook = when (lookTarget) {
            LookTarget.FRONT_ONLY -> frontLook
            else -> rearLook
        }
        lookMenuRows.forEach { (look, tv) ->
            if (look == activeLook) {
                tv.background = DrawableFactory.pill(this, "#343B52", 12)
                tv.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            } else {
                tv.background = null
                tv.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            }
        }
    }

    private fun updateModeStripUI() {
        modeTabs.forEach { (mode, tab) ->
            if (mode == captureMode) {
                tab.setTextColor(Color.parseColor("#FACC15"))
                tab.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                tab.background = DrawableFactory.pill(this, "#26FACC15", 16)
            } else {
                tab.setTextColor(Color.parseColor("#94A3B8"))
                tab.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                tab.background = null
            }
        }
    }

    private fun updateCreativeActionVisibility() {
        val showBar = (captureMode == CaptureMode.FREEZE_BOOTH || layoutMode == LayoutMode.POLAROID_DUO || isPrimaryFrozen)
        creativeActionRow.visibility = if (showBar) View.VISIBLE else View.GONE
    }

    private fun updateLensRoleCardsUI() {
        val opticalKey = HardwareProfileDiscovery.resolveLensForZoom(hardwareProfile.lenses, currentZoom)?.key
        for ((roleKey, card) in lensRoleCards) {
            val active = (roleKey == selectedLensKey) || (selectedLensKey == "AUTO" && roleKey == opticalKey)
            val topTv = lensRoleTopTexts[roleKey]
            val subTv = lensRoleSubTexts[roleKey]
            if (active) {
                card.background = DrawableFactory.pill(this, "#2D2A1E", 16, "#88FACC15", 1)
                topTv?.setTextColor(Color.parseColor("#FACC15"))
                subTv?.setTextColor(Color.parseColor("#FDE047"))
            } else {
                card.background = DrawableFactory.pill(this, "#161A25", 16, "#22FFFFFF", 1)
                topTv?.setTextColor(Color.WHITE)
                subTv?.setTextColor(Color.parseColor("#94A3B8"))
            }
        }
    }

    private fun updateZoomButtonsUI() {
        for ((zVal, btn) in deckZoomButtons) {
            val selected = abs(currentZoom - zVal) < 0.12f
            if (selected) {
                btn.setTextColor(Color.BLACK)
                btn.background = DrawableFactory.circle(this, "#FACC15")
            } else {
                btn.setTextColor(Color.WHITE)
                btn.background = null
            }
        }
    }

    private fun updateLiveResolutionBadge() {
        val rRes = cameraController.rearResolution
        val fRes = cameraController.frontResolution
        val rText = if (rRes != null) "R:${rRes.width}×${rRes.height}" else "R:${hardwareProfile.rearSensorMp}MP"
        val fText = if (fRes != null) "F:${fRes.width}×${fRes.height}" else if (cameraController.hasFrontCamera) "F:${hardwareProfile.frontSensorMp}MP" else "F:OFF"
        val prefix = if (proMaxResMode) "4:3 • " else ""
        resolutionTelemetryBadge.text = "$prefix$rText • $fText"
    }

    private fun formatPolaroidExifLine(zoom: Float): String {
        val eqMm = (hardwareProfile.baseFocalLengthMm * zoom).roundToInt()
        val apStr = String.format(Locale.US, "f/%.1f", hardwareProfile.baseAperture)
        return "${hardwareProfile.deviceModel} • ${eqMm}mm $apStr • DUAL SIGHT"
    }

    private fun applyRootPadding(isLandscape: Boolean) {
        val padH = dp(8)
        val padV = dp(6)
        rootLayout.setPadding(
            systemInsets.left + padH,
            systemInsets.top + padV,
            systemInsets.right + padH,
            systemInsets.bottom + if (isLandscape) padV else dp(8)
        )
    }

    private fun detachFromParent(v: View) {
        (v.parent as? ViewGroup)?.removeView(v)
    }

    private fun updateOrientationLayout(screenOrientation: Int) {
        rootLayout.removeAllViews()
        bottomDeck.removeAllViews()
        shutterRowContainer.removeAllViews()
        detachFromParent(topHud)
        detachFromParent(stageCard)
        detachFromParent(zoomCapsuleLayout)
        detachFromParent(lensScroll)
        detachFromParent(lensCardsRowLayout)
        detachFromParent(modeStripRow)
        detachFromParent(leftControlsGroup)
        detachFromParent(shutterOuterRing)
        detachFromParent(btnSwapCams)
        detachFromParent(shutterRowContainer)
        detachFromParent(bottomDeck)
        hasCustomPipPos = false

        val isLandscape = (screenOrientation == Configuration.ORIENTATION_LANDSCAPE)
        applyRootPadding(isLandscape)

        leftControlsGroup.orientation = if (isLandscape) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        leftControlsGroup.getChildAt(1)?.layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply {
            if (isLandscape) topMargin = dp(8) else leftMargin = dp(10)
        }

        if (isLandscape) {
            rootLayout.orientation = LinearLayout.HORIZONTAL

            val leftViewfinderColumn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
            }
            leftViewfinderColumn.addView(
                topHud,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
            )
            leftViewfinderColumn.addView(stageCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            leftViewfinderColumn.addView(
                modeStripRow,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6)
                }
            )

            bottomDeck.orientation = LinearLayout.HORIZONTAL
            bottomDeck.gravity = Gravity.CENTER_VERTICAL
            bottomDeck.setPadding(dp(8), 0, 0, 0)

            lensCardsRowLayout.orientation = LinearLayout.VERTICAL
            bottomDeck.addView(
                lensCardsRowLayout,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    rightMargin = dp(6)
                }
            )

            zoomCapsuleLayout.orientation = LinearLayout.VERTICAL
            bottomDeck.addView(
                zoomCapsuleLayout,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    rightMargin = dp(6)
                }
            )

            shutterRowContainer.setPadding(0, 0, 0, 0)
            shutterRowContainer.addView(leftControlsGroup, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
            shutterRowContainer.addView(shutterOuterRing, FrameLayout.LayoutParams(dp(74), dp(74), Gravity.CENTER))
            shutterRowContainer.addView(btnSwapCams, FrameLayout.LayoutParams(dp(82), dp(42), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
            bottomDeck.addView(shutterRowContainer, LinearLayout.LayoutParams(dp(86), LinearLayout.LayoutParams.MATCH_PARENT))

            rootLayout.addView(leftViewfinderColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            rootLayout.addView(bottomDeck, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
        } else {
            rootLayout.orientation = LinearLayout.VERTICAL

            rootLayout.addView(
                topHud,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
            )
            rootLayout.addView(stageCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

            bottomDeck.orientation = LinearLayout.VERTICAL
            bottomDeck.gravity = Gravity.CENTER_HORIZONTAL
            bottomDeck.setPadding(dp(8), dp(8), dp(8), dp(4))

            zoomCapsuleLayout.orientation = LinearLayout.HORIZONTAL
            bottomDeck.addView(
                zoomCapsuleLayout,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
            )

            lensCardsRowLayout.orientation = LinearLayout.HORIZONTAL
            lensScroll.addView(lensCardsRowLayout)
            bottomDeck.addView(
                lensScroll,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
            )

            bottomDeck.addView(
                modeStripRow,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
            )

            shutterRowContainer.setPadding(dp(10), dp(2), dp(10), dp(2))
            shutterRowContainer.addView(leftControlsGroup, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL))
            shutterRowContainer.addView(shutterOuterRing, FrameLayout.LayoutParams(dp(74), dp(74), Gravity.CENTER))
            shutterRowContainer.addView(btnSwapCams, FrameLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(46), Gravity.END or Gravity.CENTER_VERTICAL))
            bottomDeck.addView(shutterRowContainer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            rootLayout.addView(bottomDeck, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        rebuildDynamicZoomAndLensUI()
        stageCard.post { applyFrontCameraLayout() }
    }

    private fun rebuildDynamicZoomAndLensUI() {
        zoomCapsuleLayout.removeAllViews()
        deckZoomButtons.clear()

        val isLandscape = (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        for (zVal in hardwareProfile.zoomStops) {
            val btn = TextView(this).apply {
                text = HardwareProfileDiscovery.formatZoomLabel(zVal)
                gravity = Gravity.CENTER
                textSize = 11.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    setZoomSmooth(zVal, showHud = true)
                }
            }
            deckZoomButtons[zVal] = btn
            if (isLandscape) {
                zoomCapsuleLayout.addView(btn, LinearLayout.LayoutParams(dp(42), dp(32)).apply {
                    topMargin = dp(2)
                    bottomMargin = dp(2)
                })
            } else {
                zoomCapsuleLayout.addView(btn, LinearLayout.LayoutParams(dp(44), dp(36)).apply {
                    leftMargin = dp(2)
                    rightMargin = dp(2)
                })
            }
        }
        updateZoomButtonsUI()

        lensCardsRowLayout.removeAllViews()
        lensRoleCards.clear()
        lensRoleTopTexts.clear()
        lensRoleSubTexts.clear()

        val cards = mutableListOf(
            DiscoveredLens(
                key = "AUTO",
                ratioLabel = "Auto",
                subLabel = "${max(1, hardwareProfile.lenses.size)}-Lens",
                targetZoom = 1.0f
            )
        )
        cards.addAll(hardwareProfile.lenses)

        for (lens in cards) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    selectLensCard(lens)
                }
            }
            val topTv = TextView(this).apply {
                text = lens.ratioLabel
                textSize = 11.5f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            }
            val subTv = TextView(this).apply {
                text = lens.subLabel
                textSize = 9.5f
                gravity = Gravity.CENTER
            }
            card.addView(topTv)
            card.addView(subTv)
            lensRoleCards[lens.key] = card
            lensRoleTopTexts[lens.key] = topTv
            lensRoleSubTexts[lens.key] = subTv

            lensCardsRowLayout.addView(
                card,
                LinearLayout.LayoutParams(dp(68), dp(42)).apply {
                    leftMargin = dp(3)
                    rightMargin = dp(3)
                    topMargin = dp(2)
                    bottomMargin = dp(2)
                }
            )
        }
        updateLensRoleCardsUI()
    }

    private fun applyStageCardBackground(isPolaroid: Boolean) {
        val fill = if (isPolaroid) "#F8FAFC" else "#000000"
        val stroke = if (isPolaroid) "#330F172A" else "#29FFFFFF"
        stageCard.background = DrawableFactory.pill(this, fill, 24, stroke, 1)
    }

    private fun applyFrontCameraLayout() {
        val w = stageCard.width.takeIf { it > 0 } ?: (resources.displayMetrics.widthPixels - dp(16))
        val h = stageCard.height.takeIf { it > 0 } ?: (resources.displayMetrics.heightPixels - dp(220))

        val primaryContainer = if (swapSlots) frontContainer else rearContainer
        val secondaryContainer = if (swapSlots) rearContainer else frontContainer

        primaryContainer.elevation = 0f
        secondaryContainer.elevation = dp(4).toFloat()

        val isPolaroid = (layoutMode == LayoutMode.POLAROID_DUO)
        applyStageCardBackground(isPolaroid)
        polaroidFooterBar.visibility = if (isPolaroid) View.VISIBLE else View.GONE
        updateCreativeActionVisibility()

        when (layoutMode) {
            LayoutMode.PIP_CARD, LayoutMode.CIRCLE_BUBBLE -> {
                primaryContainer.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.TOP or Gravity.START)
                primaryContainer.clipToOutline = false
                primaryContainer.background = null
                primaryContainer.x = 0f
                primaryContainer.y = 0f

                val isCircle = (layoutMode == LayoutMode.CIRCLE_BUBBLE)
                val baseW = (min(w, h) * (if (isCircle) 0.33f else 0.34f) * pipScale).roundToInt()
                    .coerceIn(dp(84), (w * 0.65f).roundToInt())
                val baseH = if (isCircle) baseW else (baseW * 1.28f).roundToInt()
                    .coerceAtMost((h * 0.65f).roundToInt())

                secondaryContainer.layoutParams = FrameLayout.LayoutParams(baseW, baseH, Gravity.TOP or Gravity.START)
                secondaryContainer.background = DrawableFactory.pill(
                    this, "#000000", if (isCircle) 999 else 22, "#FFFFFFFF", 2
                )
                secondaryContainer.clipToOutline = true
                secondaryContainer.outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        if (isCircle) {
                            outline.setOval(0, 0, view.width, view.height)
                        } else {
                            outline.setRoundRect(0, 0, view.width, view.height, dp(22).toFloat())
                        }
                    }
                }

                val maxX = (w - baseW - dp(10)).coerceAtLeast(dp(10)).toFloat()
                val maxY = (h - baseH - dp(10)).coerceAtLeast(dp(42)).toFloat()
                if (hasCustomPipPos) {
                    secondaryContainer.x = pipDragX.coerceIn(dp(10).toFloat(), maxX)
                    secondaryContainer.y = pipDragY.coerceIn(dp(42).toFloat(), maxY)
                } else {
                    secondaryContainer.x = (w - baseW - dp(14)).coerceAtLeast(dp(10)).toFloat()
                    secondaryContainer.y = (h - baseH - dp(14)).coerceAtLeast(dp(42)).toFloat()
                }
            }

            LayoutMode.SPLIT_70_30 -> {
                val splitH = (h * 0.68f).roundToInt()
                setSplitContainers(primaryContainer, secondaryContainer, w, splitH, 0f, 0f, w, h - splitH, 0f, splitH.toFloat())
            }

            LayoutMode.SPLIT_50_50 -> {
                val halfH = h / 2
                setSplitContainers(primaryContainer, secondaryContainer, w, halfH, 0f, 0f, w, h - halfH, 0f, halfH.toFloat())
            }

            LayoutMode.LEFT_RIGHT -> {
                val halfW = w / 2
                setSplitContainers(primaryContainer, secondaryContainer, halfW, h, 0f, 0f, w - halfW, h, halfW.toFloat(), 0f)
            }

            LayoutMode.POLAROID_DUO -> {
                val pad = dp(12)
                val footerH = dp(56)
                val availH = (h - footerH - pad * 3).coerceAtLeast(dp(120))
                val slotH = availH / 2
                val slotW = (w - pad * 2).coerceAtLeast(dp(100))

                primaryContainer.layoutParams = FrameLayout.LayoutParams(slotW, slotH, Gravity.TOP or Gravity.START)
                secondaryContainer.layoutParams = FrameLayout.LayoutParams(slotW, slotH, Gravity.TOP or Gravity.START)
                primaryContainer.background = null
                secondaryContainer.background = null
                primaryContainer.clipToOutline = true
                secondaryContainer.clipToOutline = true
                val roundedOutline = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, dp(10).toFloat())
                    }
                }
                primaryContainer.outlineProvider = roundedOutline
                secondaryContainer.outlineProvider = roundedOutline
                primaryContainer.x = pad.toFloat()
                primaryContainer.y = pad.toFloat()
                secondaryContainer.x = pad.toFloat()
                secondaryContainer.y = (pad * 2 + slotH).toFloat()
            }
        }
    }

    private fun setSplitContainers(
        primary: FrameLayout,
        secondary: FrameLayout,
        pw: Int,
        ph: Int,
        px: Float,
        py: Float,
        sw: Int,
        sh: Int,
        sx: Float,
        sy: Float
    ) {
        primary.layoutParams = FrameLayout.LayoutParams(pw, ph, Gravity.TOP or Gravity.START)
        secondary.layoutParams = FrameLayout.LayoutParams(sw, sh, Gravity.TOP or Gravity.START)
        primary.clipToOutline = false
        secondary.clipToOutline = false
        primary.background = null
        secondary.background = null
        primary.x = px
        primary.y = py
        secondary.x = sx
        secondary.y = sy
    }

    // -------------------------------------------------------------------------
    // Utilities
    // -------------------------------------------------------------------------

    /**
     * Reads back a tiny 96x96 bitmap directly from the underlying TextureView when
     * available (~36 KB vs ~10 MB), avoiding UI-thread GPU readback stalls.
     */
    private fun captureSmallPreviewSample(previewView: PreviewView): Bitmap? {
        for (i in 0 until previewView.childCount) {
            val child = previewView.getChildAt(i)
            if (child is TextureView && child.isAvailable) {
                return try {
                    child.getBitmap(96, 96)
                } catch (_: Exception) {
                    null
                }
            }
        }
        return previewView.bitmap
    }

    private fun runOnIoSafely(onRejected: (() -> Unit)? = null, block: () -> Unit) {
        if (ioExecutor.isShutdown || isActivityDestroyed.get()) {
            onRejected?.invoke()
            return
        }
        try {
            ioExecutor.execute(block)
        } catch (_: Exception) {
            onRejected?.invoke()
        }
    }

    private fun matchParent(): FrameLayout.LayoutParams =
        FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)

    companion object {
        private const val TAG = "DualSightMain"
        private const val HISTOGRAM_INTERVAL_MS = 400L
    }
}
