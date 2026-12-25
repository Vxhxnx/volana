package io.github.vxhxnx.volana;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

/** Looks for comets once a day, when there is a network. */
public class FetchJob extends JobService {
    private static final int ID = 1, WEATHER = 2;

    /** Periodic weather, only while the weather is chosen. */
    static void scheduleWeather(Context context) {
        SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (p.getInt(Config.ABSENT, 0) != SkyState.MODE_WEATHER && !Forecast.wanted(context)) {
            scheduler.cancel(WEATHER);
            return;
        }
        long period = p.getInt(Config.WEATHER_EVERY, 0) == 1 ? 3600000L : 1800000L;
        JobInfo pending = scheduler.getPendingJob(WEATHER);
        if (pending != null && pending.getIntervalMillis() == period) return;
        scheduler.schedule(new JobInfo.Builder(WEATHER,
                new ComponentName(context, FetchJob.class))
                .setPeriodic(period)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build());
    }

    static void schedule(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler.getPendingJob(ID) != null) return;
        scheduler.schedule(new JobInfo.Builder(ID, new ComponentName(context, FetchJob.class))
                .setPeriodic(24 * 3600000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build());
    }

    @Override public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            if (params.getJobId() == WEATHER) {
                Weather.fetch(getApplicationContext());
                if (Forecast.wanted(getApplicationContext())) {
                    Forecast.refresh(getApplicationContext());
                }
            } else {
                Comets.fetch(getApplicationContext());
                Agenda.sync(getApplicationContext());
            }
            jobFinished(params, false);
        }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) { return true; }
}
