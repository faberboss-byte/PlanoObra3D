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
        val projects = listOf("projects", "captures").flatMap { root ->
            File(filesDir, root).listFiles()?.filter { it.isDirectory }
                ?.map { root to it }.orEmpty()
        }.sortedByDescending { it.second.lastModified() }
        val labels = projects.map { (root, dir) ->
            val count = dir.listFiles()?.count { it.isFile && it.extension.equals("jpg", true) } ?: 0
            "$root / ${dir.name} — $count fotos"
        }
        val dialog = AlertDialog.Builder(this).setTitle("Proyectos locales")
            .setPositiveButton("Cerrar", null)
        if (labels.isEmpty()) dialog.setMessage("No hay proyectos guardados")
        else dialog.setItems(labels.toTypedArray()) { _, index ->
            AlertDialog.Builder(this).setTitle(projects[index].second.name)
                .setMessage(labels[index]).setPositiveButton("Cerrar", null).show()
        }
        dialog.show()
    }
}
