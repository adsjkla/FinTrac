package com.example.fintrac;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import java.util.Date;
import java.util.concurrent.TimeUnit;

public class OtpVerificationActivity extends BaseActivity {

    private String sentOtp;
    private String userEmail;
    private TextView tvResendOtp;
    private boolean isExistingOtp;

    // Palitan mo yung 5 days, gawin mong 2 hours para parehas sa LogIn
    private static final long OTP_VALIDITY_PERIOD = 2 * 60 * 60 * 1000; // 2 hours
    private static final String PREF_NAME = "OtpPrefs";
    private static final String KEY_OTP = "stored_otp";
    private static final String KEY_EMAIL = "otp_email";
    private static final String KEY_TIMESTAMP = "otp_timestamp";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_otp_verification);

        sentOtp = getIntent().getStringExtra("SENT_OTP");
        userEmail = getIntent().getStringExtra("USER_EMAIL");
        isExistingOtp = getIntent().getBooleanExtra("EXISTING_OTP", false);

        EditText etOtp = findViewById(R.id.et_otp_input);
        Button btnVerify = findViewById(R.id.btn_verify_otp);
        tvResendOtp = findViewById(R.id.tv_resend_otp);

        if (isExistingOtp) {
            if (!isOtpStillValid()) {
                Toast.makeText(this, R.string.otp_expired_request_new, Toast.LENGTH_LONG).show();
                btnVerify.setEnabled(false);
                tvResendOtp.setEnabled(true);
                tvResendOtp.setText(R.string.resend);
            } else {
                long daysLeft = getDaysLeft();
                if (daysLeft > 0) {
                    String message = getString(R.string.otp_valid_for_days, daysLeft);
                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                }
            }
        } else {
            storeOtpData(sentOtp, userEmail);
        }

        btnVerify.setOnClickListener(v -> {
            String enteredOtp = etOtp.getText().toString().trim();

            if (isOtpStillValid()) {
                if (enteredOtp.equals(sentOtp)) {
                    Toast.makeText(this, R.string.verification_successful, Toast.LENGTH_SHORT).show();
                    markEmailAsVerified(userEmail);
                    navigateToDashboard();
                } else {
                    etOtp.setError(getString(R.string.invalid_otp_code));
                    Toast.makeText(this, R.string.incorrect_otp_code, Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(this, R.string.otp_expired_request_new, Toast.LENGTH_LONG).show();
                tvResendOtp.setEnabled(true);
                tvResendOtp.setText(R.string.resend);
            }
        });

        tvResendOtp.setOnClickListener(v -> resendNewOtp());
        startResendCooldown();
    }

    private void navigateToDashboard() {
        Intent intent = new Intent(this, dashboard.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private boolean isEmailVerified() {
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        String verifiedEmail = prefs.getString(KEY_EMAIL + "_verified", "");
        long verifiedTimestamp = prefs.getLong(KEY_TIMESTAMP + "_verified", 0);
        long currentTime = new Date().getTime();

        return verifiedEmail.equals(userEmail) &&
                verifiedTimestamp > 0 &&
                (currentTime - verifiedTimestamp) < OTP_VALIDITY_PERIOD;
    }

    private void markEmailAsVerified(String email) {
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString(KEY_EMAIL + "_verified", email);
        editor.putLong(KEY_TIMESTAMP + "_verified", new Date().getTime());
        editor.apply();
    }

    private void storeOtpData(String otp, String email) {
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString(KEY_OTP, otp);
        editor.putString(KEY_EMAIL, email);
        editor.putLong(KEY_TIMESTAMP, new Date().getTime());
        editor.apply();
    }

    private boolean isOtpStillValid() {
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        long storedTimestamp = prefs.getLong(KEY_TIMESTAMP, 0);
        String storedOtp = prefs.getString(KEY_OTP, "");
        String storedEmail = prefs.getString(KEY_EMAIL, "");

        long currentTime = new Date().getTime();

        return storedTimestamp > 0 &&
                (currentTime - storedTimestamp) < OTP_VALIDITY_PERIOD &&
                storedOtp.equals(sentOtp) &&
                storedEmail.equals(userEmail);
    }

    private long getDaysLeft() {
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        long storedTimestamp = prefs.getLong(KEY_TIMESTAMP, 0);

        if (storedTimestamp == 0) return 0;

        long currentTime = new Date().getTime();
        long expiryTime = storedTimestamp + OTP_VALIDITY_PERIOD;
        long timeLeft = expiryTime - currentTime;

        if (timeLeft <= 0) return 0;

        return TimeUnit.MILLISECONDS.toDays(timeLeft) + 1;
    }

    private void resendNewOtp() {
        tvResendOtp.setEnabled(false);
        tvResendOtp.setText(R.string.sending);

        int randomPin = (int) (Math.random() * 900000) + 100000;
        String newOtpCode = String.valueOf(randomPin);

        // ✅ Fixed: use anonymous EmailCallback instead of lambdas
        EmailSender.sendOTPEmail(userEmail, newOtpCode, new EmailSender.EmailCallback() {
            @Override
            public void onSuccess() {
                runOnUiThread(() -> {
                    storeOtpData(newOtpCode, userEmail);
                    sentOtp = newOtpCode;
                    Button btnVerify = findViewById(R.id.btn_verify_otp);
                    if (btnVerify != null) {
                        btnVerify.setEnabled(true);
                    }
                    Toast.makeText(OtpVerificationActivity.this,
                            R.string.new_otp_sent_expires_5_days, Toast.LENGTH_LONG).show();
                    startResendCooldown();
                });
            }

            @Override
            public void onFailure(String error) {
                runOnUiThread(() -> {
                    Toast.makeText(OtpVerificationActivity.this,
                            R.string.failed_send_otp_check_internet, Toast.LENGTH_LONG).show();
                    tvResendOtp.setEnabled(true);
                    tvResendOtp.setText(R.string.resend);
                });
            }
        });
    }

    private void startResendCooldown() {
        tvResendOtp.setEnabled(false);

        new CountDownTimer(60000, 1000) {
            public void onTick(long millisUntilFinished) {
                String resendText = getString(R.string.resend_in_seconds, millisUntilFinished / 1000);
                tvResendOtp.setText(resendText);
                // ✅ Fixed deprecated getColor()
                tvResendOtp.setTextColor(ContextCompat.getColor(OtpVerificationActivity.this, R.color.gray));
            }

            public void onFinish() {
                tvResendOtp.setEnabled(true);
                tvResendOtp.setText(R.string.resend);
                tvResendOtp.setTextColor(ContextCompat.getColor(OtpVerificationActivity.this, R.color.blue));
            }
        }.start();
    }
}