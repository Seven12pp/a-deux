package fr.adeux;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

public class DrawWidget extends AppWidgetProvider {
    static final String CLEAR = "fr.adeux.CLEAR";
    private static final long FRAME = 200; // au plus 5 images par seconde
    private static final Handler bg;
    private static boolean queued;
    private static long last;
    private static volatile long armedUntil;

    static {
        HandlerThread t = new HandlerThread("widget");
        t.start();
        bg = new Handler(t.getLooper());
    }

    static int[] ids(Context c) {
        return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, DrawWidget.class));
    }

    /** Regroupe les demandes : le widget n'est redessiné qu'une fois par période. */
    static synchronized void refresh(Context ctx) {
        if (queued) return;
        queued = true;
        Context c = ctx.getApplicationContext();
        bg.postDelayed(() -> {
            synchronized (DrawWidget.class) { queued = false; last = SystemClock.uptimeMillis(); }
            render(c);
        }, Math.max(0, last + FRAME - SystemClock.uptimeMillis()));
    }

    private static void render(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        float dp = c.getResources().getDisplayMetrics().density;
        java.util.List<Doc.Stroke> strokes = Store.visible(c);
        boolean armed = SystemClock.uptimeMillis() < armedUntil;
        for (int id : ids(c)) {
            Bundle o = m.getAppWidgetOptions(id);
            int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300), h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 300);
            int side = Math.max(110, Math.min(w > 0 ? w : 300, h > 0 ? h : 300));
            int n = Math.min(1080, Math.round(side * dp));
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
            v.setImageViewBitmap(R.id.card, Render.card(strokes, n, dp * n / Math.round(side * dp)));
            v.setViewVisibility(R.id.clear, strokes.isEmpty() ? View.GONE : View.VISIBLE);
            v.setTextViewText(R.id.clear, armed ? "Effacer ?" : "\u2715");
            v.setInt(R.id.clear, "setBackgroundResource", armed ? R.drawable.pill_red : R.drawable.pill);
            int f = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            Intent open = new Intent(c, MainActivity.class).setAction("draw").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            // MUTABLE : c'est le lanceur qui ajoute la position du widget (sourceBounds)
            v.setOnClickPendingIntent(R.id.card, PendingIntent.getActivity(c, 1, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));
            v.setOnClickPendingIntent(R.id.clear, PendingIntent.getBroadcast(c, 2, new Intent(c, DrawWidget.class).setAction(CLEAR), f));
            m.updateAppWidget(id, v);
        }
    }

    @Override public void onReceive(Context c, Intent i) {
        if (!CLEAR.equals(i.getAction())) { super.onReceive(c, i); return; }
        long now = SystemClock.uptimeMillis();
        if (now < armedUntil) {
            armedUntil = 0;
            if (Store.clear(c)) SyncService.changed(c);
        } else {
            armedUntil = now + 3000;
            Context a = c.getApplicationContext();
            bg.postDelayed(() -> refresh(a), 3050);
        }
        refresh(c);
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refresh(c); SyncService.start(c); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { refresh(c); }
    @Override public void onDisabled(Context c) { c.stopService(new Intent(c, SyncService.class)); }
}
