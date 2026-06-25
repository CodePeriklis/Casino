package com.example.myfrouta.manager.ui;

import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import com.example.myfrouta.manager.service.ManagerService;
import com.example.myfrouta.manager.util.Constants;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shared base for all manager screens.
 *
 * Provides one ManagerService instance and a tiny background-execution helper so that
 * no Activity ever does network work on the UI thread, and no Activity contains socket
 * code. Subclasses just call: runAsync(() -> managerService.removeGame(name), (res, err) -> ...).
 */
public abstract class BaseManagerActivity extends AppCompatActivity {

    protected ManagerService managerService;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(android.os.Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        managerService = new ManagerService(Constants.MASTER_HOST, Constants.MASTER_PORT);
    }

    /** Runs in background, then delivers the result (or error) back on the main thread. */
    protected interface Background<T> {
        T run() throws Exception;
    }

    protected interface Ui<T> {
        void onResult(T result, Exception error);
    }

    protected <T> void runAsync(final Background<T> background, final Ui<T> ui) {
        executor.execute(() -> {
            T result = null;
            Exception error = null;
            try {
                result = background.run();
            } catch (Exception e) {
                error = e;
            }
            final T finalResult = result;
            final Exception finalError = error;
            mainHandler.post(() -> ui.onResult(finalResult, finalError));
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
