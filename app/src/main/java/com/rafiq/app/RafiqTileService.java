package com.rafiq.app;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** زرار رفيق في الإشعارات السريعة: دوسة واحدة تفتح رفيق ويسمع على طول. */
public class RafiqTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        update();
    }

    private void update() {
        try {
            Tile t = getQsTile();
            if (t == null) return;
            t.setState(Tile.STATE_INACTIVE);
            t.setLabel(getString(R.string.app_name));
            if (Build.VERSION.SDK_INT >= 29) {
                t.setSubtitle(RafiqService.running ? "جاهز" : "دوس");
            }
            t.updateTile();
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onClick() {
        super.onClick();
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        i.putExtra(MainActivity.EXTRA_AUTO_LISTEN, true);
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                PendingIntent pi = PendingIntent.getActivity(this, 3, i,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                startActivityAndCollapse(pi);
            } else {
                startActivityAndCollapse(i);
            }
        } catch (Exception ignored) {
        }
        update();
    }
}
