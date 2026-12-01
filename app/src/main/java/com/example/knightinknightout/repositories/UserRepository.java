package com.example.knightinknightout.repositories;

import com.example.knightinknightout.models.User;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/*
 * Centralizes Firebase Authentication and Firestore operations for user accounts,
 * saved events, followed hosts, email verification
 */
public class UserRepository {

    private static final String COLLECTION_USERS = "users";
    private static final String COLLECTION_EVENTS = "events";
    private static final String COLLECTION_REPORTS = "reports";
    private static final String SUBCOLLECTION_SAVED_EVENTS = "savedEvents";
    private static final String SUBCOLLECTION_FOLLOWING = "following";
    private static final String SUBCOLLECTION_SETTINGS = "settings";
    private static final String SUBCOLLECTION_BLOCKED_USERS = "blockedUsers";
    private static final String DOC_PREFERENCES = "preferences";

    private final FirebaseAuth auth;
    private final FirebaseFirestore db;
    private final CollectionReference users;
    private final CollectionReference events;
    private final CollectionReference reports;

    public UserRepository() {
        this.auth = FirebaseAuth.getInstance();
        this.db = FirebaseFirestore.getInstance();
        this.users = db.collection(COLLECTION_USERS);
        this.events = db.collection(COLLECTION_EVENTS);
        this.reports = db.collection(COLLECTION_REPORTS);
    }

    public FirebaseUser getCurrentUser() {
        return auth.getCurrentUser();
    }

    public String getCurrentUid() {
        FirebaseUser currentUser = auth.getCurrentUser();
        return currentUser != null ? currentUser.getUid() : null;
    }

    public boolean isSignedIn() {
        return auth.getCurrentUser() != null;
    }

    /*
     * checks if an email address belongs to a UCF domain
     */
    public static boolean isUcfEmail(String email) {
        if (email == null) {
            return false;
        }
        String normalized = email.trim().toLowerCase(Locale.US);
        return normalized.endsWith("@ucf.edu") || normalized.endsWith("@knights.ucf.edu");
    }

    /*
     * Signs in an existing user with email and password
     */
    public Task<AuthResult> login(String email, String password) {
        String normalizedEmail = email != null ? email.trim() : "";
        return auth.signInWithEmailAndPassword(normalizedEmail, password != null ? password : "");
    }

    /*
     * Creates a Firebase Auth account and a matching Firestore profile under users/{uid}
     * if creating the Firestore profile fails, the Auth user is deleted to avoid orphaned accounts
     */
    public Task<User> register(String firstName,
                               String lastName,
                               String username,
                               String email,
                               String password) {
        String cleanFirst = firstName != null ? firstName.trim() : "";
        String cleanLast = lastName != null ? lastName.trim() : "";
        String cleanUsername = username != null ? username.trim() : "";
        String cleanEmail = email != null ? email.trim() : "";

        return auth.createUserWithEmailAndPassword(cleanEmail, password != null ? password : "")
                .continueWithTask(authTask -> {
                    if (!authTask.isSuccessful()) {
                        Exception e = authTask.getException();
                        return Tasks.forException(e != null ? e : new IllegalStateException("Registration failed."));
                    }

                    FirebaseUser firebaseUser = authTask.getResult() != null
                            ? authTask.getResult().getUser()
                            : null;
                    if (firebaseUser == null) {
                        return Tasks.forException(new IllegalStateException("Authenticated user was null."));
                    }

                    String uid = firebaseUser.getUid();
                    User newUser = new User(
                            uid,
                            cleanFirst,
                            cleanLast,
                            cleanUsername,
                            cleanEmail,
                            Timestamp.now()
                    );

                    return users.document(uid)
                            .set(newUser)
                            .continueWithTask(saveTask -> {
                                if (saveTask.isSuccessful()) {
                                    return Tasks.forResult(newUser);
                                }
                                // Roll back Auth user if Firestore profile creation fails so the user can retry cleanly.
                                Exception saveException = saveTask.getException();
                                return firebaseUser.delete().continueWithTask(deleteTask ->
                                        Tasks.forException(saveException != null
                                                ? saveException
                                                : new IllegalStateException("Failed to create user profile.")));
                            });
                });
    }

