package com.example.knightinknightout.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.knightinknightout.R;
import com.example.knightinknightout.repositories.PublicProfileRepository;
import com.example.knightinknightout.repositories.UserRepository;
import com.example.knightinknightout.utils.AccountEventCardHelper;
import com.example.knightinknightout.utils.BottomNavHelper;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Displays active events created by hosts the signed-in user follows, with quick unfollow and bookmark toggles.
 */
public class FollowingActivity extends AppCompatActivity {

    private UserRepository userRepository;
    private ProgressBar progressBar;
    private TextView tvEmptyState;
    private LinearLayout followingEventsContainer;

    private final Map<String, String> followedHostNames = new HashMap<>();
    private final Set<String> savedEventIds = new HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        userRepository = new UserRepository();
        if (!userRepository.isSignedIn()) {
            redirectToLogin();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_following);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        BottomNavHelper.setup(this, R.id.navFollowing);

        progressBar = findViewById(R.id.progressBar);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        followingEventsContainer = findViewById(R.id.followingEventsContainer);

        TextView btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!userRepository.isSignedIn()) {
            redirectToLogin();
            return;
        }
        loadFollowingFeed();
    }

    private void loadFollowingFeed() {
        progressBar.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.GONE);
        followingEventsContainer.removeAllViews();
        followedHostNames.clear();
        savedEventIds.clear();

        userRepository.getFollowedHosts()
                .addOnSuccessListener(hosts -> {
                    if (hosts == null || hosts.isEmpty()) {
                        progressBar.setVisibility(View.GONE);
                        tvEmptyState.setText("You aren't following any hosts yet.");
                        tvEmptyState.setVisibility(View.VISIBLE);
                        return;
                    }
                    for (DocumentSnapshot hostDoc : hosts) {
                        String hostUid = hostDoc.getString("hostUid");
                        if (hostUid == null || hostUid.trim().isEmpty()) {
                            hostUid = hostDoc.getId();
                        }
                        String hostName = hostDoc.getString("hostName");
                        followedHostNames.put(hostUid,
                                hostName != null && !hostName.trim().isEmpty() ? hostName.trim() : "Host");
                    }
                    loadSavedIdsThenFeed();
                })
                .addOnFailureListener(e -> {
                    progressBar.setVisibility(View.GONE);
                    tvEmptyState.setText("Unable to load followed hosts.");
                    tvEmptyState.setVisibility(View.VISIBLE);
                    Toast.makeText(this,
                            e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to load following list.",
                            Toast.LENGTH_LONG).show();
                });
    }

    private void loadSavedIdsThenFeed() {
        userRepository.getSavedEventIds()
                .addOnCompleteListener(savedTask -> {
                    if (savedTask.isSuccessful() && savedTask.getResult() != null) {
                        savedEventIds.addAll(savedTask.getResult());
                    }
                    com.example.knightinknightout.repositories.PublicProfileRepository.blockedHostIds()
                            .onSuccessTask(blocked -> userRepository.getFollowingFeedEvents().onSuccessTask(events -> {
                                List<DocumentSnapshot> visible = new java.util.ArrayList<>();
                                for (DocumentSnapshot doc : events)
                                    if (!blocked.contains(doc.getString("hostUserId"))) visible.add(doc);
                                return com.google.android.gms.tasks.Tasks.forResult(visible);
                            }))
                            .addOnSuccessListener(events -> {
                                progressBar.setVisibility(View.GONE);
                                renderFeedEvents(events);
                            })
                            .addOnFailureListener(e -> {
                                progressBar.setVisibility(View.GONE);
                                tvEmptyState.setText("Unable to load events from followed hosts.");
                                tvEmptyState.setVisibility(View.VISIBLE);
                                Toast.makeText(this,
                                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to load feed.",
                                        Toast.LENGTH_LONG).show();
                            });
                });
    }

    private void renderFeedEvents(List<DocumentSnapshot> events) {
        followingEventsContainer.removeAllViews();
        List<DocumentSnapshot> activeUpcoming = new java.util.ArrayList<>();
        com.google.firebase.Timestamp now = com.google.firebase.Timestamp.now();
        if (events != null) {
            for (DocumentSnapshot doc : events) {
                com.google.firebase.Timestamp endTime = doc.getTimestamp("endTime");
                if (endTime == null || endTime.compareTo(now) > 0) {
                    activeUpcoming.add(doc);
                }
            }
        }
        if (activeUpcoming.isEmpty()) {
            tvEmptyState.setText("No upcoming events from the hosts you follow yet.");
            tvEmptyState.setVisibility(View.VISIBLE);
            return;
        }
        activeUpcoming.sort((first, second) -> {
            com.google.firebase.Timestamp t1 = first.getTimestamp("startTime");
            com.google.firebase.Timestamp t2 = second.getTimestamp("startTime");
            if (t1 == null) {
                return t2 == null ? 0 : 1;
            }
            if (t2 == null) {
                return -1;
            }
            return t1.compareTo(t2);
        });
        tvEmptyState.setVisibility(View.GONE);

        for (DocumentSnapshot doc : activeUpcoming) {
            View card = AccountEventCardHelper.inflateEventCard(this, followingEventsContainer, doc);

            String hostUid = doc.getString("hostUserId");
            String hostName = hostUid != null && followedHostNames.containsKey(hostUid)
                    ? followedHostNames.get(hostUid)
                    : "Host";

            View hostHeader = card.findViewById(R.id.layoutHostHeader);
            TextView tvFromHost = card.findViewById(R.id.tvFromHost);
            TextView btnUnfollowHost = card.findViewById(R.id.btnUnfollowHost);
            ImageView ivBookmark = card.findViewById(R.id.ivBookmarkAction);

            hostHeader.setVisibility(View.VISIBLE);
            tvFromHost.setText("From: " + hostName);
            PublicProfileRepository.displayName(hostUid).addOnSuccessListener(this, name -> {
                if (!"Event Host".equals(name)) tvFromHost.setText("From: " + name);
            });

            if (hostUid != null) {
                final String targetHostUid = hostUid;
                final String targetHostName = hostName;
                btnUnfollowHost.setOnClickListener(v -> confirmUnfollow(targetHostUid, targetHostName));
            }

            String eventId = doc.getString("eventId");
            if (eventId == null || eventId.trim().isEmpty()) {
                eventId = doc.getId();
            }
            final String targetEventId = eventId;
            ivBookmark.setVisibility(View.VISIBLE);
            AccountEventCardHelper.updateBookmarkTint(ivBookmark, savedEventIds.contains(targetEventId));
            ivBookmark.setOnClickListener(v -> toggleBookmark(targetEventId, ivBookmark));

            followingEventsContainer.addView(card);
        }
    }

    private void toggleBookmark(String eventId, ImageView ivBookmark) {
        AccountEventCardHelper.toggleBookmark(this, userRepository, eventId, savedEventIds,
                () -> AccountEventCardHelper.updateBookmarkTint(ivBookmark, savedEventIds.contains(eventId)));
    }

    private void confirmUnfollow(String hostUid, String hostName) {
        new AlertDialog.Builder(this)
                .setTitle("Unfollow " + hostName + "?")
                .setMessage("Their events will no longer appear in your Following feed.")
                .setPositiveButton("Unfollow", (dialog, which) ->
                        userRepository.unfollowHost(hostUid)
                                .addOnSuccessListener(unused -> {
                                    Toast.makeText(this, "Unfollowed " + hostName, Toast.LENGTH_SHORT).show();
                                    loadFollowingFeed();
                                })
                                .addOnFailureListener(e ->
                                        Toast.makeText(this,
                                                e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Could not unfollow.",
                                                Toast.LENGTH_LONG).show()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void redirectToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
