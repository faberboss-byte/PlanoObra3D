package com.planoobra3d.app

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.OrientationEventListener
import android.view.Surface
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import java.io.IOException
import java.util.UUID

class CaptureActivity : ComponentActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var status: TextView
    private lateinit var countView: TextView
    private lateinit var manualButton: Button
    private lateinit var automaticButton: Button
    private lateinit var permissionButton: Button
    private lateinit var orientationListener: OrientationEventListener
    private lateinit var session: File
    private var provider: ProcessCameraProvider? = null
    private var observedCameraState: androidx.lifecycle.LiveData<androidx.camera.core.CameraState>? = null
    private var preview: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var foreground = false
    private var streaming = false
    private var cameraError = false
    private var automatic = false
    private var saving = false
    private var captureGeneration = 0L
    private var captureTimeout: Runnable? = null
    private var activePending: File? = null
    private var savedCount = 0
    private var closeRequested = false
    private var consecutiveCaptureErrors = 0
    private var captureRotation = Surface.ROTATION_0

    private val handler = Handler(Looper.getMainLooper())
    private val sensorManager by lazy { getSystemService(SENSOR_SERVICE) as SensorManager }
    private var referencePose: FloatArray? = null
    private var latestPose: FloatArray? = null
    private var lastSavedAt = 0L
    private var translationPending = false
    private var translationAvailable = false
    private var quietSince = -1L
    private var angularQuietSince = -1L
    private var angularAnchor: FloatArray? = null
    private fun angularReady(now: Long): Boolean = latestPose == null ||
        (angularQuietSince >= 0L && now - angularQuietSince >= 350L)
    private val translationListener = object : SensorEventListener {
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        override fun onSensorChanged(event: SensorEvent) {
            if (!automatic || !foreground) return
            if (event.values.size < 3 || (0..2).any { !event.values[it].isFinite() }) {
                quietSince = -1L
                return
            }
            val now = SystemClock.elapsedRealtime()
            if (CaptureMotion.linearMotion(event.values)) {
                translationPending = true
                quietSince = -1L
                return
            }
            if (quietSince < 0L) quietSince = now
            if (translationPending && !saving && angularReady(now) && now - quietSince >= 350L &&
                SystemClock.elapsedRealtime() - lastSavedAt >= AUTOMATIC_INTERVAL_MS) takePhoto()
        }
    }
    private val motionListener = object : SensorEventListener {
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.size < 3 || event.values.any { !it.isFinite() }) return
            val quaternion = FloatArray(4)
            SensorManager.getQuaternionFromVector(quaternion, event.values)
            if (quaternion.any { !it.isFinite() }) return
            val now = SystemClock.elapsedRealtime()
            val anchor = angularAnchor
            if (anchor == null || CaptureMotion.poseChanged(anchor, quaternion, 0.9998476952)) {
                angularAnchor = quaternion.clone()
                angularQuietSince = now
            }
            val firstPose = latestPose == null
            latestPose = quaternion
            if (firstPose) updateButtons()
            if (automatic && foreground && !saving && angularReady(now) &&
                (!translationAvailable || (quietSince >= 0L && now - quietSince >= 350L)) &&
                SystemClock.elapsedRealtime() - lastSavedAt >= AUTOMATIC_INTERVAL_MS) {
                val reference = referencePose
                if (reference == null || CaptureMotion.poseChanged(reference, quaternion)) takePhoto()
            }
        }
    }
    private var fallbackArmed = false
    private val nextCapture = Runnable {
        fallbackArmed = false
        if (automatic && foreground && !saving) {
            if (!cameraError && imageCapture != null) {
                takePhoto()
            } else if (++consecutiveCaptureErrors % 3 == 0) {
                recoverCamera()
            }
            if (!saving) armFallback()
        }
    }
    private fun armFallback() {
        if (!fallbackArmed && automatic && foreground && !saving) {
            fallbackArmed = true
            handler.postDelayed(nextCapture, FALLBACK_INTERVAL_MS)
        }
    }

    private val cameraCallbackExecutor by lazy { ContextCompat.getMainExecutor(this) }

    private val requestCamera = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionButton.isEnabled = true
        permissionButton.isVisibleWhen(!granted)
        if (granted) {
            openCamera()
        } else {
            status.setText(R.string.capture_permission_needed)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sessionId = savedInstanceState?.getString(SESSION_ID) ?: UUID.randomUUID().toString()
        session = File(filesDir, "captures/$sessionId")
        savedCount = session.listFiles { file -> file.extension == "jpg" }?.size ?: 0

        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        status = TextView(this).apply {
            accessibilityLiveRegion = TextView.ACCESSIBILITY_LIVE_REGION_POLITE
            setText(R.string.capture_opening)
        }
        countView = TextView(this).apply {
            accessibilityLiveRegion = TextView.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        showCount()
        permissionButton = Button(this).apply {
            setText(R.string.capture_grant_permission)
            isVisibleWhen(false)
            setOnClickListener { askForCamera() }
        }
        manualButton = Button(this).apply {
            setText(R.string.capture_manual)
            setOnClickListener { takePhoto() }
        }
        automaticButton = Button(this).apply {
            setOnClickListener {
                if (automatic) {
                    stopAutomatic()
                } else {
                    automatic = true
                    consecutiveCaptureErrors = 0
                    translationPending = false
                    referencePose = latestPose?.clone()
                    takePhoto()
                    armFallback()
                    updateButtons()
                }
            }
        }
        val closeButton = Button(this).apply {
            setText(R.string.capture_close)
            setOnClickListener {
                requestClose()
            }
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(previewView, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(status)
            addView(countView)
            addView(permissionButton)
            addView(manualButton)
            addView(automaticButton)
            addView(closeButton)
        }
        ViewCompat.setOnApplyWindowInsetsListener(layout) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        setContentView(layout)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = requestClose()
        })
        updateButtons()

        orientationListener = object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                captureRotation = when (orientation) {
                    in 45..134 -> Surface.ROTATION_270
                    in 135..224 -> Surface.ROTATION_180
                    in 225..314 -> Surface.ROTATION_90
                    in 0..44, in 315..359 -> Surface.ROTATION_0
                    else -> return
                }
                imageCapture?.targetRotation = captureRotation
            }
        }

        previewView.previewStreamState.observe(this) { state ->
            streaming = state == PreviewView.StreamState.STREAMING
            if (streaming && !cameraError) {
                status.text = ""
                showCount()
                armFallback()
            } else {
                armFallback()
            }
            updateButtons()
        }

        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            openCamera()
        } else if (savedInstanceState == null) {
            askForCamera()
        } else {
            permissionButton.isVisibleWhen(true)
            status.setText(R.string.capture_permission_needed)
        }
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        orientationListener.enable()
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        sensor?.let { sensorManager.registerListener(motionListener, it, SensorManager.SENSOR_DELAY_UI) }
        translationAvailable = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)?.let {
            sensorManager.registerListener(translationListener, it, SensorManager.SENSOR_DELAY_UI)
        } ?: false
        updateButtons()
    }

    override fun onPause() {
        foreground = false
        orientationListener.disable()
        sensorManager.unregisterListener(motionListener)
        sensorManager.unregisterListener(translationListener)
        latestPose = null
        angularAnchor = null
        angularQuietSince = -1L
        translationAvailable = false
        stopAutomatic()
        super.onPause()
    }

    override fun onDestroy() {
        observedCameraState?.removeObservers(this)
        observedCameraState = null
        captureTimeout?.let { handler.removeCallbacks(it) }
        captureGeneration++
        activePending?.delete()
        activePending = null
        val capture = imageCapture
        val currentPreview = preview
        imageCapture = null
        if (capture != null && currentPreview != null) {
            provider?.unbind(currentPreview, capture)
        }
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(SESSION_ID, session.name)
        super.onSaveInstanceState(outState)
    }

    private fun requestClose() {
        closeRequested = true
        stopAutomatic()
        updateButtons()
        if (!saving) finish()
    }

    private fun askForCamera() {
        permissionButton.isEnabled = false
        requestCamera.launch(Manifest.permission.CAMERA)
    }

    private fun recoverCamera() {
        if (!foreground || saving || isFinishing || isDestroyed || openingCamera) return
        val oldCapture = imageCapture
        val oldPreview = preview
        imageCapture = null
        preview = null
        streaming = false
        cameraError = false
        if (oldCapture != null && oldPreview != null) provider?.unbind(oldPreview, oldCapture)
        updateButtons()
        openCamera()
    }

    private var openingCamera = false
    private fun openCamera() {
        if (openingCamera) return
        openingCamera = true
        status.setText(R.string.capture_opening)
        val pendingProvider = ProcessCameraProvider.getInstance(this)
        pendingProvider.addListener({
            openingCamera = false
            if (isFinishing || isDestroyed) return@addListener
            try {
                val cameraProvider = pendingProvider.get()
                val cameraPreview = Preview.Builder().build()
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setTargetRotation(captureRotation)
                    .build()
                cameraPreview.setSurfaceProvider(previewView.surfaceProvider)
                val camera = cameraProvider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_BACK_CAMERA, cameraPreview, capture
                )
                provider = cameraProvider
                preview = cameraPreview
                imageCapture = capture
                observedCameraState?.removeObservers(this)
                observedCameraState = camera.cameraInfo.cameraState
                observedCameraState?.observe(this) { state ->
                    if (imageCapture !== capture) return@observe
                    cameraError = state.error != null
                    if (cameraError) {
                        armFallback()
                        status.setText(R.string.capture_camera_error)
                    } else if (streaming) {
                        status.text = ""
                        showCount()
                        armFallback()
                    } else {
                        status.setText(R.string.capture_opening)
                    }
                    updateButtons()
                }
            } catch (error: Exception) {
                Log.e(TAG, "Could not open rear camera", error)
                status.setText(R.string.capture_camera_error)
            }
        }, cameraCallbackExecutor)
    }

    private fun takePhoto() {
        val capture = imageCapture
        if (closeRequested || capture == null || !foreground || (!streaming && !automatic) || cameraError || saving) {
            // A transient preview interruption must not cancel the scan.
            // Stream/camera observers rearm when the camera becomes ready.
            return
        }

        val pending = try {
            if (!session.mkdirs() && !session.isDirectory) {
                throw IOException("Could not create capture directory")
            }
            File.createTempFile("photo-", ".pending", session)
        } catch (error: IOException) {
            reportSaveFailure(error)
            return
        }

        activePending = pending
        handler.removeCallbacks(nextCapture)
        fallbackArmed = false
        translationPending = false
        saving = true
        val capturedPose = latestPose?.clone()
        updateButtons()
        val destination = File(session, "${pending.nameWithoutExtension}.jpg")
        val generation = ++captureGeneration
        val timeout = Runnable {
            if (generation == captureGeneration && saving) {
                captureGeneration++
                captureTimeout = null
                activePending = null
                saving = false
                pending.delete()
                if (!isFinishing && !isDestroyed) {
                    if (!automatic || !foreground) {
                        reportSaveFailure(IOException("Camera capture timed out"))
                    } else {
                        consecutiveCaptureErrors++
                        streaming = false
                        imageCapture = null
                        val oldPreview = preview
                        if (oldPreview != null) provider?.unbind(oldPreview, capture)
                        preview = null
                        updateButtons()
                        openCamera()
                        armFallback()
                    }
                }
            }
        }
        captureTimeout = timeout
        handler.postDelayed(timeout, 15_000L)
        try {
        capture.takePicture(
            ImageCapture.OutputFileOptions.Builder(pending).build(),
            cameraCallbackExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    if (generation != captureGeneration) { pending.delete(); return }
                    handler.removeCallbacks(timeout)
                    captureTimeout = null
                    activePending = null
                    if (pending.length() == 0L || !pending.renameTo(destination)) {
                        pending.delete()
                        reportSaveFailure(IOException("Could not finalize JPEG"))
                        return
                    }
                    consecutiveCaptureErrors = 0
                    savedCount++
                    referencePose = capturedPose
                    lastSavedAt = SystemClock.elapsedRealtime()
                    saving = false
                    if (closeRequested) { finish(); return }
                    if (isFinishing || isDestroyed) return
                    showCount()
                    updateButtons()
                    // Sensors can trigger earlier; the timer guarantees progress without sensor events.
                    armFallback()
                }

                override fun onError(exception: ImageCaptureException) {
                    if (generation != captureGeneration) { pending.delete(); return }
                    handler.removeCallbacks(timeout)
                    captureTimeout = null
                    activePending = null
                    pending.delete()
                    if (automatic && foreground && !isFinishing && !isDestroyed &&
                        exception.imageCaptureError != ImageCapture.ERROR_FILE_IO) {
                        Log.w(TAG, "Retrying automatic capture", exception)
                        saving = false
                        lastSavedAt = SystemClock.elapsedRealtime()
                        status.setText(R.string.capture_photo_error)
                        updateButtons()
                        if (++consecutiveCaptureErrors % 3 == 0) recoverCamera()
                        armFallback()
                    } else {
                        reportSaveFailure(exception)
                    }
                }
            }
        )
        } catch (error: RuntimeException) {
            handler.removeCallbacks(timeout)
            captureTimeout = null
            activePending = null
            captureGeneration++
            pending.delete()
            if (automatic && foreground && !isFinishing && !isDestroyed) {
                Log.w(TAG, "Retrying synchronous capture failure", error)
                saving = false
                lastSavedAt = SystemClock.elapsedRealtime()
                status.setText(R.string.capture_photo_error)
                updateButtons()
                if (++consecutiveCaptureErrors % 3 == 0) recoverCamera()
                armFallback()
            } else {
                reportSaveFailure(error)
            }
        }
    }

    private fun showCount() {
        countView.text = resources.getQuantityString(R.plurals.capture_count, savedCount, savedCount)
    }

    private fun reportSaveFailure(error: Exception) {
        Log.e(TAG, "Could not save capture", error)
        saving = false
        stopAutomatic()
        if (closeRequested) { finish(); return }
        if (!isFinishing && !isDestroyed) {
            val message = if (error is ImageCaptureException &&
                error.imageCaptureError != ImageCapture.ERROR_FILE_IO
            ) {
                R.string.capture_photo_error
            } else {
                R.string.capture_save_error
            }
            status.setText(message)
        }
    }

    private fun stopAutomatic() {
        automatic = false
        translationPending = false
        quietSince = -1L
        handler.removeCallbacks(nextCapture)
        fallbackArmed = false
        updateButtons()
    }

    private fun updateButtons() {
        val ready = !closeRequested && foreground && streaming && !cameraError && imageCapture != null
        manualButton.isEnabled = ready && !saving && !automatic
        automaticButton.isEnabled = automatic || (ready && !saving)
        automaticButton.setText(
            if (automatic) R.string.capture_stop_automatic else R.string.capture_start_automatic
        )
    }

    private fun Button.isVisibleWhen(visible: Boolean) {
        visibility = if (visible) View.VISIBLE else View.GONE
    }

    private companion object {
        const val TAG = "PlanoObraCapture"
        const val SESSION_ID = "sessionId"
        const val AUTOMATIC_INTERVAL_MS = 2_000L
        const val FALLBACK_INTERVAL_MS = 5_000L
    }
}