    public void logout() {
        auth.signOut();
    }

    /*
     * password reset email
     */
    public Task<Void> sendPasswordResetEmail(String email) {
        String normalizedEmail = email != null ? email.trim() : "";
        return auth.sendPasswordResetEmail(normalizedEmail);
    }

    /*
     * verification email to signed in user
     */
    public Task<Void> sendEmailVerification() {
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        return currentUser.sendEmailVerification();
    }

    /*
     * Reloads the Firebase Auth user and, if their UCF email is verified, persists ucfVerified = true
     */
    public Task<Boolean> refreshUcfVerificationStatus() {
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null) {
            return Tasks.forResult(false);
        }
        return currentUser.reload().continueWithTask(reloadTask -> {
            if (!reloadTask.isSuccessful()) {
                Exception e = reloadTask.getException();
                return Tasks.forException(e != null ? e : new IllegalStateException("Could not refresh verification status."));
            }
            boolean verified = currentUser.isEmailVerified() && isUcfEmail(currentUser.getEmail());
            if (!verified) {
                return Tasks.forResult(false);
            }
            Map<String, Object> updates = new HashMap<>();
            updates.put("uid", currentUser.getUid());
            updates.put("ucfVerified", true);
            return users.document(currentUser.getUid())
                    .update(updates)
                    .continueWith(updateTask -> true);
        });
    }

    /*
     * Fetches a user profile document by UID from Firestore
     */
    public Task<User> getUserProfile(String uid) {
        if (uid == null || uid.trim().isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("User ID is required."));
        }
        return users.document(uid).get().continueWith(task -> {
            if (!task.isSuccessful()) {
                Exception e = task.getException();
                throw e != null ? e : new IllegalStateException("Failed to fetch user profile.");
            }
            DocumentSnapshot snapshot = task.getResult();
            if (snapshot == null || !snapshot.exists()) {
                return null;
            }
            return snapshot.toObject(User.class);
        });
    }

    /*
     * Fetches the profile of the currently signed in user
     */
    public Task<User> getCurrentUserProfile() {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        return getUserProfile(uid);
    }

    /*
     * Updates specific fields on the user's Firestore profile document
     * Ensures {uid} is included to satisfy Firestore ownership rules
     */
    public Task<Void> updateUserProfile(String uid, Map<String, Object> updates) {
        if (uid == null || uid.trim().isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("User ID is required."));
        }
        Map<String, Object> safeUpdates = new HashMap<>(updates);
        safeUpdates.put("uid", uid);
        return users.document(uid).update(safeUpdates);
    }

    /*
     * Counts events hosted by the given user from the events collection
     */
    public Task<Integer> getHostedEventCount(String uid) {
        if (uid == null || uid.trim().isEmpty()) {
            return Tasks.forResult(0);
        }
        return events.whereEqualTo("hostUserId", uid)
                .get()
                .continueWith(task -> {
                    if (!task.isSuccessful() || task.getResult() == null) {
                        return 0;
                    }
                    return task.getResult().size();
                });
    }

    /*
     * Bookmarks an event under users/{uid}/savedEvents/{eventId}
     */
    public Task<Void> saveEvent(String eventId) {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        if (eventId == null || eventId.trim().isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Event ID is required."));
        }
        Map<String, Object> data = new HashMap<>();
        data.put("eventId", eventId);
        data.put("savedAt", FieldValue.serverTimestamp());
        return users.document(uid)
                .collection(SUBCOLLECTION_SAVED_EVENTS)
                .document(eventId)
                .set(data);
    }

    /*
     * Removes a bookmarked event from {users/{uid}/savedEvents/{eventId}}
     */
    public Task<Void> unsaveEvent(String eventId) {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        if (eventId == null || eventId.trim().isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Event ID is required."));
        }
        return users.document(uid)
                .collection(SUBCOLLECTION_SAVED_EVENTS)
                .document(eventId)
                .delete();
    }

    /*
     * Checks whether the current user has bookmarked a specific event
     */
    public Task<Boolean> isEventSaved(String eventId) {
        String uid = getCurrentUid();
        if (uid == null || eventId == null || eventId.trim().isEmpty()) {
            return Tasks.forResult(false);
        }
        return users.document(uid)
                .collection(SUBCOLLECTION_SAVED_EVENTS)
                .document(eventId)
                .get()
                .continueWith(task -> task.isSuccessful()
                        && task.getResult() != null
                        && task.getResult().exists());
    }

    /*
     * Returns all saved event snapshots for the current user by fetching referenced event documents
     */
    public Task<List<DocumentSnapshot>> getSavedEvents() {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        return users.document(uid)
                .collection(SUBCOLLECTION_SAVED_EVENTS)
                .get()
                .continueWithTask(savedTask -> {
                    if (!savedTask.isSuccessful()) {
                        Exception e = savedTask.getException();
                        return Tasks.forException(e != null ? e : new IllegalStateException("Failed to load saved events."));
                    }
                    QuerySnapshot savedSnapshots = savedTask.getResult();
                    if (savedSnapshots == null || savedSnapshots.isEmpty()) {
                        return Tasks.forResult(new ArrayList<>());
                    }

                    List<Task<DocumentSnapshot>> eventTasks = new ArrayList<>();
                    for (DocumentSnapshot doc : savedSnapshots.getDocuments()) {
                        String eventId = doc.getString("eventId");
                        if (eventId == null || eventId.trim().isEmpty()) {
                            eventId = doc.getId();
                        }
                        eventTasks.add(events.document(eventId).get());
                    }

                    return Tasks.whenAllSuccess(eventTasks).continueWith(allTask -> {
                        List<DocumentSnapshot> existingEvents = new ArrayList<>();
                        List<?> results = allTask.getResult();
                        if (results != null) {
                            for (Object obj : results) {
                                if (obj instanceof DocumentSnapshot) {
                                    DocumentSnapshot eventDoc = (DocumentSnapshot) obj;
                                    if (eventDoc.exists()) {
                                        existingEvents.add(eventDoc);
                                    }
                                }
                            }
                        }
                        return existingEvents;
                    });
                });
    }

    /*
     * Follows a host under users/{uid}/following/{hostUid}
     */
    public Task<Void> followHost(String hostUid, String hostName) {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        if (hostUid == null || hostUid.trim().isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Host ID is required."));
        }
        if (uid.equals(hostUid)) {
            return Tasks.forException(new IllegalArgumentException("You cannot follow yourself."));
        }
        Map<String, Object> data = new HashMap<>();
        data.put("hostUid", hostUid);
        data.put("hostName", hostName != null ? hostName.trim() : "");
        data.put("followedAt", FieldValue.serverTimestamp());
        return users.document(uid)
                .collection(SUBCOLLECTION_FOLLOWING)
                .document(hostUid)
                .set(data);
    }

    /*
     * Unfollows a host by removing users/{uid}/following/{hostUid}
     */
    public Task<Void> unfollowHost(String hostUid) {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        if (hostUid == null || hostUid.trim().isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Host ID is required."));
        }
        return users.document(uid)
                .collection(SUBCOLLECTION_FOLLOWING)
                .document(hostUid)
                .delete();
    }

    /*
     * Checks whether the current user follows a given host
     */
    public Task<Boolean> isFollowingHost(String hostUid) {
        String uid = getCurrentUid();
        if (uid == null || hostUid == null || hostUid.trim().isEmpty()) {
            return Tasks.forResult(false);
        }
        return users.document(uid)
                .collection(SUBCOLLECTION_FOLLOWING)
                .document(hostUid)
                .get()
                .continueWith(task -> task.isSuccessful()
                        && task.getResult() != null
                        && task.getResult().exists());
    }

    /*
     * Loads active events hosted by users the current user follows
     * Each entry in the returned list holds the follow metadata and the corresponding event snapshots
     */
    public Task<List<DocumentSnapshot>> getFollowingFeedEvents() {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        return users.document(uid)
                .collection(SUBCOLLECTION_FOLLOWING)
                .get()
                .continueWithTask(followTask -> {
                    if (!followTask.isSuccessful()) {
                        Exception e = followTask.getException();
                        return Tasks.forException(e != null ? e : new IllegalStateException("Failed to load followed hosts."));
                    }
                    QuerySnapshot followDocs = followTask.getResult();
                    if (followDocs == null || followDocs.isEmpty()) {
                        return Tasks.forResult(new ArrayList<>());
                    }

                    List<Task<QuerySnapshot>> hostEventTasks = new ArrayList<>();
                    for (DocumentSnapshot followDoc : followDocs.getDocuments()) {
                        String hostUid = followDoc.getString("hostUid");
                        if (hostUid == null || hostUid.trim().isEmpty()) {
                            hostUid = followDoc.getId();
                        }
                        hostEventTasks.add(
                                events.whereEqualTo("hostUserId", hostUid)
                                        .whereEqualTo("status", "ACTIVE")
                                        .get()
                        );
                    }

                    return Tasks.whenAllSuccess(hostEventTasks).continueWith(allTask -> {
                        List<DocumentSnapshot> feedEvents = new ArrayList<>();
                        List<?> results = allTask.getResult();
                        if (results != null) {
                            for (Object obj : results) {
                                if (obj instanceof QuerySnapshot) {
                                    feedEvents.addAll(((QuerySnapshot) obj).getDocuments());
                                }
                            }
                        }
                        return feedEvents;
                    });
                });
    }

    /*
     * Returns raw following documents ({hostUid}, {hostName}) for display in the Following header/filter
     */
    public Task<List<DocumentSnapshot>> getFollowedHosts() {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        return users.document(uid)
                .collection(SUBCOLLECTION_FOLLOWING)
                .get()
                .continueWith(task -> {
                    if (!task.isSuccessful()) {
                        Exception e = task.getException();
                        throw e != null ? e : new IllegalStateException("Failed to load followed hosts.");
                    }
                    QuerySnapshot snapshot = task.getResult();
                    return snapshot != null ? snapshot.getDocuments() : new ArrayList<>();
                });
    }

    /*
     * Loads the signed-in user's preferences document from users/{uid}/settings/preferences
     */
    public Task<Map<String, Object>> getUserSettings() {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        return users.document(uid)
                .collection(SUBCOLLECTION_SETTINGS)
                .document(DOC_PREFERENCES)
                .get()
                .continueWith(task -> {
                    if (!task.isSuccessful()) {
                        Exception e = task.getException();
                        throw e != null ? e : new IllegalStateException("Failed to load settings.");
                    }
                    DocumentSnapshot doc = task.getResult();
                    if (doc != null && doc.exists() && doc.getData() != null) {
                        return doc.getData();
                    }
                    return new HashMap<>();
                });
    }

    /*
     * Saves notification and privacy preferences under users/{uid}/settings/preferences
     */
    public Task<Void> saveUserSettings(Map<String, Object> settings) {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        Map<String, Object> payload = new HashMap<>(settings);
        payload.put("updatedAt", FieldValue.serverTimestamp());
        return users.document(uid)
                .collection(SUBCOLLECTION_SETTINGS)
                .document(DOC_PREFERENCES)
                .set(payload);
    }

    /*
     * Loads the user's blocked users list from users/{uid}/blockedUsers
     */
    public Task<List<DocumentSnapshot>> getBlockedUsers() {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        return users.document(uid)
                .collection(SUBCOLLECTION_BLOCKED_USERS)
                .get()
                .continueWith(task -> {
                    if (!task.isSuccessful()) {
                        Exception e = task.getException();
                        throw e != null ? e : new IllegalStateException("Failed to load blocked users.");
                    }
                    QuerySnapshot snapshot = task.getResult();
                    return snapshot != null ? snapshot.getDocuments() : new ArrayList<>();
                });
    }

    /*
     * Blocks a user by username or UID under users/{uid}/blockedUsers/{blockKey}
     */
    public Task<Void> blockUser(String identifier, String reason) {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        String cleanIdentifier = identifier != null ? identifier.trim() : "";
        if (cleanIdentifier.isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Username or user ID is required."));
        }
        String docKey = cleanIdentifier.toLowerCase(Locale.US).replaceAll("[^a-z0-9_.-]", "_");
        Map<String, Object> data = new HashMap<>();
        data.put("blockedIdentifier", cleanIdentifier);
        data.put("reason", reason != null ? reason.trim() : "");
        data.put("blockedAt", FieldValue.serverTimestamp());
        return users.document(uid)
                .collection(SUBCOLLECTION_BLOCKED_USERS)
                .document(docKey)
                .set(data);
    }

    /*
     * Unblocks a previously blocked user entry
     */
    public Task<Void> unblockUser(String blockDocId) {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        if (blockDocId == null || blockDocId.trim().isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Blocked user ID is required."));
        }
        return users.document(uid)
                .collection(SUBCOLLECTION_BLOCKED_USERS)
                .document(blockDocId)
                .delete();
    }

    /*
     * Submits a user safety report to the top-level reports collection
     */
    public Task<Void> submitUserReport(String reportedIdentifier, String reason, String details) {
        String uid = getCurrentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        String cleanTarget = reportedIdentifier != null ? reportedIdentifier.trim() : "";
        String cleanReason = reason != null ? reason.trim() : "";
        if (cleanTarget.isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Reported username or user ID is required."));
        }
        if (cleanReason.isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Reason is required."));
        }

        DocumentReference reportRef = reports.document();
        Map<String, Object> data = new HashMap<>();
        data.put("reportId", reportRef.getId());
        data.put("reporterUid", uid);
        data.put("reportedIdentifier", cleanTarget);
        data.put("reason", cleanReason);
        data.put("details", details != null ? details.trim() : "");
        data.put("status", "OPEN");
        data.put("createdAt", FieldValue.serverTimestamp());
        return reportRef.set(data);
    }

    /*
     * Re-authenticates with the user's current password, deletes their Firestore profile data and deletes their Firebase Authentication account
     */
    public Task<Void> deleteCurrentAccount(String currentPassword) {
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null || currentUser.getEmail() == null) {
            return Tasks.forException(new IllegalStateException("No authenticated user."));
        }
        if (currentPassword == null || currentPassword.isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Password is required to confirm account deletion."));
        }

        String uid = currentUser.getUid();
        AuthCredential credential = EmailAuthProvider.getCredential(currentUser.getEmail(), currentPassword);
        return currentUser.reauthenticate(credential)
                .continueWithTask(reauthTask -> {
                    if (!reauthTask.isSuccessful()) {
                        Exception e = reauthTask.getException();
                        return Tasks.forException(e != null ? e : new IllegalStateException("Password verification failed."));
                    }
                    return deleteSubcollectionDocs(users.document(uid).collection(SUBCOLLECTION_SAVED_EVENTS))
                            .continueWithTask(t1 -> deleteSubcollectionDocs(users.document(uid).collection(SUBCOLLECTION_FOLLOWING)))
                            .continueWithTask(t2 -> deleteSubcollectionDocs(users.document(uid).collection(SUBCOLLECTION_BLOCKED_USERS)))
                            .continueWithTask(t3 -> deleteSubcollectionDocs(users.document(uid).collection(SUBCOLLECTION_SETTINGS)))
                            .continueWithTask(t4 -> users.document(uid).delete())
                            .continueWithTask(deleteProfileTask -> {
                                if (!deleteProfileTask.isSuccessful()) {
                                    Exception e = deleteProfileTask.getException();
                                    return Tasks.forException(e != null
                                            ? e
                                            : new IllegalStateException("Could not delete Firestore profile."));
                                }
                                return currentUser.delete();
                            });
                });
    }

    private Task<Void> deleteSubcollectionDocs(CollectionReference subcollection) {
        return subcollection.get().continueWithTask(task -> {
            if (!task.isSuccessful() || task.getResult() == null || task.getResult().isEmpty()) {
                return Tasks.forResult(null);
            }
            List<Task<Void>> deletes = new ArrayList<>();
            for (DocumentSnapshot doc : task.getResult().getDocuments()) {
                deletes.add(doc.getReference().delete());
            }
            return Tasks.whenAll(deletes);
        });
    }
}
