package com.example.fintrac;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference; // ✅ Import

import java.util.ArrayList;
import java.util.List;

public class JarsFragment extends Fragment implements JarAdapter.OnItemSwipeListener {

    private RecyclerView jarsRecyclerView;
    private JarAdapter jarAdapter;
    private List<JarItem> jarList;
    private TextView totalSavedAmount, totalGoalsAmount;
    private ChipGroup chipGroupJars;
    private SwipeRefreshLayout swipeRefreshLayout;

    private JarFirestoreManager firestoreManager;
    private FirebaseAuth mAuth;
    private boolean isLoading = false;

    private ActivityResultLauncher<Intent> jarDetailsLauncher;

    public JarsFragment() {
        // Required empty public constructor
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        SettingHelper.applyTheme(requireActivity());
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getActivity() != null) {
            SettingHelper.applyTheme(getActivity());
        }

        firestoreManager = new JarFirestoreManager();
        mAuth = FirebaseAuth.getInstance();

        jarDetailsLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK) {
                        loadJarsFromFirestore();
                    }
                }
        );
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        if (getActivity() != null) {
            SettingHelper.applyTheme(getActivity());
        }
        return inflater.inflate(R.layout.fragment_jars, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        if (getActivity() != null) {
            SettingHelper.applyTheme(getActivity());
        }

        SettingHelper.updateRatesIfNecessary(requireContext());

        jarsRecyclerView = view.findViewById(R.id.jars_recycler_view);
        totalSavedAmount = view.findViewById(R.id.total_saved_amount);
        totalGoalsAmount = view.findViewById(R.id.total_goals_amount);
        chipGroupJars = view.findViewById(R.id.chip_group); // ✅ fixed
        swipeRefreshLayout = view.findViewById(R.id.swipe_refresh_layout);

        jarsRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        jarList = new ArrayList<>();
        jarAdapter = new JarAdapter(getContext(), jarList, jarDetailsLauncher);

        jarAdapter.setSwipeListener(this);
        jarsRecyclerView.setAdapter(jarAdapter);

        setupSwipeToDelete();

        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setOnRefreshListener(this::loadJarsFromFirestore);

            if (SettingHelper.isDarkMode(requireContext())) {
                swipeRefreshLayout.setProgressBackgroundColorSchemeColor(Color.parseColor("#424242"));
                swipeRefreshLayout.setColorSchemeColors(Color.WHITE);
            } else {
                swipeRefreshLayout.setProgressBackgroundColorSchemeColor(Color.WHITE);
                swipeRefreshLayout.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.blue));
            }
        }

        FloatingActionButton fabAddJar = view.findViewById(R.id.add_jar_fab); // ✅ fixed
        fabAddJar.setOnClickListener(v -> {
            CreateJarDialogFragment dialog = new CreateJarDialogFragment();
            dialog.show(getParentFragmentManager(), "CreateJarDialog");
        });

        getParentFragmentManager().setFragmentResultListener(
                CreateJarDialogFragment.REQUEST_KEY,
                this,
                (requestKey, bundle) -> {
                    String jarName = bundle.getString(CreateJarDialogFragment.KEY_JAR_NAME);
                    String targetAmount = bundle.getString(CreateJarDialogFragment.KEY_TARGET_AMOUNT);
                    String jarType = bundle.getString(CreateJarDialogFragment.KEY_JAR_TYPE);
                    String iconName = bundle.getString(CreateJarDialogFragment.KEY_SELECTED_ICON);
                    int color = bundle.getInt(CreateJarDialogFragment.KEY_SELECTED_COLOR);
                    String deadline = bundle.getString(CreateJarDialogFragment.KEY_DEADLINE);

                    if (targetAmount != null && jarName != null && !targetAmount.isEmpty()) {
                        try {
                            double targetInPHP = SettingHelper.convertToBasePHP(requireContext(), Double.parseDouble(targetAmount));

                            FirebaseUser currentUser = mAuth.getCurrentUser();
                            if (currentUser == null) {
                                Toast.makeText(getContext(), "Please login first", Toast.LENGTH_SHORT).show();
                                return;
                            }

                            JarFirestoreModel newJar = new JarFirestoreModel(
                                    null,
                                    jarName,
                                    jarType != null ? jarType : "Flexible",
                                    0.0,
                                    targetInPHP,
                                    deadline,
                                    "",
                                    iconName,
                                    color,
                                    currentUser.getUid()
                            );

                            // ✅ Fixed callback type: DocumentReference
                            firestoreManager.createJar(newJar, new JarFirestoreManager.FirestoreCallback<DocumentReference>() {
                                @Override
                                public void onSuccess(DocumentReference docRef) {
                                    Toast.makeText(getContext(), "Jar created successfully!", Toast.LENGTH_SHORT).show();
                                    loadJarsFromFirestore();
                                    // ❌ removed addJarTransaction because it's already handled inside createJar
                                }

                                @Override
                                public void onFailure(Exception e) {
                                    Toast.makeText(getContext(), "Failed to create jar: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                                    Log.e("JarsFragment", "Error creating jar", e);
                                }
                            });

                        } catch (NumberFormatException e) {
                            Toast.makeText(getContext(), "Invalid amount format", Toast.LENGTH_SHORT).show();
                        }
                    }
                });

        setupChipGroup();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getActivity() != null) {
            SettingHelper.applyTheme(getActivity());
        }
        loadJarsFromFirestore();
    }

    private void setupChipGroup() {
        Chip chipAll = getView().findViewById(R.id.chip_all);
        if (chipAll != null) {
            chipAll.setChecked(true);
        }

        chipGroupJars.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                int checkedId = checkedIds.get(0);
                Chip selectedChip = getView().findViewById(checkedId);
                if (selectedChip != null) {
                    filterJars(selectedChip.getText().toString());
                }
            } else {
                filterJars("All");
            }
        });
    }

    private String getCurrentFilter() {
        if (chipGroupJars == null) return "All";
        int checkedId = chipGroupJars.getCheckedChipId();
        if (checkedId == View.NO_ID) return "All";

        View view = getView();
        if (view == null) return "All";

        Chip chip = view.findViewById(checkedId);
        return chip != null ? chip.getText().toString() : "All";
    }

    private void filterJars(String filter) {
        if (jarList == null || jarAdapter == null) return;

        List<JarItem> filteredList = new ArrayList<>();
        if (filter.equals("All")) {
            filteredList.addAll(jarList);
        } else {
            for (JarItem jar : jarList) {
                if (jar.getType().equalsIgnoreCase(filter)) {
                    filteredList.add(jar);
                }
            }
        }
        jarAdapter.updateJarList(filteredList);
    }

    private void updateSummaryCards() {
        if (getContext() == null || jarList == null) return;

        double totalSaved = 0;
        double totalGoal = 0;

        for (JarItem jar : jarList) {
            totalSaved += jar.getSavedAmount();
            totalGoal += jar.getGoalAmount();
        }

        totalSavedAmount.setText(SettingHelper.formatAmount(getContext(), totalSaved));
        totalGoalsAmount.setText(SettingHelper.formatAmount(getContext(), totalGoal));
    }

    private void loadJarsFromFirestore() {
        if (isLoading) return;
        isLoading = true;
        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setRefreshing(true);
        }

        firestoreManager.getAllJars(new JarFirestoreManager.FirestoreCallback<List<JarFirestoreModel>>() {
            @Override
            public void onSuccess(List<JarFirestoreModel> jarModels) {
                if (jarList != null && jarAdapter != null) {
                    jarList.clear();

                    boolean hasMandatory = false;
                    boolean isFunded = false;

                    for (JarFirestoreModel model : jarModels) {
                        if (model != null && model.getType() != null) {
                            String type = model.getType().toLowerCase().trim();
                            if (type.contains("mandatory")) {
                                hasMandatory = true;
                                if (model.getSavedAmount() > 0) {
                                    isFunded = true;
                                }
                            }
                        }
                    }

                    boolean lockOthers = hasMandatory && !isFunded;

                    for (JarFirestoreModel model : jarModels) {
                        if (model != null) {
                            JarItem item = model.toJarItem();

                            boolean isThisMandatory = item.getType() != null && item.getType().toLowerCase().trim().contains("mandatory");

                            if (isThisMandatory) {
                                item.setLocked(false);
                            } else {
                                item.setLocked(lockOthers);
                            }

                            jarList.add(item);
                        }
                    }

                    filterJars(getCurrentFilter());
                    updateSummaryCards();
                }

                if (swipeRefreshLayout != null) {
                    swipeRefreshLayout.setRefreshing(false);
                }
                isLoading = false;
            }

            @Override
            public void onFailure(Exception e) {
                if (swipeRefreshLayout != null) {
                    swipeRefreshLayout.setRefreshing(false);
                }
                isLoading = false;
                Log.e("JarsFragment", "Error loading jars", e);
                if (getContext() != null) {
                    Toast.makeText(getContext(), "Error loading jars", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void setupSwipeToDelete() {
        ItemTouchHelper.SimpleCallback swipeCallback = new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getBindingAdapterPosition();
                if (jarAdapter != null) {
                    jarAdapter.onItemSwipe(position);
                }
            }
        };

        ItemTouchHelper itemTouchHelper = new ItemTouchHelper(swipeCallback);
        itemTouchHelper.attachToRecyclerView(jarsRecyclerView);
    }

    private void onJarDelete(JarItem jarItem, int position) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        firestoreManager.getJarById(jarItem.getId(), new JarFirestoreManager.FirestoreCallback<JarFirestoreModel>() {
            @Override
            public void onSuccess(JarFirestoreModel jar) {
                if (jar != null && currentUser.getUid().equals(jar.getCreatedBy())) {
                    showDeleteConfirmationDialog(jarItem, position);
                } else {
                    Toast.makeText(getContext(), "Only the creator can delete this jar", Toast.LENGTH_SHORT).show();
                    if (jarAdapter != null) {
                        jarAdapter.notifyItemChanged(position);
                    }
                }
            }

            @Override
            public void onFailure(Exception e) {
                Toast.makeText(getContext(), "Error verifying permissions", Toast.LENGTH_SHORT).show();
                if (jarAdapter != null) {
                    jarAdapter.notifyItemChanged(position);
                }
            }
        });
    }

    private void showDeleteConfirmationDialog(JarItem jarItem, int position) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Delete Jar")
                .setMessage("Are you sure you want to delete '" + jarItem.getName() + "'? This action cannot be undone.")
                .setPositiveButton("Delete", (dialog, which) -> {
                    if (swipeRefreshLayout != null) {
                        swipeRefreshLayout.setRefreshing(true);
                    }

                    firestoreManager.deleteJar(jarItem.getId(), new JarFirestoreManager.FirestoreCallback<Void>() {
                        @Override
                        public void onSuccess(Void result) {
                            if (swipeRefreshLayout != null) {
                                swipeRefreshLayout.setRefreshing(false);
                            }
                            loadJarsFromFirestore();
                            Toast.makeText(getContext(), "Jar deleted successfully", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onFailure(Exception e) {
                            if (swipeRefreshLayout != null) {
                                swipeRefreshLayout.setRefreshing(false);
                            }

                            Toast.makeText(getContext(), "Error deleting jar: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                            Log.e("JarsFragment", "Error deleting jar", e);

                            if (jarAdapter != null) {
                                jarAdapter.notifyItemChanged(position);
                            }
                        }
                    });
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    if (jarAdapter != null) {
                        jarAdapter.notifyItemChanged(position);
                    }
                })
                .show();
    }

    @Override
    public void onItemSwipe(JarItem jarItem, int position) {
        onJarDelete(jarItem, position);
    }
}