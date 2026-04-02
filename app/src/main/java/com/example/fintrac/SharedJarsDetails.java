package com.example.fintrac;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class SharedJarsDetails extends AppCompatActivity {

    private String jarId;
    private String jarName;
    private double totalSaved;
    private double totalGoal;
    private String iconName;
    private int color;
    private String jarType;

    // Bagong variables para sa Fair Share at Creator Logic
    private String jarCreatorId;
    private int participantCount = 1;

    private double myContribution = 0.0;
    private final List<JarTransaction> transactionList = new ArrayList<>();
    private Map<String, String> userNamesCache = new HashMap<>();

    private TextView totalSavedView, totalGoalView, progressPercentage, jarTypeView;
    private TextView progressSuggestionText;
    private LinearProgressIndicator progressBar;
    private LinearLayout participantsContainer;
    private RecyclerView transactionsRecyclerView;
    private TransactionAdapter transactionAdapter;
    private MaterialButton viewActivityButton, inviteButton, addMoneyButton;
    private MaterialCardView jarTypeCard;

    private JarFirestoreManager firestoreManager;
    private FirebaseAuth mAuth;
    private FirebaseUser currentUser;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SettingHelper.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_shared_jars_details);

        firestoreManager = new JarFirestoreManager();
        mAuth = FirebaseAuth.getInstance();
        currentUser = mAuth.getCurrentUser();
        db = FirebaseFirestore.getInstance();

        Intent intent = getIntent();
        if (intent != null) {
            jarId = intent.getStringExtra("JAR_ID");
            jarName = intent.getStringExtra("JAR_NAME");
            totalSaved = intent.getDoubleExtra("JAR_SAVED", 0.0);
            totalGoal = intent.getDoubleExtra("JAR_GOAL", 0.0);
            iconName = intent.getStringExtra("ICON_NAME");
            color = intent.getIntExtra("COLOR", 0xFFF44336);
            jarType = intent.getStringExtra("JAR_TYPE");
        }

        initViews();
        setupUI();
        setupClickListeners();

        loadJarDetails();
        loadTransactions();
    }

    private void initViews() {
        totalSavedView = findViewById(R.id.total_saved);
        totalGoalView = findViewById(R.id.total_goal);
        progressPercentage = findViewById(R.id.progress_percentage);
        progressBar = findViewById(R.id.progress_bar);
        participantsContainer = findViewById(R.id.participants_container);
        jarTypeView = findViewById(R.id.jar_type);
        viewActivityButton = findViewById(R.id.view_activity_button);
        inviteButton = findViewById(R.id.invite_button);
        addMoneyButton = findViewById(R.id.add_money_button);
        progressSuggestionText = findViewById(R.id.progress_suggestion_text);

        if (jarTypeView != null) {
            jarTypeCard = (MaterialCardView) jarTypeView.getParent();
        }

        if (participantsContainer != null) {
            participantsContainer.removeAllViews();
        }

        transactionsRecyclerView = findViewById(R.id.transactions_recycler_view);
        if (transactionsRecyclerView != null) {
            transactionsRecyclerView.setLayoutManager(new LinearLayoutManager(this));
            transactionAdapter = new TransactionAdapter(transactionList);
            transactionsRecyclerView.setAdapter(transactionAdapter);
            transactionsRecyclerView.setVisibility(View.VISIBLE);
        }
    }

    private void setupUI() {
        TextView jarTitle = findViewById(R.id.jar_title);
        ImageView jarIcon = findViewById(R.id.jar_icon);

        if (jarTitle != null) jarTitle.setText(jarName != null ? jarName : "Shared Jar");
        if (jarIcon != null) {
            jarIcon.setImageResource(getIconResourceId(iconName));
            jarIcon.setBackgroundTintList(ColorStateList.valueOf(color));
            jarIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.white)));
        }

        if (jarTypeView != null) {
            jarTypeView.setText(jarType != null ? jarType : "Shared");
        }

        updateMainDisplay();
    }

    private void loadJarDetails() {
        if (jarId == null) return;

        firestoreManager.getJarById(jarId, new JarFirestoreManager.FirestoreCallback<JarFirestoreModel>() {
            @Override
            public void onSuccess(JarFirestoreModel jar) {
                if (jar != null) {
                    totalSaved = jar.getSavedAmount();
                    totalGoal = jar.getGoalAmount();
                    jarName = jar.getName();
                    jarType = jar.getType();

                    jarCreatorId = jar.getCreatedBy();

                    if (currentUser != null) {
                        Map<String, Double> contributions = jar.getParticipantContributions();
                        if (contributions != null) {
                            Double contribution = contributions.get(currentUser.getUid());
                            myContribution = contribution != null ? contribution : 0.0;
                        }
                    }

                    updateMainDisplay();
                    loadParticipants(jar);
                }
            }

            @Override
            public void onFailure(Exception e) {
                Toast.makeText(SharedJarsDetails.this,
                        "Error loading jar: " + e.getMessage(),
                        Toast.LENGTH_SHORT).show();
                Log.e("SharedJarsDetails", "Error loading jar", e);
            }
        });
    }

    private void loadTransactions() {
        if (jarId == null) return;

        firestoreManager.getTransactions(jarId, new JarFirestoreManager.FirestoreCallback<List<JarTransaction>>() {
            @Override
            public void onSuccess(List<JarTransaction> transactions) {
                transactionList.clear();
                transactionList.addAll(transactions);

                loadUserNamesForTransactions();
            }

            @Override
            public void onFailure(Exception e) {
                Log.e("SharedJarsDetails", "Error loading transactions", e);
            }
        });
    }

    private void loadUserNamesForTransactions() {
        List<String> userIds = new ArrayList<>();
        for (JarTransaction transaction : transactionList) {
            String userId = transaction.getUserId();
            if (!userIds.contains(userId) && !userNamesCache.containsKey(userId)) {
                userIds.add(userId);
            }
        }

        if (userIds.isEmpty()) {
            if (transactionAdapter != null) {
                transactionAdapter.notifyDataSetChanged();
            }
            return;
        }

        for (String userId : userIds) {
            db.collection("users").document(userId).get()
                    .addOnSuccessListener(documentSnapshot -> {
                        if (documentSnapshot.exists()) {
                            String userName = getUserDisplayName(documentSnapshot);
                            userNamesCache.put(userId, userName);
                        } else {
                            userNamesCache.put(userId, "User");
                        }

                        boolean allLoaded = true;
                        for (JarTransaction t : transactionList) {
                            if (!userNamesCache.containsKey(t.getUserId())) {
                                allLoaded = false;
                                break;
                            }
                        }

                        if (allLoaded && transactionAdapter != null) {
                            transactionAdapter.notifyDataSetChanged();
                        }
                    })
                    .addOnFailureListener(e -> {
                        userNamesCache.put(userId, "User");
                        if (transactionAdapter != null) {
                            transactionAdapter.notifyDataSetChanged();
                        }
                    });
        }
    }

    private String getUserDisplayName(DocumentSnapshot userDoc) {
        String fullName = userDoc.getString("fullName");
        if (fullName != null && !fullName.trim().isEmpty()) {
            return fullName;
        }

        String userName = userDoc.getString("userName");
        if (userName != null && !userName.trim().isEmpty()) {
            return userName;
        }

        String displayName = userDoc.getString("displayName");
        if (displayName != null && !displayName.trim().isEmpty()) {
            return displayName;
        }

        String name = userDoc.getString("name");
        if (name != null && !name.trim().isEmpty()) {
            return name;
        }

        return "User";
    }

    private void loadParticipants(JarFirestoreModel jar) {
        if (jar == null || participantsContainer == null) return;

        participantsContainer.removeAllViews();

        Map<String, Double> contributions = jar.getParticipantContributions();
        List<String> participants = jar.getParticipants();

        participantCount = participants != null ? participants.size() : 0;
        double suggestedAmount = participantCount > 0 ? totalGoal / participantCount : totalGoal;

        if (contributions == null || contributions.isEmpty()) {
            if (currentUser != null) {
                addParticipantView(currentUser.getUid(), "You", myContribution, 0.0);
            }
            return;
        }

        for (String userId : participants) {
            Double contributionValue = contributions.get(userId);
            double safeContributionValue = contributionValue != null ? contributionValue : 0.0;

            boolean isCurrentUser = (currentUser != null && userId.equals(currentUser.getUid()));
            String initialName = isCurrentUser ? "You" : "Loading...";

            addParticipantView(userId, initialName, safeContributionValue, isCurrentUser ? suggestedAmount : 0.0);
            if (isCurrentUser) myContribution = safeContributionValue;

            String finalUserId = userId;
            db.collection("users").document(userId).get()
                    .addOnSuccessListener(documentSnapshot -> {
                        if (documentSnapshot.exists()) {
                            String name = isCurrentUser ? "You" : getUserDisplayName(documentSnapshot);
                            String savedAvatar = documentSnapshot.getString("profileAvatar");
                            String savedUri = documentSnapshot.getString("profileImageLocalUri");
                            updateParticipantUI(finalUserId, name, savedUri, savedAvatar);
                        }
                    });
        }

        if (progressSuggestionText != null && participantCount > 0) {
            String formattedSuggested = formatCurrency(suggestedAmount);
            String message = "Suggested: " + formattedSuggested + " each";
            progressSuggestionText.setText(message);
        }
    }

    private void updateParticipantUI(String userId, String name, String savedUri, String savedAvatar) {
        for (int i = 0; i < participantsContainer.getChildCount(); i++) {
            View participantView = participantsContainer.getChildAt(i);
            TextView participantName = participantView.findViewById(R.id.participant_name);
            ImageView avatar = participantView.findViewById(R.id.participant_avatar);
            Object tag = participantView.getTag();

            if (tag != null && tag.equals(userId)) {
                participantName.setText(name);

                if (savedUri != null && !savedUri.isEmpty()) {
                    avatar.setImageDrawable(null);
                    avatar.setPadding(0, 0, 0, 0);
                    avatar.setImageTintList(null);
                    avatar.setImageURI(android.net.Uri.parse(savedUri));
                } else if (savedAvatar != null && !savedAvatar.isEmpty()) {
                    avatar.setImageDrawable(null);
                    avatar.setPadding(0, 0, 0, 0);
                    avatar.setImageTintList(null);

                    int resId = getResources().getIdentifier(savedAvatar, "drawable", getPackageName());
                    if (resId != 0) {
                        avatar.setImageResource(resId);
                    }
                }
                break;
            }
        }
    }

    private void addParticipantView(String userId, String name, double contribution, double suggestedAmount) {
        LayoutInflater inflater = LayoutInflater.from(this);
        View participantView = inflater.inflate(R.layout.item_participant, participantsContainer, false);

        participantView.setTag(userId);

        ImageView avatar = participantView.findViewById(R.id.participant_avatar);
        TextView participantName = participantView.findViewById(R.id.participant_name);
        TextView participantContribution = participantView.findViewById(R.id.participant_contribution);
        TextView participantSuggested = participantView.findViewById(R.id.participant_suggested);
        ImageButton btnRemove = participantView.findViewById(R.id.btn_remove_participant);

        participantName.setText(name);
        participantContribution.setText(formatCurrency(contribution));

        if (currentUser != null && userId.equals(currentUser.getUid())) {
            avatar.setBackgroundTintList(ColorStateList.valueOf(color));
            if (suggestedAmount > 0) {
                participantSuggested.setVisibility(View.VISIBLE);
                String suggestedText = "Suggested: " + formatCurrency(suggestedAmount);
                participantSuggested.setText(suggestedText);
            }
            btnRemove.setVisibility(View.GONE);
        } else {
            avatar.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.gray)));
            participantSuggested.setVisibility(View.GONE);

            if (currentUser != null && jarCreatorId != null && currentUser.getUid().equals(jarCreatorId)) {
                btnRemove.setVisibility(View.VISIBLE);
                btnRemove.setOnClickListener(v -> showRemoveConfirmationDialog(userId, name));
            } else {
                btnRemove.setVisibility(View.GONE);
            }
        }

        participantsContainer.addView(participantView);
    }

    private void showRemoveConfirmationDialog(String userId, String userName) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Remove Participant")
                .setMessage("Are you sure you want to remove " + userName + " from this jar?")
                .setPositiveButton("Remove", (dialog, which) -> {
                    removeParticipantFromJar(userId, userName);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void removeParticipantFromJar(String userId, String userName) {
        if (jarId == null) return;

        db.collection("jars").document(jarId)
                .update(
                        "participants", com.google.firebase.firestore.FieldValue.arrayRemove(userId),
                        "participantContributions." + userId, com.google.firebase.firestore.FieldValue.delete()
                )
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(SharedJarsDetails.this, userName + " removed from jar", Toast.LENGTH_SHORT).show();
                    loadJarDetails();
                    logRemovalTransaction(userName);
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(SharedJarsDetails.this, "Failed to remove user: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    Log.e("SharedJarsDetails", "Error removing participant", e);
                });
    }

    private void logRemovalTransaction(String removedUserName) {
        if (currentUser == null) return;

        Map<String, Object> transaction = new HashMap<>();
        transaction.put("jarId", jarId);
        transaction.put("userId", currentUser.getUid());
        transaction.put("userName", "System");
        transaction.put("type", "REMOVE_PARTICIPANT");
        transaction.put("amount", 0.0);
        transaction.put("note", removedUserName + " was removed from the jar");
        transaction.put("timestamp", new Date());
        transaction.put("jarName", jarName);

        db.collection("jarTransactions").add(transaction);
    }

    private void updateMainDisplay() {
        if (totalSavedView != null) totalSavedView.setText(formatCurrency(totalSaved));
        if (totalGoalView != null) totalGoalView.setText("Goal: " + formatCurrency(totalGoal));

        if (totalGoal > 0) {
            double progressRaw = (totalSaved / totalGoal) * 100;
            int progress = (int) Math.min(progressRaw, 100);

            if (progressBar != null) {
                progressBar.setMax(100);
                progressBar.setProgressCompat(progress, true);
                progressBar.setIndicatorColor(color);
            }
            if (progressPercentage != null) {
                progressPercentage.setText(progress + "% complete");
            }
        }

        if (jarTypeView != null && jarTypeCard != null) {
            int bgColor;
            int textColor;

            if ("Mandatory".equals(jarType)) {
                bgColor = R.color.red_light;
                textColor = R.color.red_dark;
            } else if ("Flexible".equals(jarType)) {
                bgColor = R.color.green_light;
                textColor = R.color.green_dark;
            } else {
                bgColor = R.color.blue_light;
                textColor = R.color.blue;
            }

            jarTypeCard.setCardBackgroundColor(ContextCompat.getColor(this, bgColor));
            jarTypeView.setTextColor(ContextCompat.getColor(this, textColor));
        }
    }

    private void showAddMoneyDialog() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_add_money, null);

        EditText amountEditText = dialogView.findViewById(R.id.amount_edit_text);
        MaterialButton cancelButton = dialogView.findViewById(R.id.cancel_button);
        MaterialButton addButton = dialogView.findViewById(R.id.add_button);
        TextView dialogTitle = dialogView.findViewById(R.id.dialog_title);

        if (dialogTitle != null) {
            dialogTitle.setText("Add to " + jarName);
        }

        amountEditText.addTextChangedListener(new TextWatcher() {
            private String current = "";

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (!s.toString().equals(current)) {
                    amountEditText.removeTextChangedListener(this);

                    String cleanString = s.toString().replaceAll("[^\\d.]", "");

                    if (cleanString.chars().filter(ch -> ch == '.').count() > 1) {
                        cleanString = cleanString.substring(0, cleanString.length() - 1);
                    }

                    if (!cleanString.isEmpty() && !cleanString.equals(".")) {
                        String symbol = SettingHelper.getCurrencySymbol(SettingHelper.getCurrency(SharedJarsDetails.this));

                        if (cleanString.contains(".")) {
                            current = symbol + cleanString;
                        } else {
                            double parsed = Double.parseDouble(cleanString);
                            current = symbol + String.format(Locale.US, "%,.0f", parsed);
                        }
                        amountEditText.setText(current);
                        amountEditText.setSelection(current.length());
                    } else {
                        current = "";
                        amountEditText.setText("");
                    }
                    amountEditText.addTextChangedListener(this);
                }
            }
        });

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setView(dialogView)
                .setCancelable(false)
                .create();

        cancelButton.setOnClickListener(v -> dialog.dismiss());

        addButton.setOnClickListener(v -> {
            String amountStr = amountEditText.getText().toString().replaceAll("[^\\d.]", "");
            if (!amountStr.isEmpty()) {
                try {
                    double uiAmount = Double.parseDouble(amountStr);
                    if (uiAmount > 0) {
                        double amountInPHP = SettingHelper.convertToBasePHP(SharedJarsDetails.this, uiAmount);

                        if ("Shared".equalsIgnoreCase(jarType) && participantCount > 0) {
                            double maxContribution = totalGoal / participantCount;
                            double currentPlusNew = Math.round((myContribution + amountInPHP) * 100.0) / 100.0;
                            double maxRounded = Math.round(maxContribution * 100.0) / 100.0;

                            if (currentPlusNew > maxRounded) {
                                double allowedRemaining = maxRounded - myContribution;
                                if (allowedRemaining <= 0) {
                                    Toast.makeText(this, "You have already paid your full share (" + formatCurrency(maxContribution) + ").", Toast.LENGTH_LONG).show();
                                } else {
                                    Toast.makeText(this, "Fair share limit exceeded. You can only add up to " + formatCurrency(allowedRemaining) + " more.", Toast.LENGTH_LONG).show();
                                }
                                return;
                            }
                        }

                        executeAddMoney(amountInPHP);
                        dialog.dismiss();
                    } else {
                        Toast.makeText(this, "Please enter a valid amount", Toast.LENGTH_SHORT).show();
                    }
                } catch (NumberFormatException e) {
                    Toast.makeText(this, "Invalid amount format", Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(this, "Please enter an amount", Toast.LENGTH_SHORT).show();
            }
        });

        dialog.show();
    }

    private void executeAddMoney(double amountInPHP) {
        if (totalSaved + amountInPHP > totalGoal) {
            double remaining = totalGoal - totalSaved;
            Toast.makeText(this,
                    "Only " + formatCurrency(remaining) + " needed to reach goal",
                    Toast.LENGTH_LONG).show();
            return;
        }

        if (jarId == null) return;

        firestoreManager.addMoney(jarId, amountInPHP, "Added money to jar",
                new JarFirestoreManager.FirestoreCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        totalSaved += amountInPHP;
                        myContribution += amountInPHP;

                        updateMainDisplay();
                        loadJarDetails();
                        loadTransactions();

                        Toast.makeText(SharedJarsDetails.this,
                                "Added " + formatCurrency(amountInPHP),
                                Toast.LENGTH_SHORT).show();

                        // 👉 BAGONG LOGIC: AUTO-RECORD SA RECENT ACTIVITY (EXPENSE TO DEDUCT SPENDABLE)
                        if (currentUser != null) {
                            Transaction autoRecord = new Transaction(
                                    "Saved to Jar: " + jarName,
                                    "Auto-recorded jar savings",
                                    "Savings", // Nilagay natin under Savings category
                                    amountInPHP,
                                    true, // isExpense = true para mabawas sa Spendable sa Dashboard
                                    currentUser.getUid()
                            );

                            FirestoreHelper.getInstance().addTransaction(autoRecord, new FirestoreHelper.OnTransactionAddedListener() {
                                @Override
                                public void onSuccess(Transaction savedTransaction) {
                                    Log.d("SharedJarsDetails", "Successfully auto-recorded jar savings to Recent Activity!");
                                }

                                @Override
                                public void onFailure(String error) {
                                    Log.e("SharedJarsDetails", "Failed to auto-record jar savings: " + error);
                                }
                            });
                        }

                        if (totalSaved >= totalGoal) {
                            showSuccessDialog();
                        }
                    }

                    @Override
                    public void onFailure(Exception e) {
                        Toast.makeText(SharedJarsDetails.this,
                                "Error adding money: " + e.getMessage(),
                                Toast.LENGTH_SHORT).show();
                        Log.e("SharedJarsDetails", "Error adding money", e);
                    }
                });
    }

    private void showInviteDialog() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_invite, null);

        com.google.android.material.textfield.TextInputEditText emailEditText =
                dialogView.findViewById(R.id.email_edit_text);
        ImageButton btnClose = dialogView.findViewById(R.id.btn_close);
        MaterialButton sendButton = dialogView.findViewById(R.id.send_button);
        MaterialButton shareLinkButton = dialogView.findViewById(R.id.share_link_button);
        TextView dialogTitle = dialogView.findViewById(R.id.dialog_title);

        if (dialogTitle != null) {
            dialogTitle.setText("Invite to " + jarName);
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setView(dialogView)
                .setCancelable(false)
                .create();

        btnClose.setOnClickListener(v -> dialog.dismiss());

        sendButton.setOnClickListener(v -> {
            String email = emailEditText.getText().toString().trim();
            if (!email.isEmpty() && android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                firestoreManager.addParticipant(jarId, email, new JarFirestoreManager.FirestoreCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        Toast.makeText(SharedJarsDetails.this,
                                "Invitation sent to " + email,
                                Toast.LENGTH_SHORT).show();
                        loadJarDetails();
                        dialog.dismiss();
                    }

                    @Override
                    public void onFailure(Exception e) {
                        Toast.makeText(SharedJarsDetails.this,
                                "Error: " + e.getMessage(),
                                Toast.LENGTH_SHORT).show();
                    }
                });
            } else {
                emailEditText.setError("Valid email required");
            }
        });

        shareLinkButton.setOnClickListener(v -> {
            shareJarInvite();
            dialog.dismiss();
        });

        dialog.show();
    }

    private void shareJarInvite() {
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, "Join my jar: " + jarName);
        shareIntent.putExtra(Intent.EXTRA_TEXT,
                "Join my jar '" + jarName + "' with goal of " + formatCurrency(totalGoal) +
                        ". Current savings: " + formatCurrency(totalSaved));

        startActivity(Intent.createChooser(shareIntent, "Invite to Jar"));
    }

    private void showSuccessDialog() {
        if (isFinishing() || isDestroyed()) return;

        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_challenge_completed, null);
        builder.setView(dialogView);

        android.app.AlertDialog dialog = builder.create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            dialog.getWindow().getAttributes().windowAnimations = android.R.style.Animation_Dialog;
        }

        TextView tvTitle = dialogView.findViewById(R.id.tv_completed_title);
        TextView tvDesc = dialogView.findViewById(R.id.tv_completed_desc);
        com.google.android.material.button.MaterialButton btnContinue = dialogView.findViewById(R.id.btn_continue_success);

        tvTitle.setText("Goal Reached!");

        String formattedAmount = formatCurrency(totalGoal);
        tvDesc.setText("You've successfully saved " + formattedAmount + " for " + jarName + ". Awesome job!");

        btnContinue.setText("Awesome");

        btnContinue.setOnClickListener(v -> {
            dialog.dismiss();

            firestoreManager.archiveJar(jarId, new JarFirestoreManager.FirestoreCallback<Void>() {
                @Override
                public void onSuccess(Void result) {
                    Toast.makeText(SharedJarsDetails.this, "Goal Reached! Moved to Archives.", Toast.LENGTH_SHORT).show();
                    sendResultBack();
                }

                @Override
                public void onFailure(Exception e) {
                    Toast.makeText(SharedJarsDetails.this, "Failed to archive jar", Toast.LENGTH_SHORT).show();
                    sendResultBack();
                }
            });
        });

        dialog.setCancelable(false);
        dialog.show();
    }

    private void setupClickListeners() {
        ImageButton backButton = findViewById(R.id.back_button);
        if (backButton != null) backButton.setOnClickListener(v -> sendResultBack());

        if (addMoneyButton != null) {
            addMoneyButton.setOnClickListener(v -> showAddMoneyDialog());
        }

        if (viewActivityButton != null) {
            viewActivityButton.setOnClickListener(v -> openActivityLog());
        }

        if (inviteButton != null) {
            inviteButton.setOnClickListener(v -> showInviteDialog());
        }
    }

    private void openActivityLog() {
        Intent intent = new Intent(this, ActivityLogActivity.class);
        intent.putExtra("JAR_ID", jarId);
        intent.putExtra("JAR_NAME", jarName);
        startActivity(intent);
    }

    private void sendResultBack() {
        Intent resultIntent = new Intent();
        resultIntent.putExtra("UPDATED_ID", jarId);
        resultIntent.putExtra("UPDATED_SAVED", totalSaved);
        setResult(Activity.RESULT_OK, resultIntent);
        finish();
    }

    private String formatCurrency(double amountInPHP) {
        return SettingHelper.formatAmount(this, amountInPHP);
    }

    private int getIconResourceId(String iconName) {
        if (iconName == null) return R.drawable.hat;
        switch (iconName) {
            case "house": return R.drawable.house;
            case "plane":
            case "airplane": return R.drawable.airplane;
            case "laptop": return R.drawable.laptop;
            case "car": return R.drawable.car;
            case "game":
            case "controller": return R.drawable.controller;
            case "shirt":
            case "tshirt": return R.drawable.tshirt;
            case "book": return R.drawable.book;
            case "burger": return R.drawable.burger;
            case "gift": return R.drawable.ic_gift;
            default: return R.drawable.hat;
        }
    }

    private class TransactionAdapter extends RecyclerView.Adapter<TransactionAdapter.TransactionViewHolder> {
        private final List<JarTransaction> transactions;
        private final SimpleDateFormat dateFormat = new SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault());

        TransactionAdapter(List<JarTransaction> transactions) {
            this.transactions = transactions;
        }

        @NonNull
        @Override
        public TransactionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_transaction, parent, false);
            return new TransactionViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull TransactionViewHolder holder, int position) {
            JarTransaction transaction = transactions.get(position);

            String userName = userNamesCache.get(transaction.getUserId());
            if (userName == null) {
                userName = transaction.getUserName();
            }

            if (userName == null || userName.isEmpty()) {
                userName = "User";
            }

            if (currentUser != null && transaction.getUserId().equals(currentUser.getUid())) {
                userName = userName + " (You)";
                holder.textTitle.setTextColor(color);
            } else {
                holder.textTitle.setTextColor(
                        ContextCompat.getColor(SharedJarsDetails.this, R.color.text_primary));
            }

            holder.textTitle.setText(userName);
            holder.textAmount.setText("+ " + formatCurrency(transaction.getAmount()));

            String note = transaction.getNote();
            if (note != null && !note.isEmpty()) {
                holder.textNote.setText(note);
                holder.textNote.setVisibility(View.VISIBLE);
            } else {
                holder.textNote.setVisibility(View.GONE);
            }

            if (transaction.getTimestamp() != null) {
                Date date = transaction.getTimestamp().toDate();
                holder.textDate.setText(dateFormat.format(date));
            } else {
                holder.textDate.setText("Just now");
            }

            if ("CREATE".equals(transaction.getType())) {
                holder.iconImage.setImageResource(R.drawable.ic_gift);
                holder.iconBackgroundCard.setCardBackgroundColor(
                        ContextCompat.getColor(SharedJarsDetails.this, R.color.purple_light));
            } else if ("ADD_PARTICIPANT".equals(transaction.getType())) {
                holder.iconImage.setImageResource(R.drawable.ic_add_person);
                holder.iconBackgroundCard.setCardBackgroundColor(
                        ContextCompat.getColor(SharedJarsDetails.this, R.color.orange_light));
            } else {
                holder.iconImage.setImageResource(R.drawable.ic_add);
                holder.iconBackgroundCard.setCardBackgroundColor(
                        ContextCompat.getColor(SharedJarsDetails.this, R.color.blue_light));
            }
        }

        @Override
        public int getItemCount() {
            return transactions.size();
        }

        class TransactionViewHolder extends RecyclerView.ViewHolder {
            final CardView iconBackgroundCard;
            final ImageView iconImage;
            final TextView textTitle, textDate, textAmount, textNote;

            TransactionViewHolder(@NonNull View itemView) {
                super(itemView);
                iconBackgroundCard = itemView.findViewById(R.id.icon_background_card);
                iconImage = itemView.findViewById(R.id.icon_image);
                textTitle = itemView.findViewById(R.id.text_title);
                textDate = itemView.findViewById(R.id.text_date);
                textAmount = itemView.findViewById(R.id.text_amount);
                textNote = itemView.findViewById(R.id.text_desc);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadJarDetails();
        loadTransactions();
    }
}