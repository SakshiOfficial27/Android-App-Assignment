package com.gt.contactsync;

import androidx.annotation.NonNull;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.messaging.FirebaseMessagingService;

public class TokenService extends FirebaseMessagingService {
    static void store(String token) {
        if (FirebaseAuth.getInstance().getCurrentUser() != null)
            BaseActivity.userDoc().update("fcmToken", token);
    }

    @Override
    public void onNewToken(@NonNull String token) {
        store(token);
    }
}
