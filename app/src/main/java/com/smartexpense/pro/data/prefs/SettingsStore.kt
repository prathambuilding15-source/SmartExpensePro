package com.smartexpense.pro.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Dashboard widgets that can be shown, hidden and reordered. */
enum class DashboardWidget {
    SUMMARY, QUICK_ACTIONS, PENDING, BALANCES, TREND_CHART, TOP_CATEGORIES, RECENT_TRANSACTIONS,
    OUTSTANDING, BUDGETS, UPCOMING_RECURRING, INSIGHTS, CATEGORY_CHART,
}

data class WidgetConfig(val order: List<DashboardWidget>, val hidden: Set<DashboardWidget>) {
    val visible: List<DashboardWidget> get() = order.filter { it !in hidden }

    fun encodeOrder() = order.joinToString(",") { it.name }
    fun encodeHidden() = hidden.joinToString(",") { it.name }

    companion object {
        /** A calm default: the essentials on, the rest one tap away in Customize. */
        val DEFAULT = WidgetConfig(
            DashboardWidget.entries.toList(),
            setOf(DashboardWidget.BUDGETS, DashboardWidget.UPCOMING_RECURRING, DashboardWidget.INSIGHTS, DashboardWidget.CATEGORY_CHART),
        )

        fun decode(order: String?, hidden: String?): WidgetConfig {
            if (order == null && hidden == null) return DEFAULT
            val parsedOrder = order.orEmpty().split(',').mapNotNull { n -> DashboardWidget.entries.firstOrNull { it.name == n } }
            // Append widgets added in newer versions that are missing from the stored order
            val fullOrder = parsedOrder.distinct() + DashboardWidget.entries.filter { it !in parsedOrder }
            val parsedHidden = hidden.orEmpty().split(',').mapNotNull { n -> DashboardWidget.entries.firstOrNull { it.name == n } }.toSet()
            return WidgetConfig(fullOrder, parsedHidden)
        }
    }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Singleton
class SettingsStore @Inject constructor(@ApplicationContext private val context: Context) {
    private object Keys {
        val BUSINESS_NAME = stringPreferencesKey("business_name")
        val WIDGET_ORDER = stringPreferencesKey("widget_order")
        val WIDGET_HIDDEN = stringPreferencesKey("widget_hidden")
        val AUTO_LOCK_MIN = intPreferencesKey("auto_lock_min")
        val THEME = stringPreferencesKey("theme")
    }

    val businessName: Flow<String> = context.dataStore.data.map { it[Keys.BUSINESS_NAME] ?: "" }
    val widgetConfig: Flow<WidgetConfig> =
        context.dataStore.data.map { WidgetConfig.decode(it[Keys.WIDGET_ORDER], it[Keys.WIDGET_HIDDEN]) }
    val autoLockMinutes: Flow<Int> = context.dataStore.data.map { it[Keys.AUTO_LOCK_MIN] ?: 2 }
    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { p ->
        ThemeMode.entries.firstOrNull { it.name == p[Keys.THEME] } ?: ThemeMode.SYSTEM
    }

    suspend fun setBusinessName(name: String) = context.dataStore.edit { it[Keys.BUSINESS_NAME] = name.trim() }
    suspend fun setWidgetConfig(c: WidgetConfig) = context.dataStore.edit {
        it[Keys.WIDGET_ORDER] = c.encodeOrder()
        it[Keys.WIDGET_HIDDEN] = c.encodeHidden()
    }
    suspend fun setAutoLockMinutes(m: Int) = context.dataStore.edit { it[Keys.AUTO_LOCK_MIN] = m }
    suspend fun setThemeMode(m: ThemeMode) = context.dataStore.edit { it[Keys.THEME] = m.name }
}
