package com.danila.hacustomwidgets.dashboard

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.layout.Spacer
import androidx.glance.layout.height
import androidx.glance.unit.ColorProvider
import com.danila.hacustomwidgets.R

/**
 * Single RemoteViews renderer for every supported Android version.
 *
 * The dashboard is composed by Glance into one plain tree and attached with
 * RemoteViews.addView, which exists since API 1. Nothing here uses API 31 collection
 * primitives (RemoteCollectionItems, addStableView, setRemoteAdapter), so one artifact
 * renders on Android 11 and later.
 */
internal object DashboardCollectionsRenderer {

    fun forget(context: Context, widgetId: Int) {
        // Collection slots are no longer allocated; drop ids persisted by older builds.
        context.getSharedPreferences("dashboard_collection_ids", Context.MODE_PRIVATE)
            .edit().remove("widget_$widgetId").apply()
    }

    suspend fun dashboard(context: Context, state: DashboardState?, widgetId: Int, size: DpSize): RemoteViews {
        val contentWidth = size.width.value.toInt().coerceAtLeast(180)
        val composed = composeGlanceDashboard(context, widgetId, size) {
            DashboardChrome(context, state, widgetId, size)
            if (state != null) {
                Spacer(GlanceModifier.height(6.dp))
                DashboardSpaceList(
                    state,
                    state.selectedTab.id,
                    widgetId,
                    contentWidth,
                    ColorProvider(R.color.widget_primary),
                    ColorProvider(R.color.widget_secondary),
                )
            }
        }
        val padding = ((if (size.width.value < 250) 8 else 10) * context.resources.displayMetrics.density).toInt()
        return RemoteViews(context.packageName, R.layout.dashboard_collection_root_plain).apply {
            setViewPadding(R.id.dashboard_collection_root, padding, padding, padding, padding)
            removeAllViews(R.id.dashboard_body)
            addView(R.id.dashboard_body, composed)
            setViewVisibility(R.id.dashboard_body, View.VISIBLE)
        }
    }
}
