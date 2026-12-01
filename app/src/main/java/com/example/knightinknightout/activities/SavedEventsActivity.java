package com.example.knightinknightout.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.knightinknightout.R;
import com.example.knightinknightout.repositories.UserRepository;
import com.example.knightinknightout.utils.AccountEventCardHelper;
import com.example.knightinknightout.utils.BottomNavHelper;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.List;

/**
 * Displays events bookmarked by the signed-in user and allows removing bookmarks.
 */
public class SavedEventsActivity extends AppCompatActivity {

    private UserRepository userRepository;
    private ProgressBar progressBar;
    private TextView tvEmptyState;
    private LinearLayout savedEventsContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        userRepository = new UserRepository();
        if (!userRepository.isSignedIn()) {
            redirectToLogin();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_saved_events);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        BottomNavHelper.setup(this, R.id.navSaved);

        progressBar = findViewById(R.id.progressBar);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        savedEventsContainer = findViewById(R.id.savedEventsContainer);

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
        loadSavedEvents();
    }

    private void loadSavedEvents() {
        progressBar.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.GONE);
        savedEventsContainer.removeAllViews();

        userRepository.getSavedEvents()
                .addOnSuccessListener(events -> {
                    progressBar.setVisibility(View.GONE);
                    renderSavedEvents(events);
                })
                .addOnFailureListener(e -> {
                    progressBar.setVisibility(View.GONE);
                    tvEmptyState.setText("Unable to load saved events.");
                    tvEmptyState.setVisibility(View.VISIBLE);
                    Toast.makeText(this,
                            e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to load saved events.",
                            Toast.LENGTH_LONG).show();
                });
    }

    private void renderSavedEvents(List<DocumentSnapshot> events) {
        savedEventsContainer.removeAllViews();
        if (events == null || events.isEmpty()) {
            tvEmptyState.setText("You haven't saved any events yet.");
            tvEmptyState.setVisibility(View.VISIBLE);
            return;
        }
        tvEmptyState.setVisibility(View.GONE);

        for (DocumentSnapshot doc : events) {
            View card = AccountEventCardHelper.inflateEventCard(this, savedEventsContainer, doc);
            TextView btnRemove = card.findViewById(R.id.btnRemoveAction);
            btnRemove.setVisibility(View.VISIBLE);

            String eventId = doc.getString("eventId");
            if (eventId == null || eventId.trim().isEmpty()) {
                eventId = doc.getId();
            }
            final String targetEventId = eventId;
            btnRemove.setOnClickListener(v -> removeSavedEvent(targetEventId, card));

            savedEventsContainer.addView(card);
        }
    }

    private void removeSavedEvent(String eventId, View cardView) {
        userRepository.unsaveEvent(eventId)
                .addOnSuccessListener(unused -> {
                    savedEventsContainer.removeView(cardView);
                    if (savedEventsContainer.getChildCount() == 0) {
                        tvEmptyState.setText("You haven't saved any events yet.");
                        tvEmptyState.setVisibility(View.VISIBLE);
                    }
                    Toast.makeText(this, "Removed from Saved Events.", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this,
                                e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Could not remove saved event.",
                                Toast.LENGTH_LONG).show());
    }

    private void redirectToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
