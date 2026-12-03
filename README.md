# PlanoObra3D

Aplicación Android para capturar habitaciones con vistas a reconstruirlas y generar planos. La fase de cámara ya permite adquirir imágenes. La reconstrucción 3D, las mediciones, la edición y las exportaciones se desarrollarán en fases posteriores.

## Fase 1 · Cámara

En **Nuevo escaneo**, concede el permiso de cámara y espera a que se habiliten los controles. **Tomar foto** guarda un JPEG. **Iniciar captura automática** toma una foto de inmediato y espera dos segundos tras guardar cada imagen antes de tomar la siguiente. Puedes detener la secuencia en cualquier momento. Al salir de la pantalla o enviar la app a segundo plano, la secuencia se detiene. Una captura que ya esté en curso puede terminar de guardarse.

Cada apertura de **Nuevo escaneo** crea una sesión. Los JPEG se guardan en `files/captures/<id-de-sesión>/`, en el almacenamiento privado de la app. El contador solo incluye fotos guardadas. La captura funciona localmente y la aplicación carece de permiso de Internet.

## Compilación y pruebas

Requisitos de compilación: JDK 17, Gradle 8.9 y SDK de Android 35.

```sh
gradle assembleDebug lintDebug testDebugUnitTest
```

El APK de depuración firmado queda en `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions lo publica como artefacto **PlanoObra3D** en la ejecución de la solicitud de integración. Desde un equipo con ADB:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell run-as com.planoobra3d.app ls -R files/captures
```

Para la prueba física en el Ulefone Armor 27T Plus con Android 15:

1. Activa el modo avión. Abre **Nuevo escaneo** y deniega el permiso en el primer intento. Vuelve a solicitarlo y concédelo.
2. Comprueba que se muestra la cámara trasera y que **Tomar foto** incrementa el contador una vez.
3. Inicia la captura automática, espera varias fotos y detén la secuencia. Comprueba que el contador se estabiliza. Repite enviando la app a segundo plano y comprueba que la secuencia no se reanuda por sí sola.
4. Captura en vertical y apaisado, y revisa los JPEG y su orientación. Comprueba que al volver al menú y abrir **Nuevo escaneo** el contador empieza en cero y las fotos anteriores siguen almacenadas.

La validación de la cámara física y del rendimiento en el Ulefone queda pendiente.
