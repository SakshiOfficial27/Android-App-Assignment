package com.gt.contactsync;

import android.content.Intent;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;

/** Every protected screen extends this, so the auth check lives in one place. */
public abstract class BaseActivity extends AppCompatActivity {
    @Override
    protected void onStart() {
        super.onStart();
        if (requiresAuth() && FirebaseAuth.getInstance().getCurrentUser() == null) openLogin();
    }

    boolean requiresAuth() {
        return true;
    }

    static DocumentReference userDoc() {
        return FirebaseFirestore.getInstance().collection("users")
                .document(FirebaseAuth.getInstance().getUid());
    }

    void openLogin() {
        startActivity(new Intent(this, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    void busy(boolean on) {
        findViewById(R.id.progress).setVisibility(on ? View.VISIBLE : View.GONE);
    }

    void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
