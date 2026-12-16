package com.gt.contactsync;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.telephony.PhoneNumberUtils;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.work.*;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class SyncWorker extends Worker {
    static final String MANUAL = "manualSync";

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    private static Constraints online() {
        return new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
    }

    static void syncNow(Context c) {
        WorkManager.getInstance(c).enqueueUniqueWork(MANUAL, ExistingWorkPolicy.REPLACE,
                new OneTimeWorkRequest.Builder(SyncWorker.class).setConstraints(online()).build());
    }

    /** 15 minutes is the shortest interval Android allows for periodic work. */
    static void schedule(Context c) {
        WorkManager.getInstance(c).enqueueUniquePeriodicWork("autoSync",
                ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(SyncWorker.class, 15, TimeUnit.MINUTES)
                        .setConstraints(online()).build());
    }

    @NonNull
    @Override
    public Result doWork() {
        if (FirebaseAuth.getInstance().getCurrentUser() == null
                || ContextCompat.checkSelfPermission(getApplicationContext(),
                Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            return Result.failure();
        try {
            DocumentReference user = BaseActivity.userDoc();
            List<Map.Entry<String, Map<String, Object>>> items =
                    new ArrayList<>(readContacts().entrySet());
            int total = items.size();
            for (int start = 0; start < total; start += 400) { // batch limit is 500
                if (isStopped()) return Result.failure();
                int end = Math.min(start + 400, total);
                WriteBatch batch = FirebaseFirestore.getInstance().batch();
                for (Map.Entry<String, Map<String, Object>> item : items.subList(start, end))
                    batch.set(user.collection("contacts").document(item.getKey()), item.getValue());
                Tasks.await(batch.commit(), 60, TimeUnit.SECONDS);
                setProgressAsync(new Data.Builder().putInt("done", end).putInt("total", total).build());
            }
            Tasks.await(user.update("lastSync", System.currentTimeMillis()), 60, TimeUnit.SECONDS);
            return Result.success();
        } catch (Exception e) {
            return getRunAttemptCount() < 3 ? Result.retry() : Result.failure();
        }
    }

    /** Keyed by normalised number, which is also the document id: no duplicates on re-sync. */
    private Map<String, Map<String, Object>> readContacts() {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        String country = Locale.getDefault().getCountry();
        try (Cursor c = getApplicationContext().getContentResolver().query(Phone.CONTENT_URI,
                new String[]{Phone.DISPLAY_NAME, Phone.NUMBER}, null, null, null)) {
            if (c == null) throw new IllegalStateException("Cannot read contacts");
            while (c.moveToNext()) {
                String number = c.getString(1);
                if (number == null) continue;
                String key = PhoneNumberUtils.formatNumberToE164(number, country);
                if (key == null) key = number.replaceAll("[^0-9+]", "");
                if (key.isEmpty()) continue;
                Map<String, Object> data = new HashMap<>();
                data.put("title", c.getString(0) == null ? key : c.getString(0));
                data.put("details", number);
                result.put(key, data);
            }
        }
        return result;
    }
}
