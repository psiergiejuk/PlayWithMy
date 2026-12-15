package com.playwithmy.app.online

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.onlineDataStore by preferencesDataStore(name = "playwithmy_online_prefs")

data class OnlineProfile(
    val userId: String = "",
    val displayName: String = "",
    val authToken: String = "",
    val status: String = "NONE", // NONE, PENDING, APPROVED, BLOCKED
    val avatarVersion: Int = 0
) {
    val isRegistered: Boolean get() = authToken.isNotBlank() && userId.isNotBlank()
    val isApproved: Boolean get() = status == "APPROVED"
}

class OnlineRepository(private val context: Context) {
    private object Keys {
        val USER_ID = stringPreferencesKey("online_user_id")
        val DISPLAY_NAME = stringPreferencesKey("online_display_name")
        val AUTH_TOKEN = stringPreferencesKey("online_auth_token")
        val STATUS = stringPreferencesKey("online_status")
        val AVATAR_VERSION = intPreferencesKey("online_avatar_version")
        val ACTIVE_BG_SYNC = booleanPreferencesKey("online_active_bg_sync_1min")
    }

    val profileFlow: Flow<OnlineProfile> = context.onlineDataStore.data.map { prefs ->
        OnlineProfile(
            userId = prefs[Keys.USER_ID] ?: "",
            displayName = prefs[Keys.DISPLAY_NAME] ?: "",
            authToken = prefs[Keys.AUTH_TOKEN] ?: "",
            status = prefs[Keys.STATUS] ?: "NONE",
            avatarVersion = prefs[Keys.AVATAR_VERSION] ?: 0
        )
    }

    val activeBgSyncFlow: Flow<Boolean> = context.onlineDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_BG_SYNC] ?: false
    }

    suspend fun getProfileOnce(): OnlineProfile = profileFlow.first()

    suspend fun getActiveBgSyncOnce(): Boolean = activeBgSyncFlow.first()

    suspend fun saveProfile(profile: OnlineProfile) {
        context.onlineDataStore.edit { prefs ->
            prefs[Keys.USER_ID] = profile.userId
            prefs[Keys.DISPLAY_NAME] = profile.displayName
            prefs[Keys.AUTH_TOKEN] = profile.authToken
            prefs[Keys.STATUS] = profile.status
            prefs[Keys.AVATAR_VERSION] = profile.avatarVersion
        }
    }

    suspend fun setActiveBgSync(enabled: Boolean) {
        context.onlineDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_BG_SYNC] = enabled
        }
    }

    suspend fun updateStatus(status: String) {
        context.onlineDataStore.edit { prefs ->
            prefs[Keys.STATUS] = status
        }
    }

    suspend fun clearProfile() {
        context.onlineDataStore.edit { it.clear() }
    }
}
