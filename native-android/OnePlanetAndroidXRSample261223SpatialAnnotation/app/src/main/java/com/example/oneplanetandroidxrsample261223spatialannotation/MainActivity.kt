package com.example.oneplanetandroidxrsample261223spatialannotation

import android.Manifest
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.hardware.camera2.CameraCharacteristics
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn as AndroidXOptIn

import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView

import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope

import androidx.compose.runtime.Composable
import androidx.compose.ui.viewinterop.AndroidView

import androidx.xr.arcore.SpatialAnnotation
import androidx.xr.arcore.SpatialAnnotationId
import androidx.xr.arcore.SpatialAnnotationImageFormat
import androidx.xr.arcore.SpatialAnnotationQuadAlignment
import androidx.xr.arcore.SpatialAnnotationTrackingOptions

import androidx.xr.runtime.Config
import androidx.xr.runtime.ExperimentalSpatialAnnotationsApi
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionCreateSuccess
import androidx.xr.runtime.SpatialAnnotationTrackingMode

import androidx.xr.runtime.math.IntSize2d
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Quaternion
import androidx.xr.runtime.math.Quad
import androidx.xr.runtime.math.Vector2

import androidx.xr.scenecore.scene
import androidx.xr.scenecore.MovableComponent
import androidx.xr.scenecore.PanelEntity

import com.example.oneplanetandroidxrsample261223spatialannotation.ui.theme.OnePlanetAndroidXRSample261223SpatialAnnotationTheme

import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch


