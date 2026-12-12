package com.bxc.voidline.data.model

/** Compares dotted versions like 1.10.0 vs 1.9.2. */
fun compareVersions(a: String, b: String): Int {
    val pa = a.split('.').map { it.toIntOrNull() ?: 0 }
    val pb = b.split('.').map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(pa.size, pb.size)) {
        val d = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
        if (d != 0) return d
    }
    return 0
}

sealed interface ManifestCheck {
    data object Valid : ManifestCheck
    data class Invalid(val reasons: List<String>) : ManifestCheck
}

private val SHA256 = Regex("^[a-f0-9]{64}$")
private val ID = Regex("^[a-z0-9]+(\\.[a-z0-9_-]+)+$")

/** Static manifest validation done before any install. Never executes plugin code. */
fun validateManifest(m: PluginManifest, appVersion: String): ManifestCheck {
    val reasons = buildList {
        if (!ID.matches(m.id)) add("ID inválido: ${m.id}")
        if (m.name.isBlank()) add("Nombre vacío")
        if (!SHA256.matches(m.sha256)) add("Hash SHA-256 ausente o inválido")
        if (compareVersions(appVersion, m.minAppVersion) < 0) add("Requiere app ${m.minAppVersion} o superior")
        if (!m.declarative && m.trust != PluginTrust.OFFICIAL) add("Extensión nativa no oficial: requiere revisión")
    }
    return if (reasons.isEmpty()) ManifestCheck.Valid else ManifestCheck.Invalid(reasons)
}
