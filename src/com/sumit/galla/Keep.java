package com.sumit.galla;

import android.app.*;
import android.content.*;
import android.os.*;

/** Keeps Galla awake. Android silences or freezes background apps that do not run a visible service like this one. */
public class Keep extends Service {
    static volatile boolean running;
    static void start(Context c) {
        if (running) { Link.listen(c); return; }
        try { c.startForegroundService(new Intent(c, Keep.class)); } catch (RuntimeException e) { Speaker.note(c, "Android blocked background start"); }
    }
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int f, int id) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("keep", "Galla is listening", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "keep").setSmallIcon(R.drawable.stat).setContentTitle("Galla is listening for payments").setOngoing(true).setShowWhen(false)
            .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE)).build();
        try { startForeground(1, n); running = true; Speaker.get(this); Link.listen(this); Link.flush(this); } catch (RuntimeException e) { stopSelf(); }
        return START_STICKY;
    }
    @Override public void onDestroy() { running = false; super.onDestroy(); }

    public static class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) { start(c); }
    }
}
