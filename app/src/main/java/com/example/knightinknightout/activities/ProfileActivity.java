package com.example.knightinknightout.activities;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.knightinknightout.R;
import com.example.knightinknightout.models.User;
import com.example.knightinknightout.repositories.UserRepository;
import com.example.knightinknightout.utils.BottomNavHelper;
import com.google.firebase.auth.FirebaseUser;

import java.util.List;

/**
 * Displays the authenticated user's profile information, Firebase-verified UCF status,
 * live hosted event count, and actions for editing, settings, and logout
 */
public class ProfileActivity extends AppCompatActivity {

    private UserRepository userRepository;
    private ProgressBar progressBar;
    private TextView tvDisplayName;
    private TextView tvUsername;
    private TextView tvVerificationStatus;
    private Button btnVerifyUcf;
    private TextView tvMajor;
    private TextView tvYear;
    private TextView tvInterests;
    private TextView tvSocialStyle;
    private TextView tvHostedCount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        userRepository = new UserRepository();
        if (!userRepository.isSignedIn()) {
            redirectToLogin();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_profile);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        BottomNavHelper.setup(this, R.id.navProfile);

        progressBar = findViewById(R.id.progressBar);
        tvDisplayName = findViewById(R.id.tvDisplayName);
        tvUsername = findViewById(R.id.tvUsername);
        tvVerificationStatus = findViewById(R.id.tvVerificationStatus);
        btnVerifyUcf = findViewById(R.id.btnVerifyUcf);
        tvMajor = findViewById(R.id.tvMajor);
        tvYear = findViewById(R.id.tvYear);
        tvInterests = findViewById(R.id.tvInterests);
        tvSocialStyle = findViewById(R.id.tvSocialStyle);
        tvHostedCount = findViewById(R.id.tvHostedCount);

        TextView btnBack = findViewById(R.id.btnBack);
        TextView btnSettings = findViewById(R.id.btnSettings);
        Button btnMyEvents = findViewById(R.id.btnMyEvents);
        Button btnEditProfile = findViewById(R.id.btnEditProfile);
        Button btnLogout = findViewById(R.id.btnLogout);

        btnBack.setOnClickListener(v -> finish());
        btnSettings.setOnClickListener(v ->
                startActivity(new Intent(ProfileActivity.this, SettingsActivity.class)));
        btnMyEvents.setOnClickListener(v ->
                startActivity(new Intent(ProfileActivity.this, MyEventsActivity.class)));
        btnEditProfile.setOnClickListener(v ->
                startActivity(new Intent(ProfileActivity.this, EditProfileActivity.class)));
        btnVerifyUcf.setOnClickListener(v -> sendVerificationEmail());
        btnLogout.setOnClickListener(v -> {
            userRepository.logout();
            redirectToLogin();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!userRepository.isSignedIn()) {
            redirectToLogin();
            return;
        }
        refreshAndLoadProfile();
    }

    private void refreshAndLoadProfile() {
        progressBar.setVisibility(View.VISIBLE);
        userRepository.refreshUcfVerificationStatus()
                .addOnCompleteListener(task -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (!task.isSuccessful()) {
                        Exception e = task.getException();
                        String msg = e != null && e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Could not sync verification status.";
                        Toast.makeText(ProfileActivity.this, msg, Toast.LENGTH_LONG).show();
                    }
                    boolean authVerified = task.isSuccessful() && Boolean.TRUE.equals(task.getResult());
                    loadUserProfile(authVerified);
                    loadHostedEventCount();
                });
    }

    private void loadUserProfile(boolean authVerified) {
        userRepository.getCurrentUserProfile()
                .addOnSuccessListener(user -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    progressBar.setVisibility(View.GONE);
                    if (user != null) {
                        bindUser(user, authVerified);
                    } else {
                        tvDisplayName.setText("Profile Not Found");
                        bindAuthVerificationStatus(authVerified);
                    }
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    progressBar.setVisibility(View.GONE);
                    String message = e.getLocalizedMessage() != null
                            ? e.getLocalizedMessage()
                            : "Failed to load profile.";
                    Toast.makeText(ProfileActivity.this, message, Toast.LENGTH_LONG).show();
                });
    }

    private void loadHostedEventCount() {
        String uid = userRepository.getCurrentUid();
        if (uid == null) {
            return;
        }
        userRepository.getHostedEventCount(uid)
                .addOnSuccessListener(count -> {
                    if (!isFinishing() && !isDestroyed()) {
                        updateHostedCountText(count != null ? count : 0);
                    }
                });
    }

    private void bindUser(User user, boolean authVerified) {
        String fullName = user.getFullName();
        tvDisplayName.setText(!fullName.isEmpty() ? fullName : "Knight");

        String username = user.getUsername();
        tvUsername.setText(username != null && !username.trim().isEmpty() ? "@" + username.trim() : "");

        bindAuthVerificationStatus(authVerified);

        String major = user.getMajor();
        tvMajor.setText("Major: " + (major != null && !major.trim().isEmpty() ? major.trim() : "Not set"));

        String year = user.getYear();
        tvYear.setText("Year: " + (year != null && !year.trim().isEmpty() ? year.trim() : "Not set"));

        List<String> interests = user.getInterests();
        tvInterests.setText(interests != null && !interests.isEmpty()
                ? TextUtils.join(", ", interests)
                : "None added yet");

        String socialStyle = user.getSocialStyle();
        tvSocialStyle.setText(socialStyle != null && !socialStyle.trim().isEmpty()
                ? socialStyle.trim()
                : "Not set");
    }

    private void bindAuthVerificationStatus(boolean authVerified) {
        FirebaseUser currentUser = userRepository.getCurrentUser();
        boolean isEligibleUcfEmail = currentUser != null && UserRepository.isUcfEmail(currentUser.getEmail());
        boolean verifiedByAuth = authVerified
                || (isEligibleUcfEmail && currentUser.isEmailVerified());

        if (verifiedByAuth) {
            tvVerificationStatus.setText("UCF Verified ✔");
            btnVerifyUcf.setVisibility(View.GONE);
        } else if (isEligibleUcfEmail) {
            tvVerificationStatus.setText("UCF Email Not Verified Yet");
            btnVerifyUcf.setVisibility(View.VISIBLE);
        } else {
            tvVerificationStatus.setText("Standard Account (UCF email needed for badge)");
            btnVerifyUcf.setVisibility(View.GONE);
        }
    }

    private void updateHostedCountText(int hosted) {
        tvHostedCount.setText("Hosted: " + hosted + (hosted == 1 ? " Event" : " Events"));
    }

    private void sendVerificationEmail() {
        btnVerifyUcf.setEnabled(false);
        userRepository.sendEmailVerification()
                .addOnSuccessListener(unused -> {
                    btnVerifyUcf.setEnabled(true);
                    Toast.makeText(this,
                            "Verification email sent! Open the link in your UCF inbox, then return here.",
                            Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(e -> {
                    btnVerifyUcf.setEnabled(true);
                    Toast.makeText(this,
                            e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Could not send verification email.",
                            Toast.LENGTH_LONG).show();
                });
    }

    private void redirectToLogin() {
        Intent intent = new Intent(ProfileActivity.this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
