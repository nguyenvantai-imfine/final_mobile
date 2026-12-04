package com.example.ck_mobile.ui.officer;

import android.app.Activity;
import android.content.Intent;
import android.view.View;

import androidx.annotation.IdRes;

import com.example.ck_mobile.R;

/** Shared navigation for the four Officer tabs shown in the approved dashboard layout. */
public final class OfficerNavigation {
    private OfficerNavigation() {}

    public static void bind(Activity activity) {
        bindClick(activity, R.id.nav_off_overview, OfficerMainActivity.class);
        bindClick(activity, R.id.nav_off_customers, OfficerCustomerManagementActivity.class);
        bindClick(activity, R.id.nav_off_rates, OfficerInterestRateActivity.class);
        bindClick(activity, R.id.nav_off_profile_shift, OfficerProfileActivity.class);
    }

    private static void bindClick(Activity activity, @IdRes int viewId,
                                  Class<? extends Activity> destination) {
        View tab = activity.findViewById(viewId);
        if (tab != null) {
            tab.setOnClickListener(v -> {
                if (activity.getClass().equals(destination)) return;
                Intent intent = new Intent(activity, destination);
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                activity.startActivity(intent);
            });
        }
    }
}
