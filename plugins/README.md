# Catálogo oficial de plugins BXC

La app lee `plugins/bxc-plugins.json` desde este repositorio (rama por defecto).

- Cada plugin declara `sha256` del paquete; la app descarga el paquete, calcula el hash y rechaza la instalación si no coincide.
- Los paquetes son JSON declarativos (`lensProfiles`, `directorPresets`). No se ejecuta código.
- La confianza (OFICIAL / COMUNIDAD / PERSONALIZADO) la fija el repositorio configurado en la app, no el catálogo.

Para publicar una versión nueva: editar el paquete, recalcular `sha256sum packages/<archivo>.json` y actualizar `version` y `sha256` en el catálogo.
