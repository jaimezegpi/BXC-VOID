package com.bxc.voidline

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bxc.voidline.data.ai.AiProviders
import com.bxc.voidline.data.ai.ProviderConfig
import com.bxc.voidline.data.model.UpdateState
import com.bxc.voidline.data.repo.BxcStore
import com.bxc.voidline.data.repo.MockData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** App-wide prototype state. Lives in memory only. */
class AppState(val store: BxcStore = BxcStore()) {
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
    var cloudConsent by mutableStateOf(false)

    // Cloud
    val connectorEnabled = mutableStateMapOf<String, Boolean>().apply { MockData.connectors.forEach { put(it.id, it.enabled) } }
    var wifiOnly by mutableStateOf(true)
    var autoBackup by mutableStateOf(false)
    var backupPaused by mutableStateOf(false)
    var lastBackup by mutableStateOf("Hoy, 17:42")

    // Updates
    var updateState by mutableStateOf(UpdateState.UPDATE_AVAILABLE)
    var updateChannel by mutableStateOf("stable")
    var autoCheckUpdates by mutableStateOf(true)

    // Repos added by user (custom plugin repositories)
    val customRepos = mutableStateListOf<String>()

    fun now(): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
}
