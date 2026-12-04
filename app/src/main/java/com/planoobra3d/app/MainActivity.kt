package com.planoobra3d.app

import android.Manifest
import android.app.Activity
import android.os.Bundle
import android.content.pm.PackageManager
import android.hardware.camera2.*
import android.media.ImageReader
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import android.widget.*
import java.io.File

class MainActivity : Activity() {
    private var camera: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var preview: TextureView? = null
    private var project: File? = null
    private var status: TextView? = null
    private var capture: Button? = null
    private var generation = 0
    private val root get() = File(filesDir, "projects").apply { mkdirs() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        home()
    }

    private fun layout(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(24, 48, 24, 24)
    }
    private fun button(l: LinearLayout, name: String, action: () -> Unit): Button =
        Button(this).apply { text = name; setOnClickListener { action() }; l.addView(this) }

    private fun home() {
        closeCamera()
        preview = null
        val l = layout()
        l.addView(TextView(this).apply { text = "PlanoObra 3D"; textSize = 32f })
        button(l, "Nuevo escaneo") {
            if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startScan()
            else requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
        }
        button(l, "Mis proyectos") {
            val names = root.listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.name }.orEmpty()
            android.app.AlertDialog.Builder(this).setTitle("Proyectos locales")
                .setItems(names.map { "${it.name} — ${it.listFiles()?.count { f -> f.extension == "jpg" } ?: 0} fotos" }.toTypedArray()) { _, i ->
                    android.app.AlertDialog.Builder(this).setMessage("Fotos guardadas: ${names[i].listFiles()?.size ?: 0}").setPositiveButton("Cerrar", null).show()
                }.setPositiveButton("Cerrar", null).show()
        }
        button(l, "Visualizar modelo 3D (pendiente)") { toast("Reconstrucción aún no disponible") }
        button(l, "Exportar OBJ (pendiente)") { toast("Todavía no hay una malla 3D") }
        setContentView(l)
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startScan()
        else toast("Se necesita permiso de cámara")
    }
    private fun startScan() {
        project = File(root, "Escaneo_${System.currentTimeMillis()}").apply { mkdirs() }
        val l = layout()
        status = TextView(this).apply { text = "Mueve el teléfono lentamente. Captura fotos con solapamiento."; l.addView(this) }
        val t = TextureView(this)
        preview = t
        l.addView(t, LinearLayout.LayoutParams(-1, 0, 1f))
        capture = button(l, "Capturar foto") { takePhoto() }.apply { isEnabled = false }
        button(l, "Finalizar y guardar") { home() }
        t.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) { openCamera(s) }
            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { closeCamera(); return true }
            override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
        }
        setContentView(l)
    }
    @android.annotation.SuppressLint("MissingPermission")
    private fun openCamera(texture: SurfaceTexture) {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        val token = ++generation
        try {
            val manager = getSystemService(CAMERA_SERVICE) as CameraManager
            val id = manager.cameraIdList.first { manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
            val chars = manager.getCameraCharacteristics(id)
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!
            val sizes = map.getOutputSizes(ImageFormat.JPEG)
            val size = sizes.filter { it.width <= 1920 && it.height <= 1920 }.maxByOrNull { it.width * it.height } ?: sizes.minByOrNull { it.width * it.height }!!
            val ps = map.getOutputSizes(SurfaceTexture::class.java).minByOrNull { kotlin.math.abs(it.width - 1280) + kotlin.math.abs(it.height - 720) }!!
            texture.setDefaultBufferSize(ps.width, ps.height)
            val surface = Surface(texture)
            val dest = project ?: return
            val images = ImageReader.newInstance(size.width, size.height, ImageFormat.JPEG, 2)
            reader = images
            images.setOnImageAvailableListener({ source ->
                try {
                    source.acquireNextImage()?.use { img ->
                        val buffer = img.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        File(dest, "foto_${System.nanoTime()}.jpg").writeBytes(bytes)
                        if (token == generation) status?.text = "Fotos guardadas: ${dest.listFiles()?.size ?: 0}"
                    }
                } catch (e: Exception) { toast("Error al guardar: ${e.message}") }
                finally { if (token == generation) capture?.isEnabled = true }
            }, null)
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) {
                    if (token != generation) { device.close(); surface.release(); return }
                    camera = device
                    try {
                        device.createCaptureSession(listOf(surface, images.surface), object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(s: CameraCaptureSession) {
                                if (token != generation) { s.close(); surface.release(); return }
                                session = s
                                try {
                                    val req = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(surface) }
                                    s.setRepeatingRequest(req.build(), null, null)
                                    capture?.isEnabled = true
                                } catch (e: Exception) { toast("Error de vista previa: ${e.message}") }
                            }
                            override fun onConfigureFailed(s: CameraCaptureSession) { surface.release(); toast("No se pudo configurar la cámara") }
                            override fun onClosed(s: CameraCaptureSession) { surface.release() }
                        }, null)
                    } catch (e: Exception) { surface.release(); toast("Error de sesión: ${e.message}") }
                }
                override fun onDisconnected(device: CameraDevice) { device.close(); if (token == generation) closeCamera() }
                override fun onError(device: CameraDevice, error: Int) { device.close(); if (token == generation) { closeCamera(); toast("Error de cámara: $error") } }
            }, null)
        } catch (e: Exception) { closeCamera(); toast("No se pudo abrir la cámara: ${e.message}") }
    }
    private fun takePhoto() {
        val c = camera ?: return
        val s = session ?: return
        val r = reader ?: return
        capture?.isEnabled = false
        try {
            val req = c.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply { addTarget(r.surface) }
            s.capture(req.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure) {
                    capture?.isEnabled = true; toast("Captura fallida")
                }
            }, null)
        } catch (e: Exception) { capture?.isEnabled = true; toast("Error de captura: ${e.message}") }
    }
    private fun closeCamera() {
        generation++
        capture?.isEnabled = false
        session?.close(); session = null
        camera?.close(); camera = null
        reader?.close(); reader = null
    }
    override fun onPause() { closeCamera(); super.onPause() }
    override fun onResume() { super.onResume(); preview?.surfaceTexture?.let { if (camera == null && preview?.isAvailable == true) openCamera(it) } }
    override fun onBackPressed() { if (preview != null) home() else super.onBackPressed() }
    private fun toast(message: String) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }
}
