package com.example.fintrac;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

@SuppressLint("SetTextI18n")
public class history extends Fragment {

    private TextView tvTransactionCount;
    private TextView tvWeeklyExpense, tvMonthlyExpense, tvYearlyExpense;
    private HistoryAdapter adapter;
    private List<Transaction> allTransactions;

    // De-duplicator based on unique database IDs
    private final Set<String> uniqueIds = new HashSet<>();

    private FirebaseFirestore db;
    private FirebaseUser currentUser;

    private String currentFilter = "all";
    private boolean isFetching = false;

    public history() {
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        SettingHelper.applyTheme(requireActivity());
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        db = FirebaseFirestore.getInstance();
        FirebaseAuth mAuth = FirebaseAuth.getInstance();
        currentUser = mAuth.getCurrentUser();

        if (currentUser == null) {
            Toast.makeText(requireContext(), "User not logged in", Toast.LENGTH_SHORT).show();
            return;
        }

        ChipGroup chipGroupFilter = view.findViewById(R.id.chipGroupFilter);
        tvTransactionCount = view.findViewById(R.id.tvTransactionCount);
        RecyclerView rvHistory = view.findViewById(R.id.rvHistory);

        tvWeeklyExpense = view.findViewById(R.id.tvWeeklyExpense);
        tvMonthlyExpense = view.findViewById(R.id.tvMonthlyExpense);
        tvYearlyExpense = view.findViewById(R.id.tvYearlyExpense);

        allTransactions = new ArrayList<>();
        rvHistory.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new HistoryAdapter(new ArrayList<>(), requireContext());
        rvHistory.setAdapter(adapter);

        chipGroupFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                int id = checkedIds.get(0);
                if (id == R.id.chipAll) {
                    currentFilter = "all";
                } else if (id == R.id.chipIncome) {
                    currentFilter = "income";
                } else if (id == R.id.chipExpense) {
                    currentFilter = "expense";
                } else if (id == R.id.chipBills) {
                    currentFilter = "bills";
                } else if (id == R.id.chipJars) {
                    currentFilter = "jars";
                }
                filterList();
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (currentUser != null) {
            loadAllHistory();
        }
    }

    private void loadAllHistory() {
        if (currentUser == null || isFetching) return;

        isFetching = true;
        allTransactions.clear();
        uniqueIds.clear(); // I-reset ang deduplicator bago mag-load
        tvTransactionCount.setText("Loading...");

        String userId = currentUser.getUid();

        // 2 na lang ang pinagkukuhanan natin para iwas duplicate (Tinanggal na ang Bills kasi nasa Transactions na siya)
        AtomicInteger pendingFetches = new AtomicInteger(2);

        Runnable checkAndSort = () -> {
            if (pendingFetches.decrementAndGet() == 0) {
                Collections.sort(allTransactions, (t1, t2) -> {
                    Date d1 = getDateFromTransaction(t1);
                    Date d2 = getDateFromTransaction(t2);
                    if (d1 != null && d2 != null) {
                        return d2.compareTo(d1); // Newest first
                    }
                    return 0;
                });

                requireActivity().runOnUiThread(() -> {
                    isFetching = false;
                    if (allTransactions.isEmpty()) {
                        Toast.makeText(requireContext(), "No history found", Toast.LENGTH_SHORT).show();
                    }
                    filterList();
                });
            }
        };

        loadTransactions(userId, checkAndSort);
        loadJarRootTransactions(userId, checkAndSort);
    }

    private Date getDateFromTransaction(Transaction t) {
        if (t.getTimestamp() != null) {
            return t.getTimestamp().toDate();
        } else if (t.getDate() != null) {
            return t.getDate();
        }
        return new Date();
    }

