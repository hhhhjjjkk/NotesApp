package com.example.notesapp.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "notes_settings")

class DataStoreManager(private val context: Context) {

    companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_COLOR = stringPreferencesKey("theme_color")
        val CARD_RADIUS = intPreferencesKey("card_radius")
        val CARD_SHADOW = booleanPreferencesKey("card_shadow")
        val BACKGROUND_URI = stringPreferencesKey("background_uri")
        val BACKGROUND_DIM = floatPreferencesKey("background_dim")
        val CARD_TRANSPARENCY = floatPreferencesKey("card_transparency")
        val ANIM_SPEED = floatPreferencesKey("anim_speed")
        // 提醒免打扰：是否启用、模式（每天/跨天区间）、起止星期与时分
        val QUIET_ENABLED = booleanPreferencesKey("quiet_enabled")
        val QUIET_MODE = stringPreferencesKey("quiet_mode")
        val QUIET_START_DAY = intPreferencesKey("quiet_start_day")
        val QUIET_START_HOUR = intPreferencesKey("quiet_start_hour")
        val QUIET_START_MINUTE = intPreferencesKey("quiet_start_minute")
        val QUIET_END_DAY = intPreferencesKey("quiet_end_day")
        val QUIET_END_HOUR = intPreferencesKey("quiet_end_hour")
        val QUIET_END_MINUTE = intPreferencesKey("quiet_end_minute")
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        ThemeMode.fromString(prefs[THEME_MODE] ?: ThemeMode.SYSTEM.name)
    }

    val themeColor: Flow<ThemeColor> = context.dataStore.data.map { prefs ->
        ThemeColor.fromString(prefs[THEME_COLOR] ?: ThemeColor.ANDROID_BLUE.name)
    }

    val cardRadius: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[CARD_RADIUS] ?: 12
    }

    val cardShadow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[CARD_SHADOW] ?: true
    }

    // 自定义背景图 URI（字符串形式，null 表示使用默认纯色背景）
    val backgroundUri: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[BACKGROUND_URI]
    }

    // 背景遮罩强度 0f~1f（0=无遮罩，背景图最清晰；1=完全遮挡）
    val backgroundDim: Flow<Float> = context.dataStore.data.map { prefs ->
        (prefs[BACKGROUND_DIM] ?: 0.55f).coerceIn(0f, 1f)
    }

    // 笔记卡片透明度 0f~1f（0=完全不透明；1=最大透明度，背景图可透过来）
    val cardTransparency: Flow<Float> = context.dataStore.data.map { prefs ->
        (prefs[CARD_TRANSPARENCY] ?: 0f).coerceIn(0f, 1f)
    }

    // 动画速度 0f~1f，实际时长由 NotesNavHost.animDuration 换算：
    // duration = (450 - speed * 300).coerceIn(150, 450)
    // 即 0=最慢 450ms；1=最快 150ms；默认 0.5=300ms。
    val animSpeed: Flow<Float> = context.dataStore.data.map { prefs ->
        (prefs[ANIM_SPEED] ?: 0.5f).coerceIn(0f, 1f)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[THEME_MODE] = mode.name }
    }

    suspend fun setThemeColor(color: ThemeColor) {
        context.dataStore.edit { it[THEME_COLOR] = color.name }
    }

    suspend fun setCardRadius(radius: Int) {
        context.dataStore.edit { it[CARD_RADIUS] = radius }
    }

    suspend fun setCardShadow(enabled: Boolean) {
        context.dataStore.edit { it[CARD_SHADOW] = enabled }
    }

    suspend fun setBackgroundUri(uri: String?) {
        context.dataStore.edit {
            if (uri == null) it.remove(BACKGROUND_URI) else it[BACKGROUND_URI] = uri
        }
    }

    suspend fun setBackgroundDim(dim: Float) {
        context.dataStore.edit {
            it[BACKGROUND_DIM] = dim.coerceIn(0f, 1f)
        }
    }

    suspend fun setCardTransparency(transparency: Float) {
        context.dataStore.edit {
            it[CARD_TRANSPARENCY] = transparency.coerceIn(0f, 1f)
        }
    }

    /**
     * 免打扰配置。所有字段独立存储，某字段缺失时回退到默认值，
     * 因此旧版本升级上来不会因为缺键导致读到非法配置。
     */
    val quietHours: Flow<com.example.notesapp.notification.QuietHours> = context.dataStore.data.map { prefs ->
        com.example.notesapp.notification.QuietHours(
            enabled = prefs[QUIET_ENABLED] ?: false,
            mode = com.example.notesapp.notification.QuietHours.Mode.fromId(prefs[QUIET_MODE]),
            startDay = (prefs[QUIET_START_DAY] ?: 1).coerceIn(1, 7),
            startHour = (prefs[QUIET_START_HOUR] ?: 22).coerceIn(0, 23),
            startMinute = (prefs[QUIET_START_MINUTE] ?: 0).coerceIn(0, 59),
            endDay = (prefs[QUIET_END_DAY] ?: 1).coerceIn(1, 7),
            endHour = (prefs[QUIET_END_HOUR] ?: 8).coerceIn(0, 23),
            endMinute = (prefs[QUIET_END_MINUTE] ?: 0).coerceIn(0, 59)
        )
    }

    /** 一次性同步读取（供 alarm 调度时使用，避免在非协程环境读 Flow） */
    suspend fun getQuietHoursOnce(): com.example.notesapp.notification.QuietHours =
        quietHours.first()

    suspend fun setQuietHours(quiet: com.example.notesapp.notification.QuietHours) {
        context.dataStore.edit {
            it[QUIET_ENABLED] = quiet.enabled
            it[QUIET_MODE] = quiet.mode.id
            it[QUIET_START_DAY] = quiet.startDay
            it[QUIET_START_HOUR] = quiet.startHour
            it[QUIET_START_MINUTE] = quiet.startMinute
            it[QUIET_END_DAY] = quiet.endDay
            it[QUIET_END_HOUR] = quiet.endHour
            it[QUIET_END_MINUTE] = quiet.endMinute
        }
    }

    suspend fun setAnimSpeed(speed: Float) {
        context.dataStore.edit {
            it[ANIM_SPEED] = speed.coerceIn(0f, 1f)
        }
    }
}

enum class ThemeMode {
    LIGHT, DARK, SYSTEM;

    companion object {
        fun fromString(value: String): ThemeMode = entries.find { it.name == value } ?: SYSTEM
    }
}

enum class ThemeColor {
    ANDROID_BLUE, EMERALD_GREEN, VIOLET, CORAL_ORANGE, ROSE_PINK, MORANDI_TEAL;

    companion object {
        fun fromString(value: String): ThemeColor = entries.find { it.name == value } ?: ANDROID_BLUE
    }
}
