package com.example.appdt.utils;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shared background I/O pool and main-thread dispatcher for lightweight UI work. */
public final class AppExecutors {
    private static final ExecutorService IO = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private AppExecutors() { }

    public static void io(Runnable task) {
        IO.execute(task);
    }

    public static void postMain(Runnable task) {
        MAIN.post(task);
    }
}
