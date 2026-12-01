package com.example.knightinknightout.repositories;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Source;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Locale;

/** Minimal authenticated directory; never copies email or private preferences. */
public final class PublicProfileRepository {
    private static final FirebaseFirestore DB = FirebaseFirestore.getInstance();
    private PublicProfileRepository() {}
    private static String clean(String value) { return value == null ? "" : value.trim(); }
    private static String key(String value) {
        String s = clean(value).toLowerCase(Locale.ROOT);
        return s.startsWith("@") ? s.substring(1) : s;
    }
    public static Task<Void> syncCurrentUser() {
        if (FirebaseAuth.getInstance().getCurrentUser() == null)
            return Tasks.forException(new IllegalStateException("Sign in first"));
        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        return DB.collection("users").document(uid).get(Source.SERVER).onSuccessTask(doc -> {
            if (!doc.exists()) return Tasks.forResult(null);
            String name = clean(doc.getString("firstName")) + " " + clean(doc.getString("lastName"));
            String username = clean(doc.getString("username"));
            if (name.trim().isEmpty()) name = username;
            if (name.trim().isEmpty()) return Tasks.forResult(null);
            Map<String,Object> data = new HashMap<>();
            data.put("uid", uid);
            data.put("displayName", name.trim());
            data.put("username", username);
            return DB.collection("publicProfiles").document(uid).set(data);
        });
    }
    public static Task<String> displayName(String uid) {
        if (clean(uid).isEmpty()) return Tasks.forResult("Event Host");
        return DB.collection("publicProfiles").document(uid).get().continueWith(task -> {
            if (!task.isSuccessful() || task.getResult() == null) return "Event Host";
            String name = clean(task.getResult().getString("displayName"));
            return name.isEmpty() ? "Event Host" : name;
        });
    }
    /** Client-side feed preference, not an authorization boundary. */
    public static Task<Set<String>> blockedHostIds() {
        return new UserRepository().getBlockedUsers().onSuccessTask(records -> {
            Set<String> ids = new HashSet<>();
            Set<String> names = new HashSet<>();
            for (DocumentSnapshot record : records) {
                String identifier = clean(record.getString("blockedIdentifier"));
                if (!identifier.isEmpty()) { ids.add(identifier); names.add(key(identifier)); }
            }
            if (names.isEmpty()) return Tasks.forResult(ids);
            return DB.collection("publicProfiles").get(Source.SERVER).onSuccessTask(profiles -> {
                for (DocumentSnapshot profile : profiles) {
                    String username = key(profile.getString("username"));
                    if (!username.isEmpty() && names.contains(username)) ids.add(profile.getId());
                }
                return Tasks.forResult(ids);
            });
        });
    }
}
