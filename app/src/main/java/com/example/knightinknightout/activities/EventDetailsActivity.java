package com.example.knightinknightout.activities;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.example.knightinknightout.R;
import com.example.knightinknightout.models.Event;
import com.example.knightinknightout.repositories.*;
import com.example.knightinknightout.utils.BottomNavHelper;
import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public abstract class EventDetailsActivity extends AppCompatActivity {
    protected abstract int layout();
    private String id, uid;
    private Event event;
    private final EventRepository events = new EventRepository();
    private final ParticipationRepository participation = new ParticipationRepository();
    private final UserRepository users = new UserRepository();
    private Button join, save, follow;
    private TextView status;
    private LinearLayout requests;
    private int generation;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMM d, yyyy • h:mm a", Locale.US).withZone(ZoneId.of("America/New_York"));
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); EdgeToEdge.enable(this); setContentView(layout());
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v,i) -> {
            androidx.core.graphics.Insets b = i.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(b.left,b.top,b.right,b.bottom); return i;
        });
        id = getIntent().getStringExtra("eventId");
        status = findViewById(R.id.detailStatus); join = findViewById(R.id.detailJoin);
        save = findViewById(R.id.detailSave); follow = findViewById(R.id.detailFollow);
        requests = findViewById(R.id.detailRequests);
        findViewById(R.id.detailBack).setOnClickListener(v -> finish());
        status.setOnClickListener(v -> load());
        BottomNavHelper.setup(this, -1);
    }
    @Override protected void onResume() { super.onResume(); load(); }
    private void load() {
        final int g = ++generation;
        findViewById(R.id.detailContent).setVisibility(View.GONE);
        status.setVisibility(View.VISIBLE); status.setText("Loading event…");
        if (id == null || id.trim().isEmpty() || FirebaseAuth.getInstance().getCurrentUser() == null) { status.setText("Sign in and select an event."); return; }
        uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        FirebaseFirestore.getInstance().collection("events").document(id).get(Source.SERVER)
            .addOnSuccessListener(this, doc -> {
                if (g != generation) return;
                event = doc.toObject(Event.class);
                if (event == null) { status.setText("Event not found."); return; }
                render(g);
            }).addOnFailureListener(this, e -> { if (g == generation) status.setText("Unable to load event. Tap to retry."); });
    }
    private String fmt(Timestamp t) { return t == null ? "Not set" : DATE.format(t.toDate().toInstant()); }
    private String safe(String s) { return s == null ? "" : s; }
    private void text(int view, String value) { ((TextView)findViewById(view)).setText(value); }
    private void render(int g) {
        boolean host = uid.equals(event.getHostUserId());
        boolean active = Event.ACTIVE.equals(event.getStatus()) && event.getEndTime() != null && event.getEndTime().compareTo(Timestamp.now()) > 0;
        boolean study = Event.KNIGHT_IN.equals(event.getEventType());
        text(R.id.detailHeading, study ? "Study Session" : "Activity Details");
        text(R.id.detailTitle, (study ? safe(event.getCourseCode()) + " — " : "") + safe(event.getEventName()));
        text(R.id.detailInfo, (study ? "Professor: " + safe(event.getProfessorName()) : "Category: " + safe(event.getCategory()))
            + "\nStarts: " + fmt(event.getStartTime()) + "\nEnds: " + fmt(event.getEndTime())
            + "\nLocation: " + safe(event.getLocation()) + "\nParticipants: " + event.getParticipantCount() + (event.getMaxParticipants() == 0 ? " (unlimited)" : "/" + event.getMaxParticipants())
            + "\nVibe: " + safe(event.getVibe()) + "\nCost: " + (event.getCost() == 0 ? "Free" : String.format(Locale.US,"$%.2f",event.getCost()))
            + "\nJoining: " + safe(event.getJoinType()) + "\nStatus: " + safe(event.getStatus()));
        text(R.id.detailDescription, safe(event.getDescription()));
        final TextView info = findViewById(R.id.detailInfo);
        final String baseInfo = info.getText().toString();
        final String[] hostName = {"Event Host"};
        PublicProfileRepository.displayName(event.getHostUserId()).addOnSuccessListener(this, name -> {
            if (g != generation) return;
            hostName[0] = name;
            info.setText("Host: " + name + "\n" + baseInfo);
        });
        status.setVisibility(View.GONE); findViewById(R.id.detailContent).setVisibility(View.VISIBLE);
        requests.removeAllViews(); join.setEnabled(false); save.setEnabled(false); follow.setEnabled(false);
        follow.setVisibility(host ? View.GONE : View.VISIBLE);
        users.isEventSaved(id).addOnSuccessListener(this, saved -> { if(g != generation) return; save.setText(saved ? "Unsave Event" : "Save Event"); save.setEnabled(true); save.setOnClickListener(v -> run(saved ? users.unsaveEvent(id) : users.saveEvent(id))); });
        if (!host) users.isFollowingHost(event.getHostUserId()).addOnSuccessListener(this, following -> { if(g != generation) return; follow.setText(following ? "Unfollow Host" : "Follow Host"); follow.setEnabled(true); follow.setOnClickListener(v -> run(following ? users.unfollowHost(event.getHostUserId()) : users.followHost(event.getHostUserId(), hostName[0]))); });
        View edit = findViewById(R.id.detailEdit);
        edit.setVisibility(host && active && event.getStartTime() != null && event.getStartTime().compareTo(Timestamp.now()) > 0 ? View.VISIBLE : View.GONE);
        edit.setOnClickListener(v -> {
            android.content.Intent intent = new android.content.Intent(this, CreateEventActivity.class);
            intent.putExtra("editEventId", id); startActivity(intent);
        });
        findViewById(R.id.detailMyEvents).setOnClickListener(v -> startActivity(new android.content.Intent(this, MyEventsActivity.class)));
        if (host) {
            join.setText(active ? "Cancel Event" : "Event closed"); join.setEnabled(active);
            join.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("Cancel this event?").setNegativeButton("No",null).setPositiveButton("Cancel event",(d,w)->run(events.cancelEvent(id))).show());
            if (active && Event.APPROVAL.equals(event.getJoinType())) participation.requests(id).addOnSuccessListener(this, result -> {
                if(g != generation) return;
                for (DocumentSnapshot req : result) {
                    TextView label = new TextView(this); label.setTextColor(getColor(R.color.app_white)); label.setText("Request: " + req.getId()); requests.addView(label);
                    PublicProfileRepository.displayName(req.getId()).addOnSuccessListener(this, name -> {
                        if (g == generation && !"Event Host".equals(name)) label.setText("Request: " + name);
                    });
                    Button approve = new Button(this); approve.setText("Approve"); requests.addView(approve); approve.setOnClickListener(v -> run(participation.change(id,req.getId(),"APPROVE")));
                    Button reject = new Button(this); reject.setText("Reject"); requests.addView(reject); reject.setOnClickListener(v -> run(participation.change(id,req.getId(),"REJECT")));
                }
            }).addOnFailureListener(this, e -> Toast.makeText(this,"Unable to load requests",Toast.LENGTH_LONG).show());
        } else participation.membership(id,uid).addOnSuccessListener(this, member -> {
            if(g != generation) return;
            String state = member.getString("status");
            if (member.exists()) {
                join.setText("JOINED".equals(state) ? "Leave Event" : "PENDING".equals(state) ? "Cancel Request" : "Rejected — Clear Request");
                join.setEnabled(true); join.setOnClickListener(v -> run(participation.change(id,uid,"LEAVE")));
            } else {
                boolean full = event.getMaxParticipants() > 0 && event.getParticipantCount() >= event.getMaxParticipants();
                join.setText(!active ? "Event closed" : full ? "Event full" : Event.APPROVAL.equals(event.getJoinType()) ? "Request to Join" : "Join Event");
                join.setEnabled(active && !full); join.setOnClickListener(v -> run(participation.change(id,uid,"JOIN")));
            }
        }).addOnFailureListener(this,e -> { if(g == generation) join.setText("Unable to check membership"); });
    }
    private void run(Task<Void> task) {
        ++generation; findViewById(R.id.detailContent).setVisibility(View.GONE); status.setVisibility(View.VISIBLE); status.setText("Saving…");
        task.addOnSuccessListener(this, v -> load()).addOnFailureListener(this, e -> { Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show(); load(); });
    }
}
