package com.gt.contactsync;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import java.text.DateFormat;
import java.util.Date;

public class MainActivity extends BaseActivity {
    private final ActivityResultLauncher<String> permission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) startSync();
                else show(R.id.status, "Contacts permission is needed to sync");
            });

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (FirebaseAuth.getInstance().getCurrentUser() == null) { openLogin(); return; }
        setContentView(R.layout.activity_main);
        findViewById(R.id.sync).setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                    == PackageManager.PERMISSION_GRANTED) startSync();
            else permission.launch(Manifest.permission.READ_CONTACTS);
        });
        findViewById(R.id.records).setOnClickListener(v -> open("records"));
        findViewById(R.id.contacts).setOnClickListener(v -> open("contacts"));
        findViewById(R.id.admin).setOnClickListener(v -> open("users"));
        findViewById(R.id.logout).setOnClickListener(v -> logout());
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData(SyncWorker.MANUAL)
                .observe(this, infos -> {
                    if (infos.isEmpty()) return;
                    WorkInfo info = infos.get(0);
                    WorkInfo.State s = info.getState();
                    busy(s == WorkInfo.State.RUNNING);
                    findViewById(R.id.sync).setEnabled(s.isFinished());
                    if (s == WorkInfo.State.RUNNING)
                        show(R.id.status, "Syncing " + info.getProgress().getInt("done", 0)
                                + " / " + info.getProgress().getInt("total", 0));
                    else if (s == WorkInfo.State.ENQUEUED) show(R.id.status, "Waiting for network");
                    else show(R.id.status, "Sync " + s.name().toLowerCase());
                    if (s.isFinished()) refresh();
                });
        SyncWorker.schedule(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (FirebaseAuth.getInstance().getCurrentUser() != null) refresh();
    }

    private void refresh() {
        userDoc().get().addOnSuccessListener(d -> {
            String role = "admin".equals(d.getString("role")) ? "Admin" : "User";
            show(R.id.role, "Role: " + role);
            findViewById(R.id.admin).setVisibility(role.equals("Admin") ? View.VISIBLE : View.GONE);
            Long last = d.getLong("lastSync");
            show(R.id.lastSync, "Last sync: " + (last == null ? "Never"
                    : DateFormat.getDateTimeInstance().format(new Date(last))));
        }).addOnFailureListener(e -> toast(e.getMessage()));
        userDoc().collection("contacts").get()
                .addOnSuccessListener(q -> show(R.id.count, "Total contacts: " + q.size()));
    }

    private void show(int id, String value) {
        ((TextView) findViewById(id)).setText(value);
    }

    private void open(String type) {
        startActivity(new Intent(this, ListActivity.class).putExtra("type", type));
    }

    private void startSync() {
        SyncWorker.syncNow(this);
    }

    private void logout() {
        busy(true);
        WorkManager.getInstance(this).cancelAllWork();
        userDoc().update("fcmToken", FieldValue.delete());
        FirebaseAuth.getInstance().signOut();
        openLogin();
    }
}
