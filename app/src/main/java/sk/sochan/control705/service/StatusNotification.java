package sk.sochan.control705.service;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;

import sk.sochan.control705.R;
import sk.sochan.control705.ui.MainActivity;

/** The ongoing notification that keeps the service in the foreground. */
final class StatusNotification {

    private static final String CHANNEL = "radio";
    private static final int ID = 1;

    private final Service service;
    private final NotificationManager manager;

    StatusNotification(Service service) {
        this.service = service;
        this.manager = service.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                service.getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW));
    }

    void startForeground(String text) {
        int types = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                | ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
        // The microphone type keeps TX audio working with the screen off; it needs the permission
        if (Build.VERSION.SDK_INT >= 30 && service.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            types |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        }
        service.startForeground(ID, build(text), types);
    }

    void update(String text) {
        manager.notify(ID, build(text));
    }

    private Notification build(String text) {
        PendingIntent open = PendingIntent.getActivity(service, 0,
                new Intent(service, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(service, 1,
                new Intent(service, RadioService.class).setAction(RadioService.ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(service, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_radio)
                .setContentTitle(service.getString(R.string.app_name))
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, service.getString(R.string.disconnect), stop).build())
                .build();
    }
}
