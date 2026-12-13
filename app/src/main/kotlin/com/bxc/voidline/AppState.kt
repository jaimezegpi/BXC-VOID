package com.bxc.voidline

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bxc.voidline.data.ai.AiProviders
import com.bxc.voidline.data.ai.ProviderConfig
import com.bxc.voidline.data.model.PluginManifest
import com.bxc.voidline.data.model.PluginRepository
import com.bxc.voidline.data.model.PluginTrust
import com.bxc.voidline.data.model.UpdateState
import com.bxc.voidline.data.updates.UpdateCheck
import com.bxc.voidline.data.repo.BxcPersistence
import com.bxc.voidline.data.repo.BxcStore
import com.bxc.voidline.security.SecretStore
import org.json.JSONObject
import com.bxc.voidline.data.repo.MockData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * App-wide UI state. Preferences are saved as one JSON setting; API keys go to [secrets] (Keystore).
 * Without [settings]/[secrets] (tests, previews) everything stays in memory.
 */
class AppState(
    val store: BxcStore = BxcStore(),
    private val settings: BxcPersistence? = null,
    val secrets: SecretStore? = null,
) {
    var restored by mutableStateOf(settings == null)
        private set
    val providerConfigs = mutableStateMapOf<String, ProviderConfig>().apply {
        AiProviders.all.forEach { put(it.id, AiProviders.defaultConfig(it)) }
    }
    var activeProviderId by mutableStateOf(AiProviders.openai.id)

    // Camera / display preferences
    var showGrid by mutableStateOf(false)
    var showHistogram by mutableStateOf(false)
    var showInfo by mutableStateOf(true)
    var homeBackgroundArt by mutableStateOf(true)
    var simpleLensId by mutableStateOf("l-24")
    var compositeLensId by mutableStateOf<String?>(null)
    /** Composite lens renders by asset id; they keep running across screens. */
    val lensJobs = mutableStateMapOf<String, com.bxc.voidline.feature.camera.LensJob>()
    var frameJob by mutableStateOf<com.bxc.voidline.feature.cinema.FrameJobStatus?>(null)
    val jobScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    var cloudConsent by mutableStateOf(false)
    /** User's own AI prompts. */
    val customPrompts = mutableStateListOf<com.bxc.voidline.data.ai.PromptPreset>()

    // Cloud
    val connectorEnabled = mutableStateMapOf<String, Boolean>().apply { MockData.connectors.forEach { put(it.id, it.enabled) } }
    var wifiOnly by mutableStateOf(true)
    var autoBackup by mutableStateOf(false)
    var backupPaused by mutableStateOf(false)
    var lastBackup by mutableStateOf("Nunca")
    /** WebDAV / Nextcloud target. Password lives in [secrets] under "webdav". */
    var davConnector by mutableStateOf("")
    var davUrl by mutableStateOf("")
    var davUser by mutableStateOf("")
    var backupPhotos by mutableStateOf(true)
    var backupVideos by mutableStateOf(false)
    var backupDerived by mutableStateOf(true)

    // Updates
    var updateState by mutableStateOf(UpdateState.UP_TO_DATE)
    var updateCheck by mutableStateOf<UpdateCheck?>(null)
    var updateChannel by mutableStateOf("stable")
    var autoCheckUpdates by mutableStateOf(true)

    // Repos added by user (custom plugin repositories)
    val customRepos = mutableStateListOf<String>()
    /** Catalogs fetched from real repositories, by repository id. */
    val remoteCatalogs = mutableStateMapOf<String, List<PluginManifest>>()
    val repoSync = mutableStateMapOf<String, String>()
    /** Custom repositories the user marked as trusted (installation allowed). */
    val trustedRepos = mutableStateListOf<String>()

    fun repositories(): List<PluginRepository> = MockData.repositories + customRepos.map { url ->
        PluginRepository("u-" + Integer.toHexString(url.hashCode()), url.removePrefix("https://").removeSuffix(".git"), url,
            "Git", PluginTrust.CUSTOM, repoSync["u-" + Integer.toHexString(url.hashCode())] ?: "Nunca", signed = false, isMock = false)
    }

    /** Sample catalog plus every manifest read from real repositories. */
    fun allPlugins(): List<PluginManifest> {
        val remote = remoteCatalogs.values.flatten()
        return remote + MockData.catalog.filter { m -> remote.none { it.id == m.id } }
    }

    /** Loads stored data and preferences. Call once at startup. */
    suspend fun restore() {
        store.restore()
        settings?.getSetting(KEY_PREFS)?.let { runCatching { applyPrefs(JSONObject(it)) } }
        AiProviders.all.forEach { p ->
            val has = secrets?.has(p.id) == true
            providerConfigs[p.id] = providerConfigs.getValue(p.id).copy(apiKeyRef = if (has) "keystore:${p.id}" else null)
        }
        restored = true
    }

    suspend fun savePrefs(json: String) { settings?.putSetting(KEY_PREFS, json) }

    /** Reading every preference here also lets snapshotFlow observe all of them. */
    fun prefsJson(): String = JSONObject().apply {
        put("activeProvider", activeProviderId)
        put("showGrid", showGrid); put("showHistogram", showHistogram); put("showInfo", showInfo)
        put("homeBg", homeBackgroundArt); put("simpleLens", simpleLensId); put("compositeLens", compositeLensId ?: "")
        put("cloudConsent", cloudConsent); put("wifiOnly", wifiOnly); put("autoBackup", autoBackup)
        put("backupPaused", backupPaused); put("lastBackup", lastBackup)
        put("updateChannel", updateChannel); put("autoCheckUpdates", autoCheckUpdates)
        put("connectors", JSONObject(connectorEnabled.toMap()))
        put("davConnector", davConnector); put("davUrl", davUrl); put("davUser", davUser)
        put("prompts", com.bxc.voidline.data.ai.PromptLibrary.encode(customPrompts.toList()))
        put("bkPhotos", backupPhotos); put("bkVideos", backupVideos); put("bkDerived", backupDerived)
        put("customRepos", org.json.JSONArray(customRepos.toList())); put("trustedRepos", org.json.JSONArray(trustedRepos.toList()))
        put("providers", JSONObject().apply {
            providerConfigs.forEach { (id, c) -> put(id, JSONObject().put("endpoint", c.endpoint).put("model", c.model)) }
        })
    }.toString()

    private fun applyPrefs(j: JSONObject) {
        activeProviderId = j.optString("activeProvider", activeProviderId).takeIf { id -> AiProviders.all.any { it.id == id } } ?: activeProviderId
        showGrid = j.optBoolean("showGrid", showGrid); showHistogram = j.optBoolean("showHistogram", showHistogram)
        showInfo = j.optBoolean("showInfo", showInfo); homeBackgroundArt = j.optBoolean("homeBg", homeBackgroundArt)
        simpleLensId = j.optString("simpleLens", simpleLensId).ifEmpty { simpleLensId }
        compositeLensId = j.optString("compositeLens", "").ifEmpty { null }
        cloudConsent = j.optBoolean("cloudConsent", cloudConsent); wifiOnly = j.optBoolean("wifiOnly", wifiOnly)
        autoBackup = j.optBoolean("autoBackup", autoBackup); backupPaused = j.optBoolean("backupPaused", backupPaused)
        lastBackup = j.optString("lastBackup", lastBackup)
        updateChannel = j.optString("updateChannel", updateChannel); autoCheckUpdates = j.optBoolean("autoCheckUpdates", autoCheckUpdates)
        davConnector = j.optString("davConnector", davConnector); davUrl = j.optString("davUrl", davUrl); davUser = j.optString("davUser", davUser)
        backupPhotos = j.optBoolean("bkPhotos", backupPhotos); backupVideos = j.optBoolean("bkVideos", backupVideos); backupDerived = j.optBoolean("bkDerived", backupDerived)
        if (j.has("prompts")) { customPrompts.clear(); customPrompts.addAll(com.bxc.voidline.data.ai.PromptLibrary.decode(j.optString("prompts"))) }
        j.optJSONArray("trustedRepos")?.let { a -> trustedRepos.clear(); for (i in 0 until a.length()) trustedRepos.add(a.getString(i)) }
        j.optJSONArray("customRepos")?.let { a -> customRepos.clear(); for (i in 0 until a.length()) customRepos.add(a.getString(i)) }
        j.optJSONObject("connectors")?.let { c -> c.keys().forEach { k -> if (connectorEnabled.containsKey(k)) connectorEnabled[k] = c.getBoolean(k) } }
        j.optJSONObject("providers")?.let { pj ->
            pj.keys().forEach { id ->
                val cur = providerConfigs[id] ?: return@forEach
                val o = pj.getJSONObject(id)
                providerConfigs[id] = cur.copy(endpoint = o.optString("endpoint", cur.endpoint), model = o.optString("model", cur.model))
            }
        }
    }

    fun now(): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())

    companion object { const val KEY_PREFS = "prefs" }
}
