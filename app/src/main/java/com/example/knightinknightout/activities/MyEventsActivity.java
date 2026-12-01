package com.example.knightinknightout.activities;

import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.knightinknightout.R;
import com.example.knightinknightout.adapters.EventAdapter;
import com.example.knightinknightout.models.Event;
import com.example.knightinknightout.utils.BottomNavHelper;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import java.util.*;

public class MyEventsActivity extends AppCompatActivity {
    private final List<Event> hosted = new ArrayList<>(), joined = new ArrayList<>(), pending = new ArrayList<>();
    private EventAdapter adapter;
    private TextView status;
    private int tab = 0, generation = 0;
    private boolean loading;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); EdgeToEdge.enable(this); setContentView(R.layout.activity_my_events);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v,i) -> {
            androidx.core.graphics.Insets b = i.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(b.left,b.top,b.right,b.bottom); return i;
        });
        BottomNavHelper.setup(this, -1);
        findViewById(R.id.myBack).setOnClickListener(v -> finish());
        status = findViewById(R.id.myStatus);
        status.setOnClickListener(v -> load());
        RecyclerView list = findViewById(R.id.myList);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new EventAdapter(event -> {
            Intent intent = new Intent(this, Event.KNIGHT_IN.equals(event.getEventType()) ? StudyDetailsActivity.class : ActivityDetailsActivity.class);
            intent.putExtra("eventId", event.getEventId()); startActivity(intent);
        });
        list.setAdapter(adapter);
        RadioGroup tabs = findViewById(R.id.myTabs);
        tabs.setOnCheckedChangeListener((group, checked) -> {
            tab = checked == R.id.myJoined ? 1 : checked == R.id.myPending ? 2 : 0;
            if (!loading) render();
        });
    }
    @Override protected void onResume() { super.onResume(); load(); }
    private void load() {
        int g = ++generation;
        loading = true; status.setText("Loading events…"); adapter.setEvents(Collections.emptyList());
        hosted.clear(); joined.clear(); pending.clear();
        if (FirebaseAuth.getInstance().getCurrentUser() == null) { loading = false; status.setText("Sign in first."); return; }
        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        FirebaseFirestore.getInstance().collection("events").get(Source.SERVER).addOnSuccessListener(this, result -> {
            if (g != generation) return;
            List<Task<DocumentSnapshot>> reads = new ArrayList<>();
            List<Event> candidates = new ArrayList<>();
            for (DocumentSnapshot doc : result) {
                Event event = doc.toObject(Event.class);
                if (event == null) continue;
                event.setEventId(doc.getId());
                if (uid.equals(event.getHostUserId())) hosted.add(event);
                else {
                    candidates.add(event);
                    reads.add(doc.getReference().collection("participants").document(uid).get(Source.SERVER));
                }
            }
            if (reads.isEmpty()) { loading = false; render(); return; }
            Tasks.whenAllComplete(reads).addOnSuccessListener(this, ignored -> {
                if (g != generation) return;
                boolean failed = false;
                for (int i=0; i<reads.size(); i++) {
                    Task<DocumentSnapshot> task = reads.get(i);
                    if (!task.isSuccessful()) { failed = true; continue; }
                    String state = task.getResult().getString("status");
                    if ("JOINED".equals(state)) joined.add(candidates.get(i));
                    else if ("PENDING".equals(state)) pending.add(candidates.get(i));
                }
                loading = false; render();
                if (failed) status.setText("Some memberships could not load. Tap to retry.");
            });
        }).addOnFailureListener(this, error -> {
            if (g != generation) return;
            loading = false; status.setText("Unable to load events. Tap to retry.");
        });
    }
    private void render() {
        List<Event> list = tab == 0 ? hosted : tab == 1 ? joined : pending;
        list.sort(Comparator.comparing(Event::getStartTime, Comparator.nullsLast(Comparator.naturalOrder())));
        adapter.setEvents(list);
        status.setText(list.isEmpty() ? "No events in this section." : "Tap an event to view or manage it.");
    }
}
