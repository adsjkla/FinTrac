package com.example.fintrac;

import android.os.Bundle;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;

// BAGO: Nag-e-extend na siya sa BaseActivity
public class dashboard extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        BottomNavigationView bottomNavigationView = findViewById(R.id.bottom_navigation);

        if (bottomNavigationView != null) {
            // This is the definitive fix to show your original icon colors.
            bottomNavigationView.setItemIconTintList(null);

            // Listener for bottom navigation
            bottomNavigationView.setOnItemSelectedListener(item -> {
                Fragment selectedFragment = null;

                int itemId = item.getItemId();
                if (itemId == R.id.navigation_home) {
                    selectedFragment = new HomeFragment();
                } else if (itemId == R.id.navigation_jars) {
                    selectedFragment = new JarsFragment();
                } else if (itemId == R.id.navigation_bills) {
                    selectedFragment = new Bills();
                } else if (itemId == R.id.navigation_challenges) {
                    selectedFragment = new Challenge();
                } else if (itemId == R.id.navigation_history) {
                    selectedFragment = new history();
                } else if (itemId == R.id.navigation_settings) {
                    selectedFragment = new settings();
                }

                if (selectedFragment != null) {
                    loadFragment(selectedFragment);
                    return true;
                } else {
                    showToast(getString(R.string.fragment_not_found));
                    return false;
                }
            });
        }

        // Load default fragment (Home)
        if (savedInstanceState == null) {
            loadFragment(new HomeFragment());
        }
    }

    private void loadFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}