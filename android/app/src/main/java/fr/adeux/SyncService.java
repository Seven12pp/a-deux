package fr.adeux;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;
import java.util.Random;
import java.util.UUID;

/** Garde le widget à jour. Connecté seulement quand l'écran est allumé : rien ne tourne écran éteint. */
public class SyncService extends Service {
    static final String HOST = "broker.emqx.io";
    static final int PORT = 8883;
    private static volatile SyncService self;

    private Handler h;
    private final Random rnd = new Random();
    private volatile Mqtt mq;
    private volatile Crypt crypt;
    private volatile String cryptCode = "", seen;
    private volatile boolean screen, up;
    private int retry;
    private final Runnable connect = this::connect, reconcile = this::reconcile;

    private final BroadcastReceiver screenRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { setScreen(Intent.ACTION_SCREEN_ON.equals(i.getAction())); }
    };
    private final ConnectivityManager.NetworkCallback net = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network n) { h.post(() -> { retry = 0; if (!up) { drop(); connect(); } }); }
    };

    static void start(Context c) {
        if (self != null || Store.code(c).isEmpty() || DrawWidget.ids(c).length == 0) return;
        try { c.startForegroundService(new Intent(c, SyncService.class)); } catch (Exception ignored) { /* relancé à la prochaine ouverture */ }
    }

    /** Le dessin a changé sur ce téléphone. */
    static void changed(Context c) {
        SyncService s = self;
        if (s == null) start(c); else s.later(s.editing() ? 1500 : 50);
    }

    static void newCode(Context c) {
        SyncService s = self;
        if (s == null) start(c); else s.h.post(() -> { s.drop(); s.connect(); });
    }

    private boolean editing() { return MainActivity.visible; }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel("sync", "Synchronisation du widget", NotificationManager.IMPORTANCE_MIN);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        Notification n = new Notification.Builder(this, "sync").setSmallIcon(R.drawable.ic_pen).setContentTitle("Widget de dessin actif")
            .setContentIntent(PendingIntent.getActivity(this, 3, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE)).build();
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        HandlerThread t = new HandlerThread("sync");
        t.start();
        h = new Handler(t.getLooper());
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screenRx, f);
        getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(net);
        self = this;
        setScreen(getSystemService(PowerManager.class).isInteractive());
    }

    @Override public int onStartCommand(Intent i, int flags, int id) { return START_STICKY; }
    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onDestroy() {
        self = null;
        screen = false;
        unregisterReceiver(screenRx);
        getSystemService(ConnectivityManager.class).unregisterNetworkCallback(net);
        h.removeCallbacksAndMessages(null);
        drop();
        h.getLooper().quitSafely();
        super.onDestroy();
    }

    private void setScreen(boolean on) {
        screen = on;
        h.post(() -> { h.removeCallbacks(connect); if (on) { retry = 0; connect(); } else drop(); });
    }

    private void drop() {
        Mqtt m = mq;
        mq = null;
        up = false;
        if (m != null) m.close();
    }

    private void later(long ms) { h.removeCallbacks(reconcile); h.postDelayed(reconcile, ms); }

    private void connect() {
        h.removeCallbacks(connect);
        String code = Store.code(this);
        if (!screen || mq != null || code.isEmpty()) return;
        try { if (!code.equals(cryptCode)) { crypt = new Crypt(code); cryptCode = code; } } catch (Exception e) { return; }
        final Crypt k = crypt;
        final Mqtt m = mq = new Mqtt();
        seen = null;
        new Thread(() -> {
            try {
                m.run(HOST, PORT, true, "ad" + UUID.randomUUID().toString().replace("-", "").substring(0, 14), new String[]{k.base + "/s", k.base + "/l"}, new Mqtt.Listener() {
                    @Override public void up() { if (mq == m) { up = true; h.post(() -> retry = 0); later(2000); } }
                    @Override public void message(String t, byte[] d) {
                        if (mq != m) return;
                        try { incoming(t.endsWith("/s"), k.open(d)); } catch (Exception ignored) { /* message illisible */ }
                    }
                });
            } catch (Exception ignored) { /* on réessaie plus bas */ }
            h.post(() -> {
                if (mq != m) return;
                mq = null; up = false;
                if (screen) h.postDelayed(connect, Math.min(30000L, 1000L << Math.min(retry++, 5)));
            });
        }, "mqtt").start();
    }

    private void incoming(boolean state, String x) {
        if (state) {
            seen = x;
            if (Store.merge(this, x)) DrawWidget.refresh(this);
            if (!x.equals(Store.text(this))) later(600 + rnd.nextInt(900));
        } else if (Store.event(this, x)) {
            DrawWidget.refresh(this);
        }
    }

    private void reconcile() {
        Mqtt m = mq;
        if (m == null || !up) return;
        String s = Store.text(this);
        if (s.equals(seen) || (seen == null && s.equals("v1\nC0"))) return;
        try { m.publish(crypt.base + "/s", crypt.seal(s), true); } catch (Exception e) { m.close(); }
    }
}
