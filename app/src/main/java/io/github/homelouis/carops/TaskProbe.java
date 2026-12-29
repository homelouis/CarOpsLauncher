package io.github.homelouis.carops;

import android.app.Activity;
import android.os.Bundle;
import android.util.SparseArray;

import java.util.function.IntConsumer;

/** Invisible. Android numbers tasks in order, so one of these before and one after opening maps tells us the map's number. */
public class TaskProbe extends Activity {
    static final SparseArray<IntConsumer> FOUND = new SparseArray<>(); // By the number in the intent; each is used once.

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        int n = getIntent().getIntExtra("n", 0);
        IntConsumer f = FOUND.get(n);
        FOUND.remove(n);
        finish();
        if (f != null) f.accept(getTaskId());
    }
}
