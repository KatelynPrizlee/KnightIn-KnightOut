package com.example.knightinknightout;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knightinknightout.activities.KnightInActivity;
import com.example.knightinknightout.activities.KnightOutActivity;
import com.example.knightinknightout.activities.LoginActivity;
import com.example.knightinknightout.adapters.EventAdapter;
import com.example.knightinknightout.models.Event;
import com.example.knightinknightout.repositories.EventRepository;
import com.example.knightinknightout.repositories.UserRepository;
import com.example.knightinknightout.utils.AccountEventCardHelper;
import com.example.knightinknightout.utils.BottomNavHelper;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Home dashboard w/ mode selection upcoming eventsbookmark toggles and bottom navigation
 */
public class MainActivity extends AppCompatActivity {

    private static final int MAX_UPCOMING_EVENTS = 5;

    private UserRepository userRepository;
    private EventRepository eventRepository;
    private EventAdapter upcomingAdapter;
    private TextView tvUpcomingStatus;
    private final Set<String> savedEventIds = new HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        userRepository = new UserRepository();
        if (redirectToLoginIfSignedOut()) {
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        eventRepository = new EventRepository();

        BottomNavHelper.setup(this, R.id.navHome);

        findViewById(R.id.cardKnightIn).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, KnightInActivity.class)));
        findViewById(R.id.cardKnightOut).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, KnightOutActivity.class)));

        tvUpcomingStatus = findViewById(R.id.tvUpcomingStatus);
        RecyclerView recyclerUpcoming = findViewById(R.id.recyclerUpcomingEvents);
        recyclerUpcoming.setLayoutManager(new LinearLayoutManager(this));
        upcomingAdapter = new EventAdapter(
                event -> AccountEventCardHelper.openEventDetails(
                        MainActivity.this, event.getEventType(), event.getEventId()),
                (event, isSaved) -> AccountEventCardHelper.toggleBookmark(
                        MainActivity.this,
                        userRepository,
                        event.getEventId(),
                        savedEventIds,
                        () -> upcomingAdapter.setSavedEventIds(savedEventIds)
                )
        );
        recyclerUpcoming.setAdapter(upcomingAdapter);
    }

    @Override
    protected void onStart() {
        super.onStart();
        redirectToLoginIfSignedOut();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (redirectToLoginIfSignedOut()) {
            return;
        }
        com.example.knightinknightout.repositories.PublicProfileRepository.syncCurrentUser();
        loadHomeData();
    }

    private void loadHomeData() {
        tvUpcomingStatus.setVisibility(View.VISIBLE);
        tvUpcomingStatus.setText("Loading upcoming events...");

        userRepository.getSavedEventIds()
                .addOnSuccessListener(ids -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    savedEventIds.clear();
                    if (ids != null) {
                        savedEventIds.addAll(ids);
                    }
                    upcomingAdapter.setSavedEventIds(savedEventIds);
                });

        com.example.knightinknightout.repositories.PublicProfileRepository.blockedHostIds()
                .onSuccessTask(blocked -> eventRepository.getAllActiveEvents().onSuccessTask(result -> {
                    java.util.List<DocumentSnapshot> visible = new ArrayList<>();
                    for (DocumentSnapshot doc : result.getDocuments())
                        if (!blocked.contains(doc.getString("hostUserId"))) visible.add(doc);
                    return com.google.android.gms.tasks.Tasks.forResult(visible);
                }))
                .addOnSuccessListener(result -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    List<Event> upcoming = new ArrayList<>();
                    Timestamp now = Timestamp.now();
                    for (DocumentSnapshot doc : result) {
                        Event event = doc.toObject(Event.class);
                        if (event != null) {
                            event.setEventId(doc.getId());
                            if (event.getEndTime() != null && event.getEndTime().compareTo(now) > 0) {
                                upcoming.add(event);
                            }
                        }
                    }

                    upcoming.sort((first, second) -> {
                        if (first.getStartTime() == null) {
                            return second.getStartTime() == null ? 0 : 1;
                        }
                        if (second.getStartTime() == null) {
                            return -1;
                        }
                        return first.getStartTime().compareTo(second.getStartTime());
                    });

                    if (upcoming.size() > MAX_UPCOMING_EVENTS) {
                        upcoming = new ArrayList<>(upcoming.subList(0, MAX_UPCOMING_EVENTS));
                    }

                    upcomingAdapter.setEvents(upcoming);
                    if (upcoming.isEmpty()) {
                        tvUpcomingStatus.setVisibility(View.VISIBLE);
                        tvUpcomingStatus.setText("No upcoming events yet.");
                    } else {
                        tvUpcomingStatus.setVisibility(View.GONE);
                    }
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    upcomingAdapter.setEvents(new ArrayList<>());
                    tvUpcomingStatus.setVisibility(View.VISIBLE);
                    tvUpcomingStatus.setText("Unable to load upcoming events.");
                    Toast.makeText(MainActivity.this,
                            e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to load events.",
                            Toast.LENGTH_LONG).show();
                });
    }

    private boolean redirectToLoginIfSignedOut() {
        if (!userRepository.isSignedIn()) {
            startActivity(new Intent(MainActivity.this, LoginActivity.class));
            finish();
            return true;
        }
        return false;
    }
}