@AndroidXOptIn(markerClass = [ExperimentalCamera2Interop::class])
@OptIn(ExperimentalSpatialAnnotationsApi::class)
class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "SA"

        private const val SCENE_UNDERSTANDING_FINE =
            "android.permission.SCENE_UNDERSTANDING_FINE"

        private const val POSE_SMOOTHING_ALPHA = 0.18f
    }

    private lateinit var status: TextView
    private lateinit var previewView: PreviewView

    private val cameraExecutor = Executors.newSingleThreadExecutor()

    private val wantCapture = AtomicBoolean(false)

    private var session: Session? = null
    private var imageAnalysis: ImageAnalysis? = null

    private var timestampSource =
        CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_UNKNOWN

    private var annotationCount = 0

    private val panels =
        mutableMapOf<SpatialAnnotationId, PanelEntity>()

    private val annotationJobs =
        mutableMapOf<SpatialAnnotationId, Job>()

    private val smoothedPanelPoses =
        mutableMapOf<SpatialAnnotationId, Pose>()

    private var permissionRequested = false

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->

            val cameraGranted =
                permissions[Manifest.permission.CAMERA] == true

            val sceneGranted =
                permissions[SCENE_UNDERSTANDING_FINE] == true

            if (cameraGranted && sceneGranted) {
                start()
            } else {
                status.text =
                    getString(R.string.permission_required)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261223SpatialAnnotationTheme {
                SpatialAnnotationContent()
            }
        }
    }

    @Composable
    private fun SpatialAnnotationContent() {
        AndroidView(
            factory = { context ->
                createContentView(context).also { root ->
                    root.post {
                        if (!permissionRequested) {
                            permissionRequested = true

                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.CAMERA,
                                    SCENE_UNDERSTANDING_FINE
                                )
                            )
                        }
                    }
                }
            }
        )
    }

    private fun createContentView(context: Context): View {

        status = TextView(context).apply {
            text = getString(R.string.initializing)
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(12, 12, 12, 12)
        }

        previewView = PreviewView(context).apply {
            implementationMode =
                PreviewView.ImplementationMode.COMPATIBLE

            scaleType =
                PreviewView.ScaleType.FIT_CENTER
        }

        val previewContainer = FrameLayout(context).apply {

            addView(
                previewView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )

            addView(
                CenterTargetOverlay(context),
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        val captureButton = Button(context).apply {
            text = getString(R.string.capture_button)

            setOnClickListener {
                wantCapture.set(true)
                status.text =
                    getString(R.string.waiting_for_camera)
            }
        }

        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL

            addView(
                status,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )

            addView(
                captureButton,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(24, 24, 24, 24)

            addView(
                previewContainer,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            )

            addView(
                controls,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private fun start() {

        lifecycleScope.launch {

            status.text =
                getString(R.string.creating_session)

            val result = try {
                Session.create(
                    context = this@MainActivity,
                    lifecycleOwner = this@MainActivity
                )
            } catch (e: Exception) {
                Log.e(TAG, "Session creation failed", e)

                status.text = getString(
                    R.string.session_failed,
                    e.message ?: e.javaClass.simpleName
                )

                return@launch
            }

            if (result !is SessionCreateSuccess) {
                status.text = getString(
                    R.string.session_failed,
                    result.toString()
                )
                return@launch
            }

            val s = result.session
            session = s

            try {
                val config = Config.Builder()
                    .setSpatialAnnotationTracking(
                        SpatialAnnotationTrackingMode.QUAD
                    )
                    .build()

                s.configure(config)

                val scene = s.scene

                scene.requestFullSpace()

                scene.mainPanelEntity.addComponent(
                    MovableComponent.createSystemMovable(s)
                )

            } catch (e: Exception) {
                Log.e(TAG, "Configuration failed", e)

                status.text = getString(
                    R.string.configuration_failed,
                    e.message ?: e.javaClass.simpleName
                )

                return@launch
            }

            observe(s)
            startCamera()
        }
    }

    private fun startCamera() {

        val providerFuture =
            ProcessCameraProvider.getInstance(this)

        providerFuture.addListener({

            try {
                val cameraProvider = providerFuture.get()

                val preview = Preview.Builder()
                    .build()
                    .also {
                        it.surfaceProvider =
                            previewView.surfaceProvider
                    }

                val analysis = ImageAnalysis.Builder()
                    .setOutputImageFormat(
                        ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888
                    )
                    .setBackpressureStrategy(
                        ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                    )
                    .build()

                imageAnalysis = analysis

                val camera = cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )

                timestampSource =
                    Camera2CameraInfo.from(camera.cameraInfo)
                        .getCameraCharacteristic(
                            CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE
                        )
                        ?: CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_UNKNOWN

                analysis.setAnalyzer(cameraExecutor) { image ->

                    try {
                        if (wantCapture.compareAndSet(true, false)) {
                            annotate(image)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Image analysis failed", e)

                        runOnUiThread {
                            status.text = getString(
                                R.string.camera_failed,
                                e.message ?: e.javaClass.simpleName
                            )
                        }
                    } finally {
                        image.close()
                    }
                }

                status.text =
                    getString(R.string.camera_previewing)

            } catch (e: Exception) {
                Log.e(TAG, "Camera start failed", e)

                status.text = getString(
                    R.string.camera_failed,
                    e.message ?: e.javaClass.simpleName
                )
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun convertRgbaToGrayscale(
        image: ImageProxy
    ): ByteBuffer {

        val plane = image.planes[0]
        val source = plane.buffer.duplicate()

        val width = image.width
        val height = image.height

        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride

        require(pixelStride >= 3) {
            "Unexpected RGBA pixel stride: $pixelStride"
        }

        val output =
            ByteBuffer.allocateDirect(width * height)

        val sourceStart = source.position()

        for (y in 0 until height) {
            for (x in 0 until width) {

                val offset =
                    sourceStart +
                            y * rowStride +
                            x * pixelStride

                val r =
                    source.get(offset).toInt() and 0xFF

                val g =
                    source.get(offset + 1).toInt() and 0xFF

                val b =
                    source.get(offset + 2).toInt() and 0xFF

                val gray = (
                        0.299 * r +
                                0.587 * g +
                                0.114 * b
                        ).toInt().coerceIn(0, 255)

                output.put(gray.toByte())
            }
        }

        output.flip()

        return output
    }

    private fun annotate(image: ImageProxy) {

        val s = session ?: return

        val width = image.width
        val height = image.height

        val grayBuffer =
            convertRgbaToGrayscale(image)

        val rawTimestamp =
            image.imageInfo.timestamp

        val elapsedNow =
            SystemClock.elapsedRealtimeNanos()

        val nanoNow =
            System.nanoTime()

        val timestampNanos =
            if (
                timestampSource ==
                CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME
            ) {
                rawTimestamp + (nanoNow - elapsedNow)
            } else {
                rawTimestamp
            }

        val quad = Quad.fromCorners(
            Vector2(width * 0.35f, height * 0.35f),
            Vector2(width * 0.65f, height * 0.35f),
            Vector2(width * 0.65f, height * 0.65f),
            Vector2(width * 0.35f, height * 0.65f)
        )

        val id = SpatialAnnotationId.fromString(
            "SpatialAnnotation-${++annotationCount}"
        )

        val options =
            SpatialAnnotationTrackingOptions.Builder(
                grayBuffer,
                IntSize2d(width, height),
                timestampNanos,
                SpatialAnnotationQuadAlignment.SURFACE
            )
                .setFormat(
                    SpatialAnnotationImageFormat.GRAYSCALE
                )
                .setRowStride(width)
                .setQuads(mapOf(id to quad))
                .build()

        Log.d(
            TAG,
            "annotation input: " +
                    "id=$id " +
                    "timestamp=$timestampNanos " +
                    "age=${nanoNow - timestampNanos} " +
                    "format=GRAYSCALE " +
                    "size=${width}x$height " +
                    "rotation=${image.imageInfo.rotationDegrees} " +
                    "rowStride=${image.planes[0].rowStride} " +
                    "pixelStride=${image.planes[0].pixelStride} " +
                    "bufferLength=${grayBuffer.remaining()}"
        )

        lifecycleScope.launch {

            try {
                SpatialAnnotation.startTracking(
                    s,
                    options
                )

                status.text = getString(
                    R.string.annotation_started,
                    id.toString()
                )

            } catch (e: Exception) {
                Log.e(
                    TAG,
                    "startTracking failed: $id",
                    e
                )

                status.text = getString(
                    R.string.annotation_failed,
                    e.message ?: e.javaClass.simpleName
                )
            }
        }
    }

    private fun observe(s: Session) {

        lifecycleScope.launch {

            SpatialAnnotation.subscribe(s).collect { annotations ->

                annotations.forEach { annotation ->

                    val id = annotation.id

                    if (annotationJobs[id]?.isActive == true) {
                        return@forEach
                    }

                    annotationJobs[id] = launch {

                        annotation.state.collect { state ->

                            val trackingState =
                                state.trackingState.toString()

                            Log.d(
                                TAG,
                                "annotation=$id state=$state"
                            )

                            status.text = getString(
                                R.string.annotation_status,
                                id.toString(),
                                trackingState
                            )

                            val isTracking =
                                trackingState.contains("TRACKING") &&
                                        !trackingState.contains("PAUSED")

                            if (isTracking) {
                                place(
                                    s,
                                    id,
                                    state.pose
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun place(
        s: Session,
        id: SpatialAnnotationId,
        perceptionPose: Pose
    ) {
        if (panels.containsKey(id)) {
            return
        }

        val scene = s.scene

        val activityPose =
            scene.perceptionSpace.transformPoseTo(
                perceptionPose,
                scene.activitySpace
            )

        val panelPose = activityPose.rotate(
            Quaternion(1f, 0f, 0f, 0f)
        )

        val label = TextView(this).apply {
            text = getString(
                R.string.annotation_label,
                id.toString()
            )

            textSize = 36f

            setTypeface(
                null,
                android.graphics.Typeface.BOLD
            )

            setTextColor(Color.WHITE)

            setBackgroundColor(
                Color.rgb(12, 18, 28)
            )

            gravity = Gravity.CENTER

            setPadding(
                32,
                24,
                32,
                24
            )
        }

        val panel = PanelEntity.create(
            s,
            label,
            IntSize2d(640, 200),
            id.toString(),
            panelPose,
            scene.activitySpace
        )

        panel.setEnabled(true)

        panels[id] = panel

        Log.d(TAG, "Panel fixed: id=$id pose=$panelPose")
    }

    override fun onDestroy() {

        annotationJobs.values.forEach {
            it.cancel()
        }

        annotationJobs.clear()

        smoothedPanelPoses.clear()

        session?.let {
            SpatialAnnotation.stopTrackingAllAnnotations(it)
        }

        imageAnalysis?.clearAnalyzer()

        cameraExecutor.shutdown()

        super.onDestroy()
    }

    private class CenterTargetOverlay(
        context: Context
    ) : View(context) {

        private val paint = Paint(
            Paint.ANTI_ALIAS_FLAG
        ).apply {
            color = Color.RED
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            val left = width * 0.35f
            val top = height * 0.35f
            val right = width * 0.65f
            val bottom = height * 0.65f

            canvas.drawRect(
                left,
                top,
                right,
                bottom,
                paint
            )
        }
    }
}