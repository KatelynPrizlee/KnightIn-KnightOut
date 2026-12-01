package com.example.knightinknightout.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knightinknightout.R;
import com.example.knightinknightout.models.Event;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class EventAdapter
        extends RecyclerView.Adapter<EventAdapter.EventViewHolder> {

    private final List<Event> events = new ArrayList<>();

    private final OnEventClickListener listener;

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern(
                    "MMM d • h:mm a", Locale.US
            ).withZone(ZoneId.of("America/New_York"));

    public interface OnEventClickListener {
        void onEventClick(Event event);
    }

    public EventAdapter(OnEventClickListener listener) {
        this.listener = listener;
    }

    public void setEvents(List<Event> newEvents) {

        events.clear();
        events.addAll(newEvents);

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

        String title = event.getEventName();

        String subtitle;

        if (isKnightIn) {

            title = event.getCourseCode()
                    + " — " + event.getEventName();

            subtitle = event.getProfessorName();

            if (subtitle == null || subtitle.isEmpty()) {
                subtitle = "Study Session";
            }

        } else {

            String cost = event.getCost() == 0
                    ? "Free"
                    : String.format(
                    Locale.US, "$%.2f", event.getCost());

            subtitle = event.getCategory() + " • " + cost;
        }

        holder.title.setText(title);
        holder.subtitle.setText(subtitle);

        String capacity = event.getMaxParticipants() == 0
                ? event.getParticipantCount() + " joined"
                : event.getParticipantCount()
                  + "/" + event.getMaxParticipants();

        holder.participants.setText(
                "👥 " + capacity + " • " + event.getVibe());

        String dateTime = event.getStartTime() == null
                ? "Time unavailable"
                : DATE_FORMAT.format(
                event.getStartTime()
                        .toDate().toInstant());

        holder.locationTime.setText(
                "📍 " + event.getLocation()
                        + "\n" + dateTime);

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

        public EventViewHolder(@NonNull View itemView) {

            super(itemView);

            title = itemView.findViewById(
                    R.id.tvEventTitle);

            subtitle = itemView.findViewById(
                    R.id.tvEventSubtitle);

            participants = itemView.findViewById(
                    R.id.tvEventParticipants);

            locationTime = itemView.findViewById(
                    R.id.tvEventLocationTime);
        }
    }
}
