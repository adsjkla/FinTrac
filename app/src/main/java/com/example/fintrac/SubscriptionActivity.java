package com.example.fintrac;

import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class SubscriptionActivity extends AppCompatActivity {

    private ImageView btnBack;
    private Button btnGetPremiumStudent;
    private Button btnGetPremiumPro;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // I-apply ang themes mo bago i-set ang content view para mag-adapt sa Dark/Light mode
        SettingHelper.applyTheme(this);
        SettingHelper.applyThemeColor(this);

        setContentView(R.layout.activity_subscription);

        // Eto na yung mga bagong IDs natin mula sa XML
        btnBack = findViewById(R.id.btnBack);
        btnGetPremiumStudent = findViewById(R.id.btnGetPremiumStudent);
        btnGetPremiumPro = findViewById(R.id.btnGetPremiumPro);

        // Back button function
        btnBack.setOnClickListener(v -> onBackPressed());

        // Student Premium button function
        btnGetPremiumStudent.setOnClickListener(v -> {
            Toast.makeText(this, "Redirecting to Student Flow Plus Payment...", Toast.LENGTH_SHORT).show();
            // TODO: Dito natin ilalagay yung logic para sa GCash/Maya o Google Play Billing
        });

        // Professional Premium button function
        btnGetPremiumPro.setOnClickListener(v -> {
            Toast.makeText(this, "Redirecting to Professional Flow Payment...", Toast.LENGTH_SHORT).show();
            // TODO: Dito natin ilalagay yung logic para sa GCash/Maya o Google Play Billing
        });
    }
}