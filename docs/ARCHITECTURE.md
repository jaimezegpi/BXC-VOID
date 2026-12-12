# Arquitectura

## Módulos

```
:app                 UI por feature, navegación, CameraX
:core:designsystem   Tema VOIDLINE, componentes, arte generativo placeholder
:core:data           Modelos, store local, AI HUB (contratos + adaptadores). Kotlin puro, sin Android
:core:database       Room: implementación de BxcPersistence
```

## Persistencia (etapa 1)

- `BxcPersistence` (en `:core:data`) define el contrato; `RoomPersistence` (en `:core:database`) lo implementa.
- `BxcStore` mantiene el estado en memoria y escribe en la base en cada cambio. Al abrir, `restore()` carga lo guardado; en el primer arranque siembra los datos de muestra.
- Tablas: `projects`, `assets`, `asset_versions` (solo inserción: el original nunca se reescribe), `installed_plugins`, `settings`.
- `settings` guarda el ID de instalación, el contexto activo y las preferencias (JSON).
- API keys: `SecretStore` cifra con AES-256-GCM y una clave no exportable del Android Keystore. Solo el texto cifrado va a `settings`. La UI nunca muestra la key.

`:core:data` no depende de Android: se prueba en JVM y se puede reutilizar en un futuro BXC Desktop.

## Contratos principales

- `BxcStore`: fuente local de proyectos, assets, contexto activo y plugins instalados (`StateFlow`).
  - `addCapture` asigna al contexto activo.
  - `addDerivedVersion` agrega versión; el original nunca se modifica.
  - `install` valida el manifiesto antes de instalar; nunca ejecuta código.
- `AiProviderAdapter`: `testConnection(config)` y `run(request, config): Flow<AiJobUpdate>`.
  - Cloud sin consentimiento → `FAILED`.
  - Capacidad no soportada → `FAILED`.
  - Pinokio solo acepta hosts de red local.
- `validateManifest(manifest, appVersion)`: ID, hash SHA-256, compatibilidad y extensiones nativas no oficiales.

## Modelo de datos

`Project`, `WorkContext` (Espacio Libre | Proyecto), `Asset` + `AssetVersion` (origen, perfil, proveedor, modelo, parámetros, padre),
`LensProfile` (SIMPLE/COMPOSITE, LIVE/LIVE PREVIEW/POST PROCESS, física vs digital), `CinemaProfile`, `DirectorPreset`,
`PluginManifest`, `PluginRepository`, `CloudConnector`, `UpdateSource`, `UpdateRelease`, `UpdateState`.

## Pantallas ↔ referencias

| ID | Pantalla | Ruta |
|---|---|---|
| 01 | Home | `home` |
| 02 | Proyectos | `projects` |
| 03 | Cámara | `camera` |
| 04 | Lens Lab simple | `camera?overlay=lens_simple` |
| 05 | Lens Lab compuesto | `camera?overlay=lens_composite` |
| 06 | Controles rápidos | `camera?overlay=quick` |
| 07 | Galería | `gallery` |
| 08 | AI Studio | `ai_studio` |
| 08B | AI HUB proveedores | `ai_hub` |
| 09 | Director | `director` |
| 10 | Biblioteca + detalle con versiones | `library`, `asset/{id}` |
| 11 | Modules / Plugin Hub | `modules`, `plugin/{id}` |
| 12 | Nube | `cloud` |
| 13 | Configuración | `settings` |
| 14 | Resultado de captura | `result/{id}` |
| 15 | Cinema Engine | `cinema` |
| 16 | Update Center | `updates` |
| 17 | Setup y restauración de nube | `cloud_setup/{id}` |
| 18 | Detalle de repositorio de plugins | `repo/{id}` |

## Proveedores AI (verificados en docs públicas, dic 2026)

| Proveedor | Tipo | Endpoint por defecto | Notas |
|---|---|---|---|
| DomoAI | Cloud, de pago | `POST https://api.domoai.com/v1/video/video2video` | Bearer key, clips 1–10 s, asíncrono con callback |
| Pinokio | Local (LAN) | `http://<ip-pc>:42000` | Lanzador; cada app expone su propia API. Requiere puente emparejado (fase futura) |
| Pollinations.ai | Cloud, gratis | `GET https://image.pollinations.ai/prompt/{prompt}` | Sin key, límite por IP |
| OpenAI Images | Cloud, de pago | `POST https://api.openai.com/v1/images/edits` y `/images/generations` | `gpt-image-2` (gpt-image-1 se dio de baja el 23-oct-2026) |

## Próximos pasos sugeridos

1. ~~Persistencia (Room) y API keys en Android Keystore.~~ Hecho.
2. ~~Adaptador real Pollinations (gratis) y OpenAI.~~ Hecho (`PollinationsAdapter`, `OpenAiImagesAdapter`, cliente `Http` sin dependencias Android).
3. ~~Camera2 interop para ISO/velocidad/WB y grabación de video real.~~ Hecho (`CameraManual.kt`, `startRecording`).
4. ~~DomoAI real en Cinema Engine.~~ Hecho (`DomoAiAdapter`: crea tarea, consulta `GET /v1/tasks/{id}` cada 5 s, descarga el resultado antes de que expire a las 8 h).
5. ~~Update Center real.~~ Hecho (`updates/GitHubReleases.kt`: `GET /repos/{o}/{r}/releases`, toma el `.apk` adjunto y su `digest` SHA-256; la app descarga, verifica y abre el instalador vía `FileProvider`).
6. ~~Plugin Hub real.~~ Hecho (`plugins/PluginCatalog.kt`: catálogo `plugins/bxc-plugins.json`, paquete JSON declarativo verificado por SHA-256; la confianza la fija el repositorio, no el catálogo).
7. ~~Primer conector de nube real.~~ Hecho (`cloud/WebDavBackup.kt`: `/BXC-Backup/{installId}/manifest.json` + `media/`, PROPFIND/MKCOL/PUT/GET con OkHttp).
