package com.example.knightinknightout.activities;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.knightinknightout.R;
import com.example.knightinknightout.repositories.UserRepository;
import com.example.knightinknightout.utils.BottomNavHelper;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages notification preferences, privacy settings, blocked users, user safety reports,
 * and permanent account deletion.
 */
public class SettingsActivity extends AppCompatActivity {

    private UserRepository userRepository;
    private ProgressBar progressBar;
    private CheckBox checkAllAlerts;
    private CheckBox checkEventReminders;
    private CheckBox checkEventUpdates;
    private CheckBox checkFollowingActivity;
    private CheckBox checkRecommendations;
    private Button buttonSaveChanges;

    private boolean isUpdatingCheckboxes = false;
    private boolean showMajorAndYear = true;
    private boolean showInterests = true;
    private boolean allowFollowers = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        userRepository = new UserRepository();
        if (!userRepository.isSignedIn()) {
            redirectToLogin();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_settings);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        BottomNavHelper.setup(this, R.id.navProfile);

        progressBar = findViewById(R.id.progressBar);
        checkAllAlerts = findViewById(R.id.checkAllAlerts);
        checkEventReminders = findViewById(R.id.checkEventReminders);
        checkEventUpdates = findViewById(R.id.checkEventUpdates);
        checkFollowingActivity = findViewById(R.id.checkFollowingActivity);
        checkRecommendations = findViewById(R.id.checkRecommendations);
        buttonSaveChanges = findViewById(R.id.buttonSaveChanges);

        TextView btnBack = findViewById(R.id.btnBack);
        TextView btnPrivacyPreferences = findViewById(R.id.btnPrivacyPreferences);
        TextView btnBlockedUsers = findViewById(R.id.btnBlockedUsers);
        Button buttonReportUser = findViewById(R.id.buttonReportUser);
        Button buttonDeleteAccount = findViewById(R.id.buttonDeleteAccount);

        btnBack.setOnClickListener(v -> finish());
        btnPrivacyPreferences.setOnClickListener(v -> showPrivacyDialog());
        btnBlockedUsers.setOnClickListener(v -> openBlockedUsersDialog());
        buttonReportUser.setOnClickListener(v -> showReportUserDialog());
        buttonDeleteAccount.setOnClickListener(v -> showDeleteAccountDialog());
        buttonSaveChanges.setOnClickListener(v -> saveSettings(true));

