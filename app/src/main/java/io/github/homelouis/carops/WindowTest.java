package io.github.homelouis.carops;

import android.app.Activity;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.View;

/**
 * A plain window of our own, shown for a moment where the map is going to be. What a unit says about window mode and what it does can
 * differ, and Android remembers the size of a window for good, so we would rather find out with this than with the driver's map app.
 */
public class WindowTest extends Activity {
    /** at is null when something else came up first. */
    interface Seen { void seen(boolean window, Rect at); }
    static Seen report; // Used once.

    private static void tell(boolean window, Rect at) {
        Seen r = report;
        report = null;
        if (r != null) r.seen(window, at);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        overridePendingTransition(0, 0);
        getWindow().setBackgroundDrawable(new ColorDrawable(getIntent().getIntExtra("color", 0xFF14191D)));
        View v = new View(this);
        setContentView(v);
        v.postDelayed(() -> { // Some units move or resize a window just after it opens.
            if (isFinishing()) return;
            View all = getWindow().getDecorView();
            int[] p = new int[2];
            all.getLocationOnScreen(p);
            Rect at = new Rect(p[0], p[1], p[0] + all.getWidth(), p[1] + all.getHeight());
            boolean window = isInMultiWindowMode();
            finishAndRemoveTask();
            overridePendingTransition(0, 0);
            tell(window, at);
        }, 350);
    }

    @Override protected void onStop() {
        super.onStop();
        if (isFinishing()) return;
        finishAndRemoveTask(); // Never stay behind.
        tell(false, null);
    }
}
