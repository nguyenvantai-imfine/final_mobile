package com.example.ck_mobile.ui.customer;

import android.app.Activity;
import android.content.Intent;
import android.view.View;

import androidx.annotation.IdRes;

import com.example.ck_mobile.R;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/** Shared navigation for the five Customer tabs. */
public final class CustomerNavigation {
    private CustomerNavigation() {}

    public static void bind(Activity activity) {
        bindClick(activity, R.id.nav_cust_home, CustomerMainActivity.class);
        bindClick(activity, R.id.nav_cust_accounts, CustomerAccountsActivity.class);
        bindClick(activity, R.id.nav_cust_utilities, CustomerUtilitiesActivity.class);
        bindClick(activity, R.id.nav_cust_map, CustomerBranchMapActivity.class);
        bindClick(activity, R.id.nav_cust_profile, CustomerProfileActivity.class);

        // Some existing layouts use shorter IDs for the same five destinations.
        bindClick(activity, R.id.nav_home, CustomerMainActivity.class);
        bindClick(activity, R.id.nav_account, CustomerAccountsActivity.class);
        bindClick(activity, R.id.nav_utilities, CustomerUtilitiesActivity.class);
        bindClick(activity, R.id.nav_map, CustomerBranchMapActivity.class);
        bindClick(activity, R.id.nav_profile, CustomerProfileActivity.class);

        bindMenu(activity, R.id.bottom_navigation);
        bindMenu(activity, R.id.bottom_nav);
    }

    private static void bindClick(Activity activity, @IdRes int viewId,
                                  Class<? extends Activity> destination) {
        View tab = activity.findViewById(viewId);
        if (tab != null) tab.setOnClickListener(v -> navigate(activity, destination));
    }

    private static void bindMenu(Activity activity, @IdRes int viewId) {
        View view = activity.findViewById(viewId);
        if (!(view instanceof BottomNavigationView)) return;

        BottomNavigationView navigation = (BottomNavigationView) view;
        navigation.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_cust_home) navigate(activity, CustomerMainActivity.class);
            else if (id == R.id.nav_cust_accounts) navigate(activity, CustomerAccountsActivity.class);
            else if (id == R.id.nav_cust_utilities) navigate(activity, CustomerUtilitiesActivity.class);
            else if (id == R.id.nav_cust_map) navigate(activity, CustomerBranchMapActivity.class);
            else if (id == R.id.nav_cust_profile) navigate(activity, CustomerProfileActivity.class);
            else return false;
            return true;
        });
    }

    private static void navigate(Activity current, Class<? extends Activity> destination) {
        if (current.getClass().equals(destination)) return;
        Intent intent = new Intent(current, destination);
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        current.startActivity(intent);
    }
}
