# JARVIS Simple

Launcher sencillo y práctico para el teléfono de José Lugo, con apps
básicas, botones grandes y dos temas propios inspirados en iOS 27
(sin iconos, logos ni marcas de terceros; glifos dibujados en la app):

- **Rojo/Blanco** (por defecto): fondo dividido rojo y hueso, widgets
  de clima real de La Estrella (Open-Meteo, sin clave), batería real y
  agenda a la izquierda; cuadrícula de iconos oscuros a la derecha y
  dock flotante.
- **Nieve**: pantalla de presentación tipo bloqueo (montaña, sol rojo
  y hora enorme; no reemplaza el bloqueo de Android) e inicio claro
  con widgets de clima y reloj analógico en vivo e iconos de colores.

Modo Básico y modo Trabajo (CRM, WhatsApp, TikTok, Instagram,
YouTube), notas y contactos frecuentes guardados solo en el teléfono,
calculadora, reloj con cronómetro y temporizador, linterna real,
centro de control, buscador de apps y emergencia 123 (marcador, nunca
llamada directa). Sin anuncios, sin cuentas y sin analítica.

- Package: `com.joselugo.jarvissimple` · Versión 1.1 (versionCode 2)
- minSdk 26 · targetSdk 34 · Java puro, sin AndroidX ni Gradle.
- Permisos: `FLASHLIGHT`, `INTERNET` y `ACCESS_NETWORK_STATE`
  (clima y comprobación de actualizaciones) y
  `REQUEST_INSTALL_PACKAGES` (abrir el instalador del sistema cuando
  hay una versión nueva; Android siempre pide confirmar).

## Actualizaciones automáticas

Al abrirse (como máximo una vez cada 6 horas) y con el botón
«Buscar actualización» del centro de control, la app consulta el
último Release de este repositorio
(`onemoreint/jarvis-simple`). Si hay una versión mayor, ofrece
descargarla e instalarla encima, conservando notas y contactos.
Android pedirá confirmar cada instalación: ninguna app puede
actualizarse en silencio sin ser app del sistema.

## Compilar

```bash
bash build.sh
```

Usa el JDK y el Android SDK del sistema si existen; si no, descarga
la cadena oficial (Temurin JDK 17, plataforma Android 34 y
build-tools 34.0.0) en `toolchain/`. Compila con
aapt2 + javac + d8, alinea, firma y verifica el APK.

La firma usa, en este orden:

1. Secretos de CI `JARVIS_KEYSTORE_BASE64` /
   `JARVIS_KEYSTORE_PASSWORD` / `JARVIS_KEY_ALIAS`.
2. `keystore.properties` local con la clave de publicación
   (`jarvis-release.keystore`). **Nunca subas la clave ni ese
   archivo al repositorio** (están en `.gitignore`).
3. Clave de depuración, solo para desarrollo local.

Todas las versiones que se instalen en el teléfono deben firmarse
con la misma clave de publicación; si cambia, Android rechazará la
actualización.

## Publicar una versión nueva

1. Sube `versionCode` y `versionName` en `AndroidManifest.xml` y en
   `build.sh` (parámetros `--version-code` / `--version-name`).
2. Haz commit y crea el tag, por ejemplo `v1.2`, y súbelo.
3. El workflow `.github/workflows/release.yml` compila, firma con
   los secretos del repo y crea el Release con el APK adjunto.
   Si faltan los secretos, el workflow falla sin publicar nada.
4. La app detectará la versión al abrirse y ofrecerá actualizar.

Secretos que deben existir en el repo
(Settings → Secrets and variables → Actions):

- `JARVIS_KEYSTORE_BASE64`: la clave de publicación en base64
  (`base64 -i jarvis-release.keystore`).
- `JARVIS_KEYSTORE_PASSWORD`: su contraseña.

## Instalar por primera vez

1. Descarga `jarvis-simple.apk` del último Release.
2. Ábrelo en el teléfono y permite «instalar apps desconocidas»
   para esa fuente la primera vez.
3. Abre JARVIS Simple, toca «Ser inicio» (o en el centro de control,
   «Usar JARVIS Simple como pantalla de inicio») y elígelo en el
   selector del sistema.
