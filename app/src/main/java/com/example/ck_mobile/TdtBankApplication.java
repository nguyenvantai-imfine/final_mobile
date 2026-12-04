package com.example.ck_mobile;

import android.app.Application;
import android.util.Log;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * Initializes the Firebase SDK against the project configured by
 * app/google-services.json. The Android application intentionally has no
 * Firebase Emulator endpoint configuration: Auth and Cloud Firestore always
 * use the real Firebase project backend.
 */
public final class TdtBankApplication extends Application {

    private static final String TAG = "TdtBankApplication";
    private static final String EXPECTED_FIREBASE_PROJECT_ID = "ebank-final";

    @Override
    public void onCreate() {
        super.onCreate();

        FirebaseApp firebaseApp = FirebaseApp.getInstance();
        String projectId = firebaseApp.getOptions().getProjectId();

        if (!EXPECTED_FIREBASE_PROJECT_ID.equals(projectId)) {
            throw new IllegalStateException(
                    "Firebase project mismatch. Expected "
                            + EXPECTED_FIREBASE_PROJECT_ID
                            + " but app/google-services.json configures "
                            + projectId
                            + "."
            );
        }

        // Firebase SDK default endpoints are the production Firebase services.
        // Do not call useEmulator() for Auth, Cloud Firestore, Storage or Functions.
        FirebaseAuth.getInstance(firebaseApp);
        FirebaseFirestore.getInstance(firebaseApp);

        Log.i(TAG, "Firebase project configured: " + projectId
                + "; Android uses the live Firebase backend.");
    }
}
