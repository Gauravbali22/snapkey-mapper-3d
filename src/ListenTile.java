package io.github.damienllado.snapkeymapper;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** The tile of the quick settings: on, off, and on again when Android has taken the log away. */
public class ListenTile extends TileService {
    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    @Override public void onStartListening() {
        show(ListenService.works());
    }

    private void show(boolean on) {
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setSubtitle(getString(on ? R.string.tile_on : R.string.tile_off));
        tile.updateTile();
    }

    @SuppressWarnings("deprecation")
    @Override public void onClick() {
        if (ListenService.works()) {
            Prefs.pause(this);
            stopService(new Intent(this, ListenService.class));
            show(false);
            return;
        }
        // Only an app in front is given the log.
        Intent open = new Intent(this, MainActivity.class).putExtra("restart", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 1, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapse(open);
        }
    }
}
