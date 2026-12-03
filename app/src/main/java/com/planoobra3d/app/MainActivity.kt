package com.planoobra3d.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.view.Gravity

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
                    Toast.makeText(
                        this@MainActivity,
                        name,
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
}
