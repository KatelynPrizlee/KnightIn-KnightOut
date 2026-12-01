package com.example.knightinknightout.utils;

import android.app.Activity;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.example.knightinknightout.R;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.Locale;

/**
 * Shared binder for rendering Firestore event documents into {@code item_account_event_card}.
 */
public final class AccountEventCardHelper {

    private static final String KNIGHT_IN = "KNIGHT_IN";
    private static final String STUDY_DETAILS_CLASS =
            "com.example.knightinknightout.activities.StudyDetailsActivity";
    private static final String ACTIVITY_DETAILS_CLASS =
            "com.example.knightinknightout.activities.ActivityDetailsActivity";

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
        boolean isKnightIn = KNIGHT_IN.equals(eventType);

        String eventName = safeString(doc.getString("eventName"), "Untitled Event");
        String courseCode = safeString(doc.getString("courseCode"), "");
        String professorName = safeString(doc.getString("professorName"), "Study Session");
        String vibe = safeString(doc.getString("vibe"), isKnightIn ? "Study" : "Social");
        String location = safeString(doc.getString("location"), "TBD");

        Long countLong = doc.getLong("participantCount");
        Long maxLong = doc.getLong("maxParticipants");
        long participantCount = countLong != null ? countLong : 0L;
        long maxParticipants = maxLong != null ? maxLong : 0L;

        Double costVal = doc.getDouble("cost");
        double cost = costVal != null ? costVal : 0.0;

        String titleText = (isKnightIn && !courseCode.isEmpty() && !eventName.startsWith(courseCode))
                ? courseCode + " - " + eventName
                : eventName;
        tvTitle.setText(titleText);

        if (isKnightIn) {
            tvSubtitle.setText(professorName);
        } else {
            tvSubtitle.setText(cost <= 0.0 ? "$ Free" : String.format(Locale.US, "$ %.2f", cost));
        }

        String capacityText = maxParticipants > 0
                ? participantCount + "/" + maxParticipants
                : participantCount + " joined";
        String modeIcon = isKnightIn ? "📚 " : "🎉 ";
        tvMetaPrimary.setText("👥 " + capacityText + "    " + modeIcon + vibe);

        Timestamp startTime = doc.getTimestamp("startTime");
        String timeText = startTime != null
                ? new SimpleDateFormat("MMM d • h:mm a", Locale.US).format(startTime.toDate())
                : "Time TBD";
        tvMetaSecondary.setText("📍 " + location + "  •  " + timeText);

        final String targetEventId = eventId;
        final String targetClassName = isKnightIn ? STUDY_DETAILS_CLASS : ACTIVITY_DETAILS_CLASS;
        cardRoot.setOnClickListener(v -> openEventDetails(activity, targetClassName, targetEventId));

        return card;
    }

    /**
     * Tints a bookmark icon to reflect saved state.
     */
    public static void updateBookmarkTint(ImageView icon, boolean saved) {
        icon.setColorFilter(saved ? 0xFFC59E38 : 0xFF777777);
    }

    private static void openEventDetails(Activity activity, String className, String eventId) {
        try {
            Class<?> detailsClass = Class.forName(className);
            Intent intent = new Intent(activity, detailsClass);
            intent.putExtra("eventId", eventId);
            activity.startActivity(intent);
        } catch (ClassNotFoundException e) {
            Toast.makeText(activity,
                    "Event details screen will open once the Event System is merged.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private static String safeString(String value, String fallback) {
        return value != null && !value.trim().isEmpty() ? value.trim() : fallback;
    }
}