    private void loadTransactions(String userId, Runnable completionCallback) {
        db.collection("users").document(userId).collection("transactions")
                .get()
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful() && task.getResult() != null) {
                        for (QueryDocumentSnapshot document : task.getResult()) {
                            try {
                                Transaction item = document.toObject(Transaction.class);
                                item.setId(document.getId());

                                double amount = item.getAmount();

                                if (amount == 0.0) {
                                    String title = item.getTitle();
                                    String desc = item.getDescription();
                                    if ((title != null && title.toLowerCase().contains("jar")) ||
                                            (desc != null && desc.toLowerCase().contains("jar"))) {
                                        continue;
                                    }
                                }

                                if (item.getTimestamp() == null && item.getDate() == null) {
                                    item.setDate(new Date());
                                    item.setTimestamp(new Timestamp(new Date()));
                                }

                                // Siguraduhing isang beses lang ipapasok ang transaction
                                if (!uniqueIds.contains(item.getId())) {
                                    uniqueIds.add(item.getId());
                                    allTransactions.add(item);
                                }

                            } catch (Exception e) {
                                Log.e("HistoryFragment", "Error mapping transaction", e);
                            }
                        }
                    }
                    completionCallback.run();
                });
    }

    private void loadJarRootTransactions(String userId, Runnable completionCallback) {
        db.collection("transactions")
                .whereEqualTo("userId", userId)
                .get()
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful() && task.getResult() != null) {
                        for (QueryDocumentSnapshot document : task.getResult()) {
                            try {
                                boolean isJarTransaction = document.contains("jarId") ||
                                        document.contains("jarName") ||
                                        (document.contains("type") && "ADD_PARTICIPANT".equals(document.getString("type")));

                                double amount = 0;
                                Object amountObj = document.get("amount");
                                if (amountObj instanceof Number) {
                                    amount = ((Number) amountObj).doubleValue();
                                } else if (amountObj instanceof String) {
                                    String cleanAmount = ((String) amountObj).replaceAll("[^\\d.]", "");
                                    if (!cleanAmount.isEmpty()) amount = Double.parseDouble(cleanAmount);
                                }

                                if (isJarTransaction && amount == 0.0) {
                                    continue;
                                }

                                Transaction tx = new Transaction();
                                tx.setAmount(amount);

                                if (isJarTransaction) {
                                    JarTransaction jarTx = document.toObject(JarTransaction.class);
                                    String generatedId = "root_jar_" + document.getId();
                                    tx.setId(generatedId);

                                    String jarName = jarTx.getJarName() != null ? jarTx.getJarName() : "Shared Jar";
                                    tx.setTitle("Jar Activity: " + jarName);

                                    String note = jarTx.getNote();
                                    tx.setDescription(note != null && !note.isEmpty() ? note : "Savings contribution");
                                    tx.setCategory("Jars");

                                    boolean isExpense = jarTx.getType() != null &&
                                            (jarTx.getType().equals("WITHDRAW") || jarTx.getType().equals("WITHDRAWAL"));
                                    tx.setExpense(isExpense);
                                    tx.setUserId(userId);

                                    if (jarTx.getTimestamp() != null) {
                                        tx.setTimestamp(jarTx.getTimestamp());
                                        tx.setDate(jarTx.getTimestamp().toDate());
                                    } else {
                                        tx.setDate(new Date());
                                        tx.setTimestamp(new Timestamp(new Date()));
                                    }
                                } else {
                                    tx = document.toObject(Transaction.class);
                                    tx.setId(document.getId());

                                    if (tx.getTimestamp() != null) {
                                        tx.setDate(tx.getTimestamp().toDate());
                                    } else if (tx.getDate() == null) {
                                        tx.setDate(new Date());
                                        tx.setTimestamp(new Timestamp(new Date()));
                                    }
                                }

                                if (!uniqueIds.contains(tx.getId())) {
                                    uniqueIds.add(tx.getId());
                                    allTransactions.add(tx);
                                }

                            } catch (Exception e) {
                                Log.e("HistoryFragment", "Error mapping root tx", e);
                            }
                        }
                    }
                    completionCallback.run();
                });
    }

    private void filterList() {
        List<Transaction> filteredList = new ArrayList<>();

        for (Transaction item : allTransactions) {
            String cat = item.getCategory() != null ? item.getCategory().toLowerCase() : "";
            String title = item.getTitle() != null ? item.getTitle().toLowerCase() : "";
            double amount = item.getAmount();

            boolean isMarkedAsPaid = title.startsWith("paid: ") || title.startsWith("paid bill: ") || cat.contains("bills");
            boolean isJarActivity = title.contains("jar") || cat.contains("jars");

            switch (currentFilter) {
                case "all":
                    filteredList.add(item);
                    break;
                case "income":
                    if (!item.isExpense() && !isMarkedAsPaid && !isJarActivity) {
                        filteredList.add(item);
                    }
                    break;
                case "expense":
                    if (item.isExpense() || isMarkedAsPaid) {
                        filteredList.add(item);
                    }
                    break;
                case "bills":
                    if (isMarkedAsPaid) {
                        filteredList.add(item);
                    }
                    break;
                case "jars":
                    if (isJarActivity && amount > 0) {
                        filteredList.add(item);
                    }
                    break;
            }
        }

        adapter.setTransactions(filteredList);
        String text = filteredList.size() == 1 ? "1 transaction" : filteredList.size() + " transactions";
        tvTransactionCount.setText(text);

        // DYNAMIC DASHBOARD UPDATE CALLED HERE
        calculateAndDisplayDashboardExpenses(filteredList);
    }

    private void calculateAndDisplayDashboardExpenses(List<Transaction> displayList) {
        if (getContext() == null || tvWeeklyExpense == null) return;

        double weeklyTotal = 0.0;
        double monthlyTotal = 0.0;
        double yearlyTotal = 0.0;

        Calendar now = Calendar.getInstance();
        int currentYear = now.get(Calendar.YEAR);
        int currentMonth = now.get(Calendar.MONTH);
        int currentWeek = now.get(Calendar.WEEK_OF_YEAR);

        Calendar txCal = Calendar.getInstance();

        for (Transaction item : displayList) {
            boolean shouldCount = false;

            if (currentFilter.equals("all")) {
                // Pag naka "All", Gastos lang ang binibilang natin sa top dashboard para standard
                String title = item.getTitle() != null ? item.getTitle().toLowerCase() : "";
                String cat = item.getCategory() != null ? item.getCategory().toLowerCase() : "";
                boolean isMarkedAsPaid = title.startsWith("paid: ") || title.startsWith("paid bill: ") || cat.contains("bills");

                if (item.isExpense() || isMarkedAsPaid) {
                    shouldCount = true;
                }
            } else {
                // Kung naka Income, Expense, Bills, o Jars ang chip, bilangin lahat ng nasa list!
                shouldCount = true;
            }

            if (shouldCount) {
                Date txDate = getDateFromTransaction(item);
                if (txDate != null) {

                    int txYear = txCal.get(Calendar.YEAR);
                    int txMonth = txCal.get(Calendar.MONTH);
                    int txWeek = txCal.get(Calendar.WEEK_OF_YEAR);

                    double amount = item.getAmount();

                    if (txYear == currentYear) {
                        yearlyTotal += amount;
                        if (txMonth == currentMonth) {
                            monthlyTotal += amount;
                        }
                        if (txWeek == currentWeek) {
                            weeklyTotal += amount;
                        }
                    }
                }
            }
        }

        tvWeeklyExpense.setText(SettingHelper.formatAmount(requireContext(), weeklyTotal));
        tvMonthlyExpense.setText(SettingHelper.formatAmount(requireContext(), monthlyTotal));
        tvYearlyExpense.setText(SettingHelper.formatAmount(requireContext(), yearlyTotal));
    }
}