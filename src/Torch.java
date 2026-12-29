package io.github.damienllado.snapkeymapper;

import android.content.Context;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.Looper;
import java.util.HashSet;
import java.util.Set;

/** Follows the real state of the flashlight, whoever turned it on. */
final class Torch {
    private static final Set<String> on = new HashSet<String>();
    private static boolean watching;

    private Torch() {
    }

    static synchronized void watch(Context context) {
        if (watching) return;
        try {
            context.getApplicationContext().getSystemService(CameraManager.class).registerTorchCallback(
                    new CameraManager.TorchCallback() {
                        @Override public void onTorchModeChanged(String id, boolean enabled) {
                            set(id, enabled);
                        }
                    }, new Handler(Looper.getMainLooper()));
            watching = true;
        } catch (RuntimeException ignored) {
        }
    }

    private static synchronized void set(String id, boolean enabled) {
        if (enabled) on.add(id); else on.remove(id);
    }

    private static synchronized boolean isOn(String id) {
        return on.contains(id);
    }

    static synchronized boolean lit() {
        return !on.isEmpty();
    }

    static void toggle(Context context) {
        watch(context);
        CameraManager cameras = context.getSystemService(CameraManager.class);
        try {
            for (String id : cameras.getCameraIdList()) {
                if (Boolean.TRUE.equals(cameras.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) {
                    cameras.setTorchMode(id, !isOn(id));
                    return;
                }
            }
        } catch (CameraAccessException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
        throw new Actions.Failed(R.string.fail_no_flash, null);
    }
}
