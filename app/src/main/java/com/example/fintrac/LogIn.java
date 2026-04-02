package com.example.fintrac;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class LogIn extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private SharedPreferences sharedPreferences;
    private static final String PREF_NAME = "LoginPrefs";
    private static final String KEY_FAILED_ATTEMPTS = "failed_attempts";
    private static final String KEY_LOCKOUT_TIME = "lockout_time";
    private static final int MAX_ATTEMPTS = 5;
    private static final long LOCKOUT_DURATION = 5 * 60 * 1000; // 5 minutes

    // OTP cooldown: 2 hours
    private static final long OTP_COOLDOWN_MILLIS = 2 * 60 * 60 * 1000;

    private EditText emailInput, passwordInput;
    private TextView forgotPasswordText, signUpText;

    private String generateOTP() {
        int randomPin = (int) (Math.random() * 900000) + 100000;
        return String.valueOf(randomPin);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SettingHelper.applyTheme(this);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_log_in);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        mAuth = FirebaseAuth.getInstance();
        sharedPreferences = getSharedPreferences(PREF_NAME, MODE_PRIVATE);

        initializeViews();
        setupClickListeners();
    }

    @Override
    protected void onStart() {
        super.onStart();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        // If user is logged in and has recent OTP verification (within cooldown), go to dashboard
        if (currentUser != null && isRecentOtpVerification()) {
            navigateToDashboard();
        } else if (currentUser != null) {
            // No recent verification, sign out to force OTP on next login
            mAuth.signOut();
        }
    }

    private boolean isRecentOtpVerification() {
        SharedPreferences otpPrefs = getSharedPreferences("OtpPrefs", MODE_PRIVATE);
        long verifiedTimestamp = otpPrefs.getLong("otp_timestamp_verified", 0);
        long currentTime = System.currentTimeMillis();
        return (currentTime - verifiedTimestamp) < OTP_COOLDOWN_MILLIS;
    }

    private void initializeViews() {
        emailInput = findViewById(R.id.email_input);
        passwordInput = findViewById(R.id.password_input);
        forgotPasswordText = findViewById(R.id.forgot_password_text);
        signUpText = findViewById(R.id.sign_up_text);
    }

    private void setupClickListeners() {
        TextView backButton = findViewById(R.id.back_button);
        if (backButton != null) {
            backButton.setOnClickListener(v -> finish());
        }

        if (forgotPasswordText != null) {
            forgotPasswordText.setOnClickListener(v -> showForgotPasswordDialog());
        }

        Button signInButton = findViewById(R.id.sign_in_button);
        if (signInButton != null) {
            signInButton.setOnClickListener(v -> loginUser());
        }

        if (signUpText != null) {
            signUpText.setOnClickListener(v -> {
                startActivity(new Intent(LogIn.this, sign_in.class));
                finish();
            });
        }
    }

    private void loginUser() {
        String email = emailInput.getText().toString().trim();
        String password = passwordInput.getText().toString().trim();

        if (!validateInputs(email, password)) {
            return;
        }

        // Check lockout
        long lockoutTime = sharedPreferences.getLong(KEY_LOCKOUT_TIME, 0);
        if (System.currentTimeMillis() < lockoutTime + LOCKOUT_DURATION) {
            long remaining = (lockoutTime + LOCKOUT_DURATION) - System.currentTimeMillis();
            long minutes = (remaining / 1000) / 60;
            long seconds = (remaining / 1000) % 60;
            Toast.makeText(this, "Account locked. Try again in " + minutes + "m " + seconds + "s.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        Button signInButton = findViewById(R.id.sign_in_button);
        signInButton.setEnabled(false);
        signInButton.setText("Authenticating...");

        mAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        // Reset failed attempts
                        sharedPreferences.edit().putInt(KEY_FAILED_ATTEMPTS, 0).apply();
                        sharedPreferences.edit().putLong(KEY_LOCKOUT_TIME, 0).apply();

                        // Check if OTP cooldown is still active
                        if (isRecentOtpVerification()) {
                            signInButton.setEnabled(true);
                            signInButton.setText("Sign In");
                            navigateToDashboard();
                            return;
                        }

                        // Generate OTP and send via email
                        String generatedOTP = generateOTP();
                        signInButton.setText("Sending OTP...");

                        EmailSender.sendOTPEmail(email, generatedOTP, new EmailSender.EmailCallback() {
                            @Override
                            public void onSuccess() {
                                runOnUiThread(() -> {
                                    signInButton.setEnabled(true);
                                    signInButton.setText("Sign In");

                                    // Start OtpVerificationActivity with the OTP and email
                                    Intent intent = new Intent(LogIn.this, OtpVerificationActivity.class);
                                    intent.putExtra("SENT_OTP", generatedOTP);
                                    intent.putExtra("USER_EMAIL", email);
                                    intent.putExtra("EXISTING_OTP", false);
                                    startActivity(intent);
                                    finish();
                                });
                            }

                            @Override
                            public void onFailure(String error) {
                                runOnUiThread(() -> {
                                    signInButton.setEnabled(true);
                                    signInButton.setText("Sign In");
                                    Toast.makeText(LogIn.this,
                                            "Failed to send OTP. Check your internet connection.",
                                            Toast.LENGTH_LONG).show();
                                    mAuth.signOut();
                                });
                            }
                        });
                    } else {
                        signInButton.setEnabled(true);
                        signInButton.setText("Sign In");

                        int attempts = sharedPreferences.getInt(KEY_FAILED_ATTEMPTS, 0) + 1;
                        sharedPreferences.edit().putInt(KEY_FAILED_ATTEMPTS, attempts).apply();

                        if (attempts >= MAX_ATTEMPTS) {
                            sharedPreferences.edit().putLong(KEY_LOCKOUT_TIME, System.currentTimeMillis()).apply();
                            Toast.makeText(LogIn.this,
                                    "Too many failed attempts. Account locked for 5 minutes.",
                                    Toast.LENGTH_LONG).show();
                        } else {
                            int left = MAX_ATTEMPTS - attempts;
                            String errorMsg = getFriendlyErrorMessage(task.getException());
                            Toast.makeText(LogIn.this, errorMsg + " (" + left + " attempts left)",
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
    }

    private boolean validateInputs(String email, String password) {
        if (email.isEmpty()) {
            emailInput.setError("Email is required");
            emailInput.requestFocus();
            return false;
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailInput.setError("Enter a valid email");
            emailInput.requestFocus();
            return false;
        }
        if (password.isEmpty()) {
            passwordInput.setError("Password is required");
            passwordInput.requestFocus();
            return false;
        }
        return true;
    }

    private String getFriendlyErrorMessage(Exception exception) {
        if (exception == null) return "Login failed";
        String msg = exception.getMessage();
        if (msg == null) return "Login failed";

        if (msg.contains("invalid login credentials") ||
                msg.contains("no user record") ||
                msg.contains("password is invalid") ||
                msg.contains("ERROR_WRONG_PASSWORD") ||
                msg.contains("ERROR_USER_NOT_FOUND")) {
            return "Invalid email or password";
        } else if (msg.contains("network error") || msg.contains("no internet")) {
            return "No internet connection";
        } else if (msg.contains("too many requests")) {
            return "Too many failed attempts. Try again later.";
        } else if (msg.contains("user disabled")) {
            return "This account has been disabled.";
        } else if (msg.contains("user-not-found")) {
            return "No account found with this email.";
        } else if (msg.contains("invalid-email")) {
            return "Invalid email format.";
        }
        return "Login failed: " + msg;
    }

    private void navigateToDashboard() {
        Intent intent = new Intent(LogIn.this, dashboard.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void showForgotPasswordDialog() {
        String email = emailInput.getText().toString().trim();
        if (email.isEmpty() || !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            Toast.makeText(this, "Please enter a valid email address", Toast.LENGTH_SHORT).show();
            emailInput.requestFocus();
            return;
        }

        Button signInButton = findViewById(R.id.sign_in_button);
        signInButton.setEnabled(false);
        signInButton.setText("Sending...");

        mAuth.sendPasswordResetEmail(email)
                .addOnCompleteListener(task -> {
                    signInButton.setEnabled(true);
                    signInButton.setText("Sign In");

                    if (task.isSuccessful()) {
                        Toast.makeText(LogIn.this,
                                "Password reset link sent to:\n" + email,
                                Toast.LENGTH_LONG).show();
                    } else {
                        String error = "Failed to send reset email";
                        if (task.getException() != null) {
                            String exMsg = task.getException().getMessage();
                            if (exMsg != null) {
                                if (exMsg.contains("user-not-found"))
                                    error = "No account found with this email";
                                else if (exMsg.contains("network error"))
                                    error = "Network error. Check your connection.";
                                else
                                    error = exMsg;
                            }
                        }
                        Toast.makeText(LogIn.this, error, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    @Override
    protected void onResume() {
        super.onResume();
        SettingHelper.applyTheme(this);

        Button signInButton = findViewById(R.id.sign_in_button);
        if (signInButton != null) {
            signInButton.setEnabled(true);
            signInButton.setText("Sign In");
        }
    }
}