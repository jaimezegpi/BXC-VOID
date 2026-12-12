package com.bxc.voidline

import android.app.Application
import com.bxc.voidline.data.repo.BxcStore
import com.bxc.voidline.database.BxcDatabase
import com.bxc.voidline.database.RoomPersistence
import com.bxc.voidline.security.KeystoreCipher
import com.bxc.voidline.security.SecretStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** App container: one database, one store, one state for the whole process. */
class BxcApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val persistence by lazy { RoomPersistence(BxcDatabase.create(this)) }
    val appState by lazy {
        AppState(
            store = BxcStore(persistence = persistence, scope = appScope),
            settings = persistence,
            secrets = SecretStore(KeystoreCipher(), persistence::getSetting, persistence::putSetting),
        )
    }
}
