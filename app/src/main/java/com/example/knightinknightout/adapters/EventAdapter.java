package com.example.knightinknightout.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knightinknightout.R;
import com.example.knightinknightout.models.Event;
import com.example.knightinknightout.utils.AccountEventCardHelper;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;


public class EventAdapter
        extends RecyclerView.Adapter<EventAdapter.EventViewHolder> {

    private final List<Event> events = new ArrayList<>();
    private final Set<String> savedEventIds = new HashSet<>();

    private final OnEventClickListener listener;
    private final OnBookmarkClickListener bookmarkListener;

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern(
                    "MMM d • h:mm a", Locale.US
            ).withZone(ZoneId.of("America/New_York"));

    public interface OnEventClickListener {
        void onEventClick(Event event);
    }

    public interface OnBookmarkClickListener {
        void onBookmarkClick(Event event, boolean isCurrentlySaved);
    }

    public EventAdapter(OnEventClickListener listener) {
        this(listener, null);
    }

    public EventAdapter(OnEventClickListener listener,
                        OnBookmarkClickListener bookmarkListener) {
        this.listener = listener;
        this.bookmarkListener = bookmarkListener;
    }

    public void setEvents(List<Event> newEvents) {
        events.clear();
        if (newEvents != null) {
            events.addAll(newEvents);
        }
        notifyDataSetChanged();
    }

    public void setSavedEventIds(Set<String> newSavedIds) {
        savedEventIds.clear();
        if (newSavedIds != null) {
            savedEventIds.addAll(newSavedIds);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public EventViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent, int viewType) {

        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_event, parent, false);

        return new EventViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull EventViewHolder holder, int position) {

        Event event = events.get(position);

        boolean isKnightIn =
                Event.KNIGHT_IN.equals(event.getEventType());

        String title = event.getEventName() != null ? event.getEventName() : "Untitled Event";
        String subtitle;

        if (isKnightIn) {
            String courseCode = event.getCourseCode();
            if (courseCode != null && !courseCode.trim().isEmpty()) {
                title = courseCode.trim() + " — " + title;
            }

            subtitle = event.getProfessorName();
            if (subtitle == null || subtitle.trim().isEmpty()) {
                subtitle = "Study Session";
            }
        } else {
            String cost = event.getCost() == 0
                    ? "Free"
                    : String.format(Locale.US, "$%.2f", event.getCost());

            String category = event.getCategory() != null ? event.getCategory() : "Activity";
            subtitle = category + " • " + cost;
        }

        holder.title.setText(title);
        holder.subtitle.setText(subtitle);

        String capacity = event.getMaxParticipants() == 0
                ? event.getParticipantCount() + " joined"
                : event.getParticipantCount()
                  + "/" + event.getMaxParticipants();

        String vibe = event.getVibe() != null ? event.getVibe() : "";
        holder.participants.setText(
                "👥 " + capacity + (vibe.isEmpty() ? "" : " • " + vibe));

        String dateTime = event.getStartTime() == null
                ? "Time unavailable"
                : DATE_FORMAT.format(
                event.getStartTime()
                        .toDate().toInstant());

        String location = event.getLocation() != null ? event.getLocation() : "TBD";
        holder.locationTime.setText(
                "📍 " + location + "\n" + dateTime);

        if (bookmarkListener != null) {
            holder.bookmark.setVisibility(View.VISIBLE);
            final boolean isSaved = event.getEventId() != null
                    && savedEventIds.contains(event.getEventId());
            AccountEventCardHelper.updateBookmarkTint(holder.bookmark, isSaved);
            holder.bookmark.setOnClickListener(v ->
                    bookmarkListener.onBookmarkClick(event, isSaved));
        } else {
            holder.bookmark.setVisibility(View.GONE);
            holder.bookmark.setOnClickListener(null);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onEventClick(event);
            }
        });
    }

    @Override
    public int getItemCount() {
        return events.size();
    }

    static class EventViewHolder
            extends RecyclerView.ViewHolder {

        TextView title;
        TextView subtitle;
        TextView participants;
        TextView locationTime;
        ImageView bookmark;

        public EventViewHolder(@NonNull View itemView) {
            super(itemView);

            title = itemView.findViewById(R.id.tvEventTitle);
            subtitle = itemView.findViewById(R.id.tvEventSubtitle);
            participants = itemView.findViewById(R.id.tvEventParticipants);
            locationTime = itemView.findViewById(R.id.tvEventLocationTime);
            bookmark = itemView.findViewById(R.id.imgEventBookmark);
        }
    }
}
