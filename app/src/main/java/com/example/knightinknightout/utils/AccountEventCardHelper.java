package com.example.knightinknightout.utils;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.widget.ImageViewCompat;

import com.example.knightinknightout.R;
import com.example.knightinknightout.models.Event;
import com.example.knightinknightout.repositories.UserRepository;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;

/**
 * Shared utilities for binding event cards, navigating to Event Details, and toggling bookmarks.
 */
public final class AccountEventCardHelper {

    private static final String STUDY_DETAILS_CLASS =
            "com.example.knightinknightout.activities.StudyDetailsActivity";
    private static final String ACTIVITY_DETAILS_CLASS =
            "com.example.knightinknightout.activities.ActivityDetailsActivity";

    private static final DateTimeFormatter CAMPUS_DATE_FORMAT =
            DateTimeFormatter.ofPattern("MMM d • h:mm a", Locale.US)
                    .withZone(ZoneId.of("America/New_York"));

    private AccountEventCardHelper() {
    }

    /**
     * Inflates and binds an event card into the given parent container.
     */
    public static View inflateEventCard(Activity activity, ViewGroup parent, DocumentSnapshot doc) {
        View card = LayoutInflater.from(activity).inflate(R.layout.item_account_event_card, parent, false);

        TextView tvTitle = card.findViewById(R.id.tvEventTitle);
        TextView tvSubtitle = card.findViewById(R.id.tvSubtitle);
        TextView tvMetaPrimary = card.findViewById(R.id.tvMetaPrimary);
        TextView tvMetaSecondary = card.findViewById(R.id.tvMetaSecondary);
        View cardRoot = card.findViewById(R.id.cardRoot);

        String eventId = doc.getString("eventId");
        if (eventId == null || eventId.trim().isEmpty()) {
            eventId = doc.getId();
        }
        String eventType = doc.getString("eventType");
        boolean isKnightIn = Event.KNIGHT_IN.equals(eventType);

        String eventName = safeString(doc.getString("eventName"), "Untitled Event");
        String courseCode = safeString(doc.getString("courseCode"), "");
        String professorName = safeString(doc.getString("professorName"), "Study Session");
        String category = safeString(doc.getString("category"), "");
        String vibe = safeString(doc.getString("vibe"), isKnightIn ? "Study" : "Social");
        String location = safeString(doc.getString("location"), "TBD");
        String status = safeString(doc.getString("status"), Event.ACTIVE);

        Long countLong = doc.getLong("participantCount");
        Long maxLong = doc.getLong("maxParticipants");
        long participantCount = countLong != null ? countLong : 0L;
        long maxParticipants = maxLong != null ? maxLong : 0L;

        Double costVal = doc.getDouble("cost");
        double cost = costVal != null ? costVal : 0.0;

        String titleText = (isKnightIn && !courseCode.isEmpty() && !eventName.startsWith(courseCode))
                ? courseCode + " — " + eventName
                : eventName;
        if (Event.CANCELLED.equals(status)) {
            titleText += " (Cancelled)";
        }
        tvTitle.setText(titleText);

        if (isKnightIn) {
            tvSubtitle.setText(professorName);
        } else {
            String costText = cost <= 0.0 ? "Free" : String.format(Locale.US, "$%.2f", cost);
            tvSubtitle.setText(!category.isEmpty() ? category + " • " + costText : costText);
        }

        String capacityText = maxParticipants > 0
                ? participantCount + "/" + maxParticipants
                : participantCount + " joined";
        String modeIcon = isKnightIn ? "📚 " : "🎉 ";
        tvMetaPrimary.setText("👥 " + capacityText + "    " + modeIcon + vibe);

        Timestamp startTime = doc.getTimestamp("startTime");
        String timeText = startTime != null
                ? CAMPUS_DATE_FORMAT.format(startTime.toDate().toInstant())
                : "Time TBD";
        tvMetaSecondary.setText("📍 " + location + "  •  " + timeText);

        final String targetEventId = eventId;
        final String targetEventType = eventType;
        cardRoot.setOnClickListener(v -> openEventDetails(activity, targetEventType, targetEventId));

        return card;
    }

    /**
     * Opens the partner-owned details activity with the "eventId" Intent extra.
     */
    public static void openEventDetails(Activity activity, String eventType, String eventId) {
        if (eventId == null || eventId.trim().isEmpty()) {
            return;
        }
        String className = Event.KNIGHT_IN.equals(eventType)
                ? STUDY_DETAILS_CLASS
                : ACTIVITY_DETAILS_CLASS;
        try {
            Class<?> detailsClass = Class.forName(className);
            Intent intent = new Intent(activity, detailsClass);
            intent.putExtra("eventId", eventId);
            activity.startActivity(intent);
        } catch (ClassNotFoundException e) {
            Toast.makeText(activity,
                    "Event details screen is being finalized by your teammate.",
                    Toast.LENGTH_SHORT).show();
        }
    }


    public static void toggleBookmark(Activity activity,
                                      UserRepository userRepository,
                                      String eventId,
                                      Set<String> savedEventIds,
                                      Runnable onUpdated) {
        if (eventId == null || eventId.trim().isEmpty()) {
            return;
        }
        boolean currentlySaved = savedEventIds.contains(eventId);
        if (currentlySaved) {
            userRepository.unsaveEvent(eventId)
                    .addOnSuccessListener(unused -> {
                        if (activity.isFinishing() || activity.isDestroyed()) {
                            return;
                        }
                        savedEventIds.remove(eventId);
                        if (onUpdated != null) {
                            onUpdated.run();
                        }
                        Toast.makeText(activity, "Removed from Saved Events.", Toast.LENGTH_SHORT).show();
                    })
                    .addOnFailureListener(e -> showBookmarkError(activity, e));
        } else {
            userRepository.saveEvent(eventId)
                    .addOnSuccessListener(unused -> {
                        if (activity.isFinishing() || activity.isDestroyed()) {
                            return;
                        }
                        savedEventIds.add(eventId);
                        if (onUpdated != null) {
                            onUpdated.run();
                        }
                        Toast.makeText(activity, "Saved event!", Toast.LENGTH_SHORT).show();
                    })
                    .addOnFailureListener(e -> showBookmarkError(activity, e));
        }
    }

    public static void updateBookmarkTint(ImageView icon, boolean saved) {
        int color = saved ? 0xFF080808 : 0xFF808080;
        ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(color));
    }

    private static void showBookmarkError(Activity activity, Exception e) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        String message = e != null && e.getLocalizedMessage() != null
                ? e.getLocalizedMessage()
                : "Could not update bookmark.";
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }

    private static String safeString(String value, String fallback) {
        return value != null && !value.trim().isEmpty() ? value.trim() : fallback;
    }
}
