# BXC Creative Suite · VOIDLINE (prototipo)

App Android nativa (Kotlin + Jetpack Compose), horizontal, navegable de punta a punta.
Prototipo: casi todo funciona sobre datos de muestra marcados **MOCK** en pantalla.

## Qué es real y qué es mock

| Área | Estado |
|---|---|
| Navegación completa 01–18 | Real |
| Visor de cámara (CameraX), captura de foto a `Pictures/BXC`, cambio de cámara | Real (con permiso; sin permiso usa visor simulado) |
| Zoom por focal 35/50/85 mm, compensación EV | Real si el hardware lo soporta |
| Looks Lens Lab simple (viñeta, grano, letterbox anamórfico) | Real (overlay en vivo) |
| ISO, velocidad, enfoque manual y balance de blancos (Camera2), solo los que el equipo soporta | Real |
| Grabación de video a `Movies/BXC` (con audio si hay permiso), miniatura y reproducción | Real |
| AI Studio con Pollinations (texto a imagen, gratis) y OpenAI Images `gpt-image-2` (generar, mejorar, estilo, eliminar, reiluminar) | Real. El resultado se guarda como imagen nueva en `Pictures/BXC` y como versión nueva |
| Cinema Engine con DomoAI video a video: preview 3 s, render hasta 10 s, guardado como versión nueva | Real (requiere API key de DomoAI) |
| Pinokio (LAN): SD WebUI / Forge / A1111 (`/sdapi/v1/txt2img`, `img2img`) y ComfyUI (`/prompt`), con autodetección | Real (requiere la app abierta en el PC, misma Wi-Fi) |
| Update Center: GitHub Releases, descarga del APK, verificación SHA-256, instalador de Android | Real (no hay releases publicadas aún) |
| Plugin Hub: catálogos desde repos GitHub/GitLab, hash del paquete, plugins que agregan lentes y presets de Director | Real. Catálogo oficial en `plugins/`. Repos "Comunidad" y "privado" de ejemplo siguen MOCK |
| Backup Nextcloud / WebDAV: subida incremental, listado y restauración sin sobrescribir | Real (manual; programación automática pendiente) |
| Google Drive, OneDrive, Dropbox, S3, ZIP local | Pendiente (OAuth requiere registrar una app propia) |
| Persistencia local (Room): proyectos, assets, versiones, plugins, contexto, preferencias | Real |
| API keys cifradas (AES-256-GCM, clave en Android Keystore) | Real |

## Compilar

Requisitos: JDK 17, Android SDK 35.

```bash
./gradlew :app:assembleDebug          # APK en app/build/outputs/apk/debug/
./gradlew :core:data:test :core:database:testDebugUnitTest :app:testDebugUnitTest
```

Cada push compila y prueba en GitHub Actions y publica el APK como artifact `bxc-voidline-debug-apk`.

## Navegar el prototipo

- Home → menú lateral a todas las secciones.
- Tocar `v0.1.0 · PROTOTIPO` (abajo a la izquierda en Home) abre el **índice de pantallas** por ID de referencia.

Más detalle en [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
