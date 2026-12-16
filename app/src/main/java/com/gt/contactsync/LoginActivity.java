package com.gt.contactsync;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;
import com.google.firebase.messaging.FirebaseMessaging;
import java.util.HashMap;
import java.util.Map;

public class LoginActivity extends BaseActivity {
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (auth.getCurrentUser() != null) { openHome(); return; } // saved session
        setContentView(R.layout.activity_login);
        findViewById(R.id.signIn).setOnClickListener(v -> signIn());
        findViewById(R.id.register).setOnClickListener(v -> register());
    }

    @Override
    boolean requiresAuth() {
        return false;
    }

    private String text(int id) {
        return ((EditText) findViewById(id)).getText().toString().trim();
    }

    private void signIn() {
        String id = text(R.id.login).toLowerCase(), password = text(R.id.password);
        if (id.isEmpty() || password.isEmpty()) { toast("Enter your login and password"); return; }
        loading(true);
        if (id.contains("@")) { signInWithEmail(id, password); return; }
        if (id.contains("/")) { fail("Invalid username"); return; }
        db.collection("usernames").document(id).get()
                .addOnSuccessListener(d -> {
                    if (d.exists()) signInWithEmail(d.getString("email"), password);
                    else fail("Wrong username or password");
                })
                .addOnFailureListener(e -> fail(e.getMessage()));
    }

    private void signInWithEmail(String email, String password) {
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(r -> { saveToken(); openHome(); })
                .addOnFailureListener(e -> fail(e.getMessage()));
    }

    private void register() {
        String email = text(R.id.login).toLowerCase(), password = text(R.id.password);
        String name = text(R.id.username).toLowerCase();
        if (!email.contains("@") || !name.matches("[a-z0-9_]{3,20}") || password.length() < 6) {
            toast("Need a valid email, username (3-20 letters, digits, _) and 6+ character password");
            return;
        }
        loading(true);
        auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(r -> createProfile(r.getUser(), name, email))
                .addOnFailureListener(e -> fail(e.getMessage()));
    }

    private void createProfile(FirebaseUser user, String name, String email) {
        Map<String, Object> profile = new HashMap<>();
        profile.put("username", name);
        profile.put("email", email);
        profile.put("role", "user");
        Map<String, Object> lookup = new HashMap<>();
        lookup.put("uid", user.getUid());
        lookup.put("email", email);
        WriteBatch batch = db.batch();
        batch.set(db.collection("users").document(user.getUid()), profile);
        batch.set(db.collection("usernames").document(name), lookup);
        batch.commit()
                .addOnSuccessListener(x -> { saveToken(); openHome(); })
                .addOnFailureListener(e -> user.delete()
                        .addOnCompleteListener(t -> fail("Username taken or network error")));
    }

    private void saveToken() {
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(TokenService::store);
    }

    private void openHome() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private void loading(boolean on) {
        busy(on);
        findViewById(R.id.signIn).setEnabled(!on);
        findViewById(R.id.register).setEnabled(!on);
    }

    private void fail(String message) {
        loading(false);
        toast(message);
    }
}
