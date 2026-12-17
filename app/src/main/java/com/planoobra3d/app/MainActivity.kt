package com.planoobra3d.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.view.Gravity
import android.app.AlertDialog
import java.io.File

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }

        val title = TextView(this).apply {
            text = "PlanoObra 3D"
            textSize = 32f
            gravity = Gravity.CENTER
        }

        layout.addView(title)

        val buttons = listOf(
            "Nuevo escaneo",
            "Mis proyectos",
            "Visualizar modelo 3D",
            "Exportar modelo OBJ",
            "Configuración"
        )

        buttons.forEach { name ->
            val button = Button(this).apply {
                text = name
                setOnClickListener {
                    if (name == "Nuevo escaneo") {
                        startActivity(Intent(this@MainActivity, CaptureActivity::class.java))
                        return@setOnClickListener
                    }
                    if (name == "Mis proyectos") {
                        showProjects()
                        return@setOnClickListener
                    }
                    Toast.makeText(
                        this@MainActivity,
                        if (name == "Configuración") "Configuración aún no disponible" else "Reconstrucción 3D real aún no disponible",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            layout.addView(
                button,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        setContentView(layout)
    }
    private fun showProjects() {
        val projects = LocalProjects.list(filesDir)
        val labels = projects.map { (root, dir) ->
            "$root / ${dir.name} — ${LocalProjects.photoCount(dir)} fotos"
        }
        val dialog = AlertDialog.Builder(this).setTitle("Proyectos locales")
            .setPositiveButton("Cerrar", null)
        if (labels.isEmpty()) dialog.setMessage("No hay proyectos guardados")
        else dialog.setItems(labels.toTypedArray()) { _, index ->
            showGallery(projects[index].second)
        }
        dialog.show()
    }

    private fun showGallery(dir: File) {
        val photos = dir.listFiles()?.filter {
            it.isFile && it.extension.equals("jpg", true)
        }?.sortedWith(compareBy<File> { it.lastModified() }.thenBy { it.name }).orEmpty()
        if (photos.isEmpty()) {
            AlertDialog.Builder(this).setTitle(dir.name)
                .setMessage("No hay fotografías guardadas")
                .setPositiveButton("Cerrar", null).show()
            return
        }
        val image = android.widget.ImageView(this).apply {
            adjustViewBounds = true
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        }
        val counter = TextView(this)
        val previous = Button(this).apply { text = "Anterior" }
        val next = Button(this).apply { text = "Siguiente" }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(previous, LinearLayout.LayoutParams(0, -2, 1f))
            addView(next, LinearLayout.LayoutParams(0, -2, 1f))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(counter)
            addView(image, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(controls)
        }
        var index = 0
        fun render() {
            val file = photos[index]
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
            val bitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath,
                android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            image.setImageBitmap(bitmap)
            counter.text = "${index + 1} / ${photos.size} — ${file.name}" +
                if (bitmap == null) " (no se puede leer)" else ""
            previous.isEnabled = index > 0
            next.isEnabled = index < photos.lastIndex
        }
        previous.setOnClickListener { if (index > 0) { index--; render() } }
        next.setOnClickListener { if (index < photos.lastIndex) { index++; render() } }
        render()
        val dialog = AlertDialog.Builder(this).setTitle(dir.name).setView(content)
            .setPositiveButton("Cerrar", null).create()
        dialog.setOnDismissListener { image.setImageDrawable(null) }
        dialog.show()
        dialog.window?.setLayout(-1, (resources.displayMetrics.heightPixels * 0.85).toInt())
    }
}
