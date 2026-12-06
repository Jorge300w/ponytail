# SwipeClean

App Android para limpiar la galería deslizando: derecha = conservar, izquierda = eliminar.
Nada se borra definitivamente: los archivos van a la papelera del sistema (recuperables ~30 días).

## Compilar

Requisitos: JDK 17+ y el Android SDK (plataforma 37.2) con `sdk.dir` en `local.properties` o `ANDROID_HOME`.

```
./gradlew testDebugUnitTest   # pruebas del ViewModel
./gradlew assembleDebug       # APK: app/build/outputs/apk/debug/app-debug.apk
```

## Instalar en el teléfono

1. Copia `app-debug.apk` al teléfono (cable USB, Google Drive, Telegram a ti mismo...).
2. Ábrelo desde la app Archivos. Android pedirá permitir "Instalar apps desconocidas"
   para esa app (Ajustes › Apps › Acceso especial › Instalar apps desconocidas).
3. Pulsa Instalar. Si Play Protect avisa, elige "Instalar de todas formas" (es una build debug sin firmar en Play).

Con USB y depuración activada también sirve: `adb install app/build/outputs/apk/debug/app-debug.apk`.
