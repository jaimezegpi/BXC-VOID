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
| ISO, velocidad, enfoque, WB manuales | MOCK (requiere Camera2 interop) |
| Grabación de video | MOCK |
| AI Studio con Pollinations (texto a imagen, gratis) y OpenAI Images `gpt-image-2` (generar, mejorar, estilo, eliminar, reiluminar) | Real. El resultado se guarda como imagen nueva en `Pictures/BXC` y como versión nueva |
| AI HUB: DomoAI, Pinokio | Adaptadores MOCK con el contrato real |
| Cinema Engine, Plugin Hub, Nube, Update Center | Flujos y estados completos, procesos simulados |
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
