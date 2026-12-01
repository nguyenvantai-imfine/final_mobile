package com.example.ck_mobile;

import android.app.Application;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.storage.FirebaseStorage;

/**
 * Configures Firebase Emulator endpoints only for an explicitly opted-in
 * Android debug build. Normal debug and all release builds keep their
 * configured Firebase endpoints.
 */
public final class TdtBankApplication extends Application {

    private static final String EMULATOR_HOST = "10.0.2.2";
    private static final String FUNCTIONS_REGION = "asia-southeast1";

    @Override
    public void onCreate() {
        super.onCreate();

        if (!BuildConfig.DEBUG || !BuildConfig.USE_FIREBASE_EMULATORS) {
            return;
        }

        // Configure every Firebase service used by the T33 Phase 2 flow
        // before an Activity obtains an SDK instance or makes a request.
        FirebaseAuth.getInstance().useEmulator(EMULATOR_HOST, 9099);
        FirebaseFirestore.getInstance().useEmulator(EMULATOR_HOST, 8080);
        FirebaseFunctions.getInstance(FUNCTIONS_REGION).useEmulator(EMULATOR_HOST, 5001);
        FirebaseStorage.getInstance().useEmulator(EMULATOR_HOST, 9199);
    }
}