        setupCheckboxSync();
        loadSettings();
    }

    private void setupCheckboxSync() {
        checkAllAlerts.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isUpdatingCheckboxes) {
                return;
            }
            isUpdatingCheckboxes = true;
            checkEventReminders.setChecked(isChecked);
            checkEventUpdates.setChecked(isChecked);
            checkFollowingActivity.setChecked(isChecked);
            checkRecommendations.setChecked(isChecked);
            isUpdatingCheckboxes = false;
        });

        CheckBox[] subChecks = {
                checkEventReminders, checkEventUpdates, checkFollowingActivity, checkRecommendations
        };
        for (CheckBox subCheck : subChecks) {
            subCheck.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isUpdatingCheckboxes) {
                    return;
                }
                isUpdatingCheckboxes = true;
                boolean allSelected = checkEventReminders.isChecked()
                        && checkEventUpdates.isChecked()
                        && checkFollowingActivity.isChecked()
                        && checkRecommendations.isChecked();
                checkAllAlerts.setChecked(allSelected);
                isUpdatingCheckboxes = false;
            });
        }
    }

    private void loadSettings() {
        setLoading(true);
        userRepository.getUserSettings()
                .addOnSuccessListener(data -> {
                    setLoading(false);
                    isUpdatingCheckboxes = true;
                    checkEventReminders.setChecked(getBooleanOrDefault(data, "eventReminders", true));
                    checkEventUpdates.setChecked(getBooleanOrDefault(data, "eventUpdates", true));
                    checkFollowingActivity.setChecked(getBooleanOrDefault(data, "followingActivity", true));
                    checkRecommendations.setChecked(getBooleanOrDefault(data, "recommendations", false));
                    boolean allAlerts = getBooleanOrDefault(data, "allAlerts",
                            checkEventReminders.isChecked()
                                    && checkEventUpdates.isChecked()
                                    && checkFollowingActivity.isChecked()
                                    && checkRecommendations.isChecked());
                    checkAllAlerts.setChecked(allAlerts);
                    isUpdatingCheckboxes = false;

                    showMajorAndYear = getBooleanOrDefault(data, "showMajorAndYear", true);
                    showInterests = getBooleanOrDefault(data, "showInterests", true);
                    allowFollowers = getBooleanOrDefault(data, "allowFollowers", true);
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Toast.makeText(this,
                            e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Could not load settings.",
                            Toast.LENGTH_LONG).show();
                });
    }

    private void saveSettings(boolean showSuccessToast) {
        Map<String, Object> settings = new HashMap<>();
        settings.put("allAlerts", checkAllAlerts.isChecked());
        settings.put("eventReminders", checkEventReminders.isChecked());
        settings.put("eventUpdates", checkEventUpdates.isChecked());
        settings.put("followingActivity", checkFollowingActivity.isChecked());
        settings.put("recommendations", checkRecommendations.isChecked());
        settings.put("showMajorAndYear", showMajorAndYear);
        settings.put("showInterests", showInterests);
        settings.put("allowFollowers", allowFollowers);

        setLoading(true);
        userRepository.saveUserSettings(settings)
                .addOnSuccessListener(unused -> {
                    setLoading(false);
                    if (showSuccessToast) {
                        Toast.makeText(this, "Settings saved!", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Toast.makeText(this,
                            e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to save settings.",
                            Toast.LENGTH_LONG).show();
                });
    }

    private void showPrivacyDialog() {
        String[] labels = {
                "Show Major & Year on Profile",
                "Show Interests on Profile",
                "Allow Others to Follow Me"
        };
        boolean[] checked = {showMajorAndYear, showInterests, allowFollowers};

        new AlertDialog.Builder(this)
                .setTitle("Privacy Preferences")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Save", (dialog, which) -> {
                    showMajorAndYear = checked[0];
                    showInterests = checked[1];
                    allowFollowers = checked[2];
                    saveSettings(true);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openBlockedUsersDialog() {
        setLoading(true);
        userRepository.getBlockedUsers()
                .addOnSuccessListener(docs -> {
                    setLoading(false);
                    showBlockedUsersListDialog(docs);
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Toast.makeText(this,
                            e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to load blocked users.",
                            Toast.LENGTH_LONG).show();
                });
    }

    private void showBlockedUsersListDialog(List<DocumentSnapshot> blockedDocs) {
        if (blockedDocs == null || blockedDocs.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Blocked Users")
                    .setMessage("You haven't blocked any users.")
                    .setPositiveButton("Block a User", (dialog, which) -> showBlockUserInputDialog())
                    .setNegativeButton("Close", null)
                    .show();
            return;
        }

        String[] items = new String[blockedDocs.size()];
        for (int i = 0; i < blockedDocs.size(); i++) {
            DocumentSnapshot doc = blockedDocs.get(i);
            String identifier = doc.getString("blockedIdentifier");
            String reason = doc.getString("reason");
            String label = identifier != null && !identifier.isEmpty() ? identifier : doc.getId();
            if (reason != null && !reason.trim().isEmpty()) {
                label += " — " + reason.trim();
            }
            items[i] = label + " (Tap to unblock)";
        }

        new AlertDialog.Builder(this)
                .setTitle("Blocked Users")
                .setItems(items, (dialog, which) -> {
                    DocumentSnapshot target = blockedDocs.get(which);
                    String identifier = target.getString("blockedIdentifier");
                    confirmUnblockUser(target.getId(), identifier != null ? identifier : target.getId());
                })
                .setPositiveButton("Block a User", (dialog, which) -> showBlockUserInputDialog())
                .setNegativeButton("Close", null)
                .show();
    }

    private void showBlockUserInputDialog() {
        LinearLayout container = createDialogColumn();
        EditText etTarget = new EditText(this);
        etTarget.setHint("Username or User ID");
        EditText etReason = new EditText(this);
        etReason.setHint("Reason (optional)");
        container.addView(etTarget);
        container.addView(etReason);

        new AlertDialog.Builder(this)
                .setTitle("Block User")
                .setMessage("Enter the username or user ID of the account to block.")
                .setView(container)
                .setPositiveButton("Block", (dialog, which) -> {
                    String identifier = etTarget.getText().toString().trim();
                    String reason = etReason.getText().toString().trim();
                    if (identifier.isEmpty()) {
                        Toast.makeText(this, "Please enter a username or user ID.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    setLoading(true);
                    userRepository.blockUser(identifier, reason)
                            .addOnSuccessListener(unused -> {
                                setLoading(false);
                                Toast.makeText(this, "Blocked " + identifier, Toast.LENGTH_SHORT).show();
                            })
                            .addOnFailureListener(e -> {
                                setLoading(false);
                                Toast.makeText(this,
                                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Could not block user.",
                                        Toast.LENGTH_LONG).show();
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmUnblockUser(String docId, String displayName) {
        new AlertDialog.Builder(this)
                .setTitle("Unblock " + displayName + "?")
                .setPositiveButton("Unblock", (dialog, which) -> {
                    setLoading(true);
                    userRepository.unblockUser(docId)
                            .addOnSuccessListener(unused -> {
                                setLoading(false);
                                Toast.makeText(this, "Unblocked " + displayName, Toast.LENGTH_SHORT).show();
                            })
                            .addOnFailureListener(e -> {
                                setLoading(false);
                                Toast.makeText(this,
                                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Could not unblock user.",
                                        Toast.LENGTH_LONG).show();
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showReportUserDialog() {
        LinearLayout container = createDialogColumn();
        EditText etReportedUser = new EditText(this);
        etReportedUser.setHint("Username or User ID to report");

        Spinner spinnerReason = new Spinner(this);
        String[] reasons = {
                "Harassment or Bullying",
                "Spam or Scam",
                "Inappropriate Content",
                "Safety Concern",
                "Other"
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, reasons);
        spinnerReason.setAdapter(adapter);

        EditText etDetails = new EditText(this);
        etDetails.setHint("Additional details (optional)");
        etDetails.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);

        container.addView(etReportedUser);
        container.addView(spinnerReason);
        container.addView(etDetails);

        new AlertDialog.Builder(this)
                .setTitle("Report User")
                .setMessage("Reports are reviewed privately and cannot be viewed by other users.")
                .setView(container)
                .setPositiveButton("Submit Report", (dialog, which) -> {
                    String target = etReportedUser.getText().toString().trim();
                    String reason = spinnerReason.getSelectedItem() != null
                            ? spinnerReason.getSelectedItem().toString()
                            : "Other";
                    String details = etDetails.getText().toString().trim();

                    if (target.isEmpty()) {
                        Toast.makeText(this, "Please enter the username or user ID.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    setLoading(true);
                    userRepository.submitUserReport(target, reason, details)
                            .addOnSuccessListener(unused -> {
                                setLoading(false);
                                Toast.makeText(this, "Report submitted. Thank you.", Toast.LENGTH_LONG).show();
                            })
                            .addOnFailureListener(e -> {
                                setLoading(false);
                                Toast.makeText(this,
                                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Could not submit report.",
                                        Toast.LENGTH_LONG).show();
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showDeleteAccountDialog() {
        LinearLayout container = createDialogColumn();
        EditText etPassword = new EditText(this);
        etPassword.setHint("Enter your current password");
        etPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        container.addView(etPassword);

        new AlertDialog.Builder(this)
                .setTitle("Delete Account")
                .setMessage("This permanently deletes your account, profile, saved events, and settings. Enter your password to confirm.")
                .setView(container)
                .setPositiveButton("Delete Permanently", (dialog, which) -> {
                    String password = etPassword.getText().toString();
                    if (password.isEmpty()) {
                        Toast.makeText(this, "Password is required to delete your account.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    setLoading(true);
                    userRepository.deleteCurrentAccount(password)
                            .addOnSuccessListener(unused -> {
                                setLoading(false);
                                Toast.makeText(this, "Account deleted.", Toast.LENGTH_LONG).show();
                                redirectToLogin();
                            })
                            .addOnFailureListener(e -> {
                                setLoading(false);
                                Toast.makeText(this,
                                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Could not delete account.",
                                        Toast.LENGTH_LONG).show();
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private LinearLayout createDialogColumn() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);
        return layout;
    }

    private boolean getBooleanOrDefault(Map<String, Object> data, String key, boolean fallback) {
        if (data == null || !data.containsKey(key)) {
            return fallback;
        }
        Object val = data.get(key);
        return val instanceof Boolean ? (Boolean) val : fallback;
    }

    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        buttonSaveChanges.setEnabled(!loading);
    }

    private void redirectToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
