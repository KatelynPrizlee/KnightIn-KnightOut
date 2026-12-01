package com.example.knightinknightout.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knightinknightout.R;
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
import java.util.Locale;
import java.util.Set;

public abstract class EventDiscoveryActivity
        extends AppCompatActivity {

    protected abstract int getLayoutId();

    protected abstract String getEventType();

    private EventRepository repository;
    private UserRepository userRepository;
    private EventAdapter adapter;

    private EditText editSearch;
    private TextView statusView;

    private final List<Event> allEvents =
            new ArrayList<>();
    private final Set<String> savedEventIds =
            new HashSet<>();

    private String selectedCategory = "";

    private TextView selectedCategoryView;

    private boolean loading = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        userRepository = new UserRepository();
        if (!userRepository.isSignedIn()) {
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return;
        }

        EdgeToEdge.enable(this);

        setContentView(getLayoutId());
        BottomNavHelper.setup(this, R.id.navHome);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.main), (v, insets) -> {

                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars());

                    v.setPadding(
                            systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            systemBars.bottom);

                    return insets;
                });

        BottomNavHelper.setup(this, 0);

        repository = new EventRepository();

        editSearch = findViewById(R.id.editSearchEvents);

        statusView = findViewById(R.id.tvEventListStatus);

        RecyclerView recyclerView =
                findViewById(R.id.recyclerEvents);

        recyclerView.setLayoutManager(
                new LinearLayoutManager(this));

        adapter = new EventAdapter(
                this::onEventClicked,
                (event, isSaved) -> AccountEventCardHelper.toggleBookmark(
                        this,
                        userRepository,
                        event.getEventId(),
                        savedEventIds,
                        () -> adapter.setSavedEventIds(savedEventIds)
                )
        );

        recyclerView.setAdapter(adapter);

        findViewById(R.id.btnBack)
                .setOnClickListener(v -> finish());

        findViewById(R.id.btnSearchEvents)
                .setOnClickListener(v -> loadEvents());

        if (Event.KNIGHT_OUT.equals(getEventType())) {

            setupCategoryFilters();
        }
    }

    @Override
    protected void onResume() {

        super.onResume();

        if (!userRepository.isSignedIn()) {
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return;
        }

        loadSavedEventIds();
        loadEvents();
    }

    private void loadSavedEventIds() {
        userRepository.getSavedEventIds()
                .addOnSuccessListener(ids -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    savedEventIds.clear();
                    if (ids != null) {
                        savedEventIds.addAll(ids);
                    }
                    adapter.setSavedEventIds(savedEventIds);
                });
    }

    // Retrieve events from Firestore
    private void loadEvents() {

        if (loading) {
            return;
        }

        loading = true;

        statusView.setVisibility(View.VISIBLE);
        statusView.setText("Loading events...");

        repository.getEventsByType(getEventType())
                .addOnSuccessListener(result -> {

                    loading = false;

                    if (isFinishing() || isDestroyed()) {
                        return;
                    }

                    allEvents.clear();

                    for (DocumentSnapshot document
                            : result.getDocuments()) {

                        Event event =
                                document.toObject(Event.class);

                        if (event != null) {

                            event.setEventId(document.getId());

                            allEvents.add(event);
                        }
                    }

                    applyFilters();

                })
                .addOnFailureListener(error -> {

                    loading = false;

                    if (isFinishing() || isDestroyed()) {
                        return;
                    }

                    adapter.setEvents(new ArrayList<>());

                    statusView.setVisibility(View.VISIBLE);

                    statusView.setText(
                            "Unable to load events.\n"
                                    + "Press Search to retry.");

                    Toast.makeText(
                            this,
                            error.getMessage(),
                            Toast.LENGTH_LONG
                    ).show();
                });
    }

    private String normalize(String text) {

        return text == null
                ? ""
                : text.trim().toLowerCase(Locale.ROOT);
    }

    // Search and category filtering
    private void applyFilters() {

        String search = normalize(
                editSearch.getText().toString());

        List<Event> filteredEvents = new ArrayList<>();

        Timestamp now = Timestamp.now();

        for (Event event : allEvents) {

            // Exclude events that have already ended
            if (event.getEndTime() == null
                    || event.getEndTime().compareTo(now) <= 0) {

                continue;
            }

            if (!selectedCategory.isEmpty()
                    && !selectedCategory.equals(
                    event.getCategory())) {

                continue;
            }

            String searchableText =
                    normalize(event.getEventName()) + " "
                            + normalize(event.getCourseCode()) + " "
                            + normalize(event.getCategory()) + " "
                            + normalize(event.getDescription()) + " "
                            + normalize(event.getLocation()) + " "
                            + normalize(event.getProfessorName());

            if (searchableText.contains(search)) {

                filteredEvents.add(event);
            }
        }

        // Show the earliest events first
        filteredEvents.sort((first, second) -> {

            if (first.getStartTime() == null) {
                return second.getStartTime() == null ? 0 : 1;
            }

            if (second.getStartTime() == null) {
                return -1;
            }

            return first.getStartTime()
                    .compareTo(second.getStartTime());
        });

        adapter.setEvents(filteredEvents);

        if (filteredEvents.isEmpty()) {

            statusView.setVisibility(View.VISIBLE);

            statusView.setText("No matching events found.");

        } else {

            statusView.setVisibility(View.GONE);
        }
    }

    private void setupCategoryFilters() {

        bindCategory(R.id.filterGaming, "Gaming");
        bindCategory(R.id.filterFood, "Food");
        bindCategory(R.id.filterSports, "Sports");
        bindCategory(R.id.filterChill, "Chill");
        bindCategory(R.id.filterParty, "Party");
        bindCategory(R.id.filterOther, "Other");
    }

    private void bindCategory(int viewId, String category) {

        TextView view = findViewById(viewId);

        view.setOnClickListener(v -> {

            if (selectedCategoryView != null) {

                selectedCategoryView.setBackgroundResource(
                        R.drawable.bg_filter);

                selectedCategoryView.setTextColor(
                        getColor(R.color.app_white));
            }

            // Clicking the selected category again clears it
            if (selectedCategory.equals(category)) {

                selectedCategory = "";
                selectedCategoryView = null;

            } else {

                selectedCategory = category;
                selectedCategoryView = view;

                view.setBackgroundResource(
                        R.drawable.bg_search_button);

                view.setTextColor(
                        getColor(R.color.app_dark_text));
            }

            if (!loading) {
                applyFilters();
            }
        });
    }

    private void onEventClicked(Event event) {
       AccountEventCardHelper.openEventDetails(
                this, event.getEventType(), event.getEventId());
    }
}
