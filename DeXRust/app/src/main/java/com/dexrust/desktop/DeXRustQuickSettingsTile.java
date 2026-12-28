package com.dexrust.desktop;

import android.content.Intent;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/**
 * Quick Settings tile for Android 10 (API 29).
 * The tile opens the DeXRust desktop; it does not invoke Samsung's
 * privileged, firmware-owned DeX mode.
 */
public class DeXRustQuickSettingsTile extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        Tile tile = getQsTile();
        if (tile != null) {
            tile.setLabel("DeXRust");
            tile.setSubtitle("Abrir escritorio");
            tile.setIcon(Icon.createWithResource(this, R.drawable.ic_dex_tile));
            tile.setState(Tile.STATE_INACTIVE);
            tile.updateTile();
        }
    }

    @Override
    public void onClick() {
        super.onClick();
        Intent launch = new Intent(this, SplashIntroActivity.class);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivityAndCollapse(launch);
    }
}
