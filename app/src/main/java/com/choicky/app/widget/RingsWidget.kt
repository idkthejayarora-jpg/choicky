package com.choicky.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.choicky.app.MainActivity
import com.choicky.app.R
import com.choicky.app.choicky
import com.choicky.app.ui.components.formatMinutes
import com.choicky.app.ui.screens.FOCUS_RING_GOAL
import com.choicky.app.ui.screens.RingValues
import com.choicky.app.ui.screens.TRAIN_RING_GOAL
import com.choicky.app.ui.screens.ringValues
import com.choicky.core.Clock
import com.choicky.core.GameState

/**
 * Home-screen widget with today's three rings and Hollow minutes, so a
 * glance replaces opening the app (or the phone's other apps).
 */
class RingsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context, manager, ids, context.choicky.store.current())
    }

    companion object {
        /** Redraws every placed widget. Cheap no-op when none is on the home screen. */
        fun refresh(context: Context, state: GameState) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, RingsWidget::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids, state)
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray, state: GameState) {
            val rv = ringValues(state, Clock.now())
            val views = RemoteViews(context.packageName, R.layout.widget_rings)
            views.setImageViewBitmap(R.id.widget_rings, ringsBitmap(context, rv))
            views.setTextViewText(R.id.widget_focus, "${rv.focus}/$FOCUS_RING_GOAL min")
            views.setTextViewText(R.id.widget_train, "${rv.train}/$TRAIN_RING_GOAL acts")
            views.setTextViewText(R.id.widget_quests, "${rv.quests}/${rv.questTotal} done")
            val budget = state.settings.hollowBudgetMinutes
            views.setTextViewText(R.id.widget_hollow, "Hollow ${formatMinutes(state.today.hollowMinutes)} of ${formatMinutes(budget)}")
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            manager.updateAppWidget(ids, views)
        }

        private fun ringsBitmap(context: Context, rv: RingValues): Bitmap {
            val px = (88 * context.resources.displayMetrics.density).toInt().coerceIn(64, 360)
            val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val stroke = px * 0.105f
            val gap = stroke * 0.16f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
            }
            rv.rings.forEachIndexed { i, ring ->
                val r = px / 2f - stroke / 2f - i * (stroke + gap)
                val box = RectF(px / 2f - r, px / 2f - r, px / 2f + r, px / 2f + r)
                val argb = ring.color.toArgb()
                paint.color = argb
                paint.alpha = 52
                canvas.drawArc(box, 0f, 360f, false, paint)
                paint.alpha = 255
                val p = ring.progress.coerceIn(0f, 1f)
                if (p > 0.005f) canvas.drawArc(box, -90f, 360f * p, false, paint)
            }
            return bmp
        }
    }
}
