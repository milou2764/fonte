package com.fonte.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import com.fonte.data.Repo
import com.fonte.i18n.S
import com.fonte.shared.R

/**
 * Le widget d'écran d'accueil : la séance du jour (le jour du programme, le cycle, la
 * durée) et son avancement en séries ; un appui ouvre Fonte. Il se redessine à chaque
 * série enregistrée ou retirée, et toutes les demi-heures au plus pour changer de jour.
 */
class SessionWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Repo.init()
        val summary = Repo.todaySummary()
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val open = launch?.let {
            PendingIntent.getActivity(context, 20, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_session).apply {
                setTextViewText(R.id.widget_label, S.t("seance_du_jour"))
                setTextViewText(R.id.widget_title, summary.title)
                setTextViewText(R.id.widget_detail, summary.detail)
                setTextViewText(R.id.widget_progress, summary.progress)
                open?.let { setOnClickPendingIntent(R.id.widget_root, it) }
            }
            manager.updateAppWidget(id, views)
        }
    }

    companion object {
        /** Redessine les widgets posés, s'il y en a. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, SessionWidget::class.java))
            if (ids.isNotEmpty()) SessionWidget().onUpdate(context, manager, ids)
        }
    }
}
