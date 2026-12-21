package app.duemate.local;

import android.app.job.*;

public class Poll extends JobService {
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            try { Store.sync(this,null); }
            catch(Exception ignored) { /* Keep cached deadlines while the laptop is offline. */ }
            jobFinished(params,false);
        }).start();
        return true;
    }
    public boolean onStopJob(JobParameters params) { return false; }
}
