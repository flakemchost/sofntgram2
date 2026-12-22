package com.sofnt.messenger.hide;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.widget.RemoteViews;

import org.telegram.messenger.R;
import org.telegram.ui.LaunchActivity;

/**
 * A one-cell widget that opens the app. With it the launcher icon can be removed:
 * the widget has no name and shows the picture of the disguise app (or the normal picture when hide mode is off).
 * It starts the main screen directly, so it works while the launcher icon is switched off.
 */
public class SofntLaunchWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            manager.updateAppWidget(id, build(context));
        }
    }

    static RemoteViews build(Context context) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.sofnt_widget);
        try {
            Bitmap icon = null;
            if (DisguiseManager.isEnabled()) {
                DisguiseManager.App app = DisguiseManager.current(context);
                if (app != null) {
                    icon = DisguiseManager.bitmap(DisguiseManager.icon(context, app), 192);
                }
            } else {
                icon = com.sofnt.messenger.appearance.PersonalIcon.picture(context);
            }
            if (icon != null) {
                views.setImageViewBitmap(R.id.sofnt_widget_icon, icon);
            } else {
                views.setImageViewResource(R.id.sofnt_widget_icon, R.mipmap.ic_launcher);
            }
        } catch (Throwable ignore) {
            // the layout keeps its default picture
        }
        Intent intent = new Intent(context, LaunchActivity.class);
        intent.setAction(Intent.ACTION_MAIN);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        PendingIntent pending = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.sofnt_widget_root, pending);
        views.setOnClickPendingIntent(R.id.sofnt_widget_icon, pending);
        return views;
    }
}
