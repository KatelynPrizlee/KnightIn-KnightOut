package com.example.knightinknightout.repositories;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import com.example.knightinknightout.models.Event;
import java.util.HashMap;
import java.util.Map;

public class ParticipationRepository {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private DocumentReference event(String id) { return db.collection("events").document(id); }
    public Task<DocumentSnapshot> membership(String id, String uid) {
        return event(id).collection("participants").document(uid).get(Source.SERVER);
    }
    public Task<QuerySnapshot> requests(String id) {
        return event(id).collection("participants").whereEqualTo("status", "PENDING").get(Source.SERVER);
    }
    public Task<Void> change(String id, String target, String action) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null)
            return Tasks.forException(new IllegalStateException("Sign in first"));
        String actor = FirebaseAuth.getInstance().getCurrentUser().getUid();
        DocumentReference e = event(id);
        DocumentReference m = e.collection("participants").document(target);
        return db.runTransaction(tx -> {
            DocumentSnapshot es = tx.get(e), ms = tx.get(m);
            Event ev = es.toObject(Event.class);
            if (ev == null) throw new IllegalStateException("Event not found");
            boolean host = actor.equals(ev.getHostUserId());
            boolean active = Event.ACTIVE.equals(ev.getStatus()) && ev.getEndTime() != null && ev.getEndTime().compareTo(Timestamp.now()) > 0;
            String old = ms.getString("status");
            String next = null;
            int delta = 0;
            switch (action) {
                case "JOIN":
                    if (host || !actor.equals(target) || !active || ms.exists()) throw new IllegalStateException("Cannot join this event");
                    next = Event.APPROVAL.equals(ev.getJoinType()) ? "PENDING" : "JOINED";
                    delta = "JOINED".equals(next) ? 1 : 0;
                    break;
                case "LEAVE":
                    if (!actor.equals(target) || !ms.exists()) throw new IllegalStateException("No participation to remove");
                    delta = "JOINED".equals(old) ? -1 : 0;
                    break;
                case "APPROVE":
                    if (!host || !active || !"PENDING".equals(old)) throw new IllegalStateException("Cannot approve request");
                    next = "JOINED"; delta = 1; break;
                case "REJECT":
                    if (!host || !"PENDING".equals(old)) throw new IllegalStateException("Cannot reject request");
                    next = "REJECTED"; break;
                default: throw new IllegalArgumentException("Invalid action");
            }
            int count = ev.getParticipantCount() + delta;
            if (count < 0 || (delta > 0 && ev.getMaxParticipants() > 0 && count > ev.getMaxParticipants()))
                throw new IllegalStateException("Event is full");
            if (next == null) tx.delete(m);
            else {
                Map<String,Object> data = new HashMap<>();
                data.put("uid", target); data.put("status", next);
                tx.set(m, data);
            }
            if (delta != 0) tx.update(e, "participantCount", count, "lastParticipantUid", target);
            return null;
        });
    }
}
