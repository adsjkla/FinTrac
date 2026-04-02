package com.example.fintrac;

import android.app.DatePickerDialog;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

public class EditProfileActivity extends AppCompatActivity {

    private ImageView ivProfilePicture;
    private ImageView btnBack;
    // FIX 1: Pinalitan ng TextView para iwas ClassCastException kung TextView ito sa XML
    private TextView tvChangePhoto;
    private EditText etFullName, etEmail, etBirthday, etOccupation;
    private Spinner spinnerGender;
    private MaterialButton btnSaveProfile;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private String currentUserId;

    private Uri selectedImageUri = null;
    private String selectedAvatarName = null;
    private boolean isDataChanged = false;

    private final ActivityResultLauncher<String> pickMedia =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    try {
                        InputStream is = getContentResolver().openInputStream(uri);
                        if (is != null) {
                            File profilePic = new File(getFilesDir(), "profile_pic_" + System.currentTimeMillis() + ".jpg");
                            OutputStream os = new FileOutputStream(profilePic);
                            byte[] buffer = new byte[1024];
                            int length;
                            while ((length = is.read(buffer)) > 0) {
                                os.write(buffer, 0, length);
                            }
                            os.flush();
                            os.close();
                            is.close();

                            selectedImageUri = Uri.fromFile(profilePic);
                            selectedAvatarName = null;

                            ivProfilePicture.setPadding(0, 0, 0, 0);
                            ivProfilePicture.setImageURI(selectedImageUri);
                            isDataChanged = true;
                        }
                    } catch (Exception e) {
                        Log.e("EditProfile", "Error processing image", e);
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // 1. I-apply ang Base Theme
        SettingHelper.applyTheme(this);

        // 2. I-APPLY ANG DYNAMIC COLOR THEME (Ito yung nawawala pre!)
        android.content.SharedPreferences prefs = getSharedPreferences("FinTracPrefs", android.content.Context.MODE_PRIVATE);
        String currentTheme = prefs.getString("selected_theme", "Ocean Blue"); // Default fallback

        // Make sure na accessible itong ThemeColorManager sa EditProfileActivity
        try {
            int themeColorResId = ThemeColorManager.getThemeColorResId(this, currentTheme);
            ThemeColorManager.applyThemeColor(this, themeColorResId);
        } catch (Exception e) {
            Log.e("EditProfile", "Theme setup error", e);
        }

        super.onCreate(savedInstanceState);

        // 3. Matinding Try-Catch para hindi lang mag-auto close kung may mali man sa XML
        try {
            setContentView(R.layout.activity_edit_profile);
        } catch (Exception e) {
            Toast.makeText(this, "UI Crash: Baka may maling View type o Theme ID sa XML", Toast.LENGTH_LONG).show();
            Log.e("EditProfileActivity", "CRASH SA SETCONTENTVIEW: ", e);
            finish();
            return;
        }

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        FirebaseUser currentUser = mAuth.getCurrentUser();

        if (currentUser != null) {
            currentUserId = currentUser.getUid();
        } else {
            Toast.makeText(this, "Error: Walang naka-login na user.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        initializeViews();
        setupBackNavigation();
        loadExistingProfile();
        setupClickListeners();
        setupTextWatchers();
    }

    private void initializeViews() {
        ivProfilePicture = findViewById(R.id.ivProfilePicture);
        tvChangePhoto = findViewById(R.id.tvChangePhoto);
        btnBack = findViewById(R.id.btnBack);
        etFullName = findViewById(R.id.etFullName);
        etEmail = findViewById(R.id.etEmail);
        etBirthday = findViewById(R.id.etBirthday);
        etOccupation = findViewById(R.id.etOccupation);
        spinnerGender = findViewById(R.id.spinnerGender);
        btnSaveProfile = findViewById(R.id.btnSaveProfile);

        setupGenderSpinner();
        setupDatePicker();
    }

    private void setupGenderSpinner() {
        String[] genders = {"Select Gender", "Male", "Female", "Non-binary", "Prefer not to say"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, genders);
        spinnerGender.setAdapter(adapter);
    }

    private void setupDatePicker() {
        etBirthday.setOnClickListener(v -> {
            final Calendar c = Calendar.getInstance();
            int year = c.get(Calendar.YEAR);
            int month = c.get(Calendar.MONTH);
            int day = c.get(Calendar.DAY_OF_MONTH);

            DatePickerDialog datePickerDialog = new DatePickerDialog(this,
                    (view, year1, monthOfYear, dayOfMonth) -> {
                        String date = (monthOfYear + 1) + "/" + dayOfMonth + "/" + year1;
                        etBirthday.setText(date);
                        isDataChanged = true;
                    }, year, month, day);
            datePickerDialog.show();
        });
    }

    private void setupClickListeners() {
        btnBack.setOnClickListener(v -> handleBackNavigationAction());
        tvChangePhoto.setOnClickListener(v -> showAvatarSelectionDialog());
        btnSaveProfile.setOnClickListener(v -> saveProfileChanges());
    }

    private void loadExistingProfile() {
        db.collection("users").document(currentUserId).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        etFullName.setText(doc.getString("fullName"));
                        etEmail.setText(doc.getString("email"));
                        etBirthday.setText(doc.getString("birthday"));
                        etOccupation.setText(doc.getString("occupation"));

                        String gender = doc.getString("gender");
                        if (gender != null && spinnerGender != null) {
                            ArrayAdapter myAdapter = (ArrayAdapter) spinnerGender.getAdapter();
                            int spinnerPosition = myAdapter.getPosition(gender);
                            // FIX: Siguraduhing valid ang position para iwas IndexOutOfBounds crash
                            if (spinnerPosition >= 0) {
                                spinnerGender.setSelection(spinnerPosition);
                            }
                        }

                        String savedUri = doc.getString("profileImageLocalUri");
                        String savedAvatar = doc.getString("profileAvatar");

                        if (savedUri != null && !savedUri.isEmpty()) {
                            ivProfilePicture.setPadding(0, 0, 0, 0);
                            ivProfilePicture.setImageURI(Uri.parse(savedUri));
                            selectedImageUri = Uri.parse(savedUri);
                        } else if (savedAvatar != null) {
                            int resId = getResources().getIdentifier(savedAvatar, "drawable", getPackageName());
                            if (resId != 0) {
                                ivProfilePicture.setPadding(0, 0, 0, 0);
                                ivProfilePicture.setImageResource(resId);
                                selectedAvatarName = savedAvatar;
                            }
                        }
                    }
                    isDataChanged = false;
                });
    }

    private void showAvatarSelectionDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.AppDialogTheme);
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_choose_avatar, null);
        builder.setView(dialogView);
        AlertDialog dialog = builder.create();

        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        MaterialButton btnGallery = dialogView.findViewById(R.id.btnChooseGallery);
        if (btnGallery != null) {
            btnGallery.setOnClickListener(v -> {
                pickMedia.launch("image/*");
                dialog.dismiss();
            });
        }

        int[] ids = {R.id.avatar1, R.id.avatar2, R.id.avatar3, R.id.avatar4, R.id.avatar5, R.id.avatar6, R.id.avatar7, R.id.avatar8, R.id.avatar9, R.id.avatar10, R.id.avatar11, R.id.avatar12, R.id.avatar13, R.id.avatar14, R.id.avatar15, R.id.avatar16, R.id.avatar18, R.id.avatar19, R.id.avatar20};
        String[] names = {"avatar_1", "avatar_2", "avatar_3", "avatar_4", "avatar_5", "avatar_6", "avatar_7", "avatar_8", "avatar_9", "avatar_10", "avatar_11", "avatar_12", "avatar_13", "avatar_14", "avatar_15", "avatar_16", "avatar_18", "avatar_19", "avatar_20"};

        for (int i = 0; i < ids.length; i++) {
            final String name = names[i];
            final int resId = getResources().getIdentifier(name, "drawable", getPackageName());
            ImageView view = dialogView.findViewById(ids[i]);
            if (view != null) {
                view.setOnClickListener(v -> {
                    ivProfilePicture.setPadding(0, 0, 0, 0);
                    ivProfilePicture.setImageResource(resId);
                    selectedAvatarName = name;
                    selectedImageUri = null;
                    isDataChanged = true;
                    dialog.dismiss();
                });
            }
        }
        dialog.show();
    }
    private void saveProfileChanges() {
        String name = etFullName.getText().toString().trim();
        if (name.isEmpty()) { etFullName.setError("Required"); return; }

        btnSaveProfile.setEnabled(false);
        btnSaveProfile.setText("Saving...");

        Map<String, Object> updates = new HashMap<>();
        updates.put("fullName", name);
        updates.put("birthday", etBirthday.getText().toString().trim());
        updates.put("occupation", etOccupation.getText().toString().trim());
        updates.put("gender", spinnerGender.getSelectedItem().toString());

        if (selectedAvatarName != null) {
            updates.put("profileAvatar", selectedAvatarName);
            updates.put("profileImageLocalUri", "");
        } else if (selectedImageUri != null) {
            updates.put("profileImageLocalUri", selectedImageUri.toString());
            updates.put("profileAvatar", "");
        }

        db.collection("users").document(currentUserId).update(updates)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Profile updated!", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    btnSaveProfile.setEnabled(true);
                    btnSaveProfile.setText("Save Changes");
                    Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void setupTextWatchers() {
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { isDataChanged = true; }
            @Override public void afterTextChanged(Editable s) {}
        };
        etFullName.addTextChangedListener(watcher);
        etOccupation.addTextChangedListener(watcher);
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { handleBackNavigationAction(); }
        });
    }

    private void handleBackNavigationAction() {
        if (isDataChanged) {
            new AlertDialog.Builder(this).setTitle("Discard changes?").setMessage("You have unsaved changes.")
                    .setPositiveButton("Discard", (d, w) -> finish()).setNegativeButton("Keep Editing", null).show();
        } else { finish(); }
    }
}