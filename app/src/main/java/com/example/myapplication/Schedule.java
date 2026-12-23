package com.example.myapplication;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.List;

public class Schedule extends AppCompatActivity {

    private TextView tvScheduleTitle, tvScheduleEmpty;
    private RecyclerView rvSchedule;
    private Button btnBack;
    private final List<Displayable> events = new ArrayList<>();
    private ScheduleAdapter adapter;

    private DatabaseReference rootRef;
    private String currentActiveEventId = null;
    private DatabaseReference activeCoupleRef, activeScheduleRef;
    private ValueEventListener activeEventIdListener, coupleListener, scheduleListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.schedule);

        tvScheduleTitle = findViewById(R.id.tvScheduleTitle);
        tvScheduleEmpty = findViewById(R.id.tvScheduleEmpty);
        rvSchedule = findViewById(R.id.rvSchedule);
        btnBack = findViewById(R.id.btnBack);
        rootRef = FirebaseDatabase.getInstance().getReference();

        rvSchedule.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ScheduleAdapter(events);
        rvSchedule.setAdapter(adapter);

        EventRepository.seedDefaultEventIfNeeded(rootRef);
        listenToActiveEvent();

        btnBack.setOnClickListener(v -> finish());
    }

    private void listenToActiveEvent() {
        activeEventIdListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String eventId = snapshot.getValue(String.class);
                if (eventId == null || eventId.trim().isEmpty()) {
                    eventId = EventRepository.DEFAULT_EVENT_ID;
                }
                if (!eventId.equals(currentActiveEventId)) {
                    attachScheduleListeners(eventId);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (currentActiveEventId == null) {
                    attachScheduleListeners(EventRepository.DEFAULT_EVENT_ID);
                }
            }
        };
        rootRef.child(EventRepository.NODE_ACTIVE_EVENT).addValueEventListener(activeEventIdListener);
    }

    private void attachScheduleListeners(String eventId) {
        detachScheduleListeners();
        currentActiveEventId = eventId;

        DatabaseReference eventRef = rootRef.child(EventRepository.NODE_EVENTS).child(eventId);
        activeCoupleRef = eventRef.child("coupleName");
        activeScheduleRef = eventRef.child(EventRepository.NODE_SCHEDULE);

        coupleListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String couple = snapshot.getValue(String.class);
                if (couple != null && !couple.trim().isEmpty()) {
                    tvScheduleTitle.setText("לוח זמנים - " + couple);
                } else {
                    tvScheduleTitle.setText("לוח זמנים לאירוע");
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        scheduleListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<ScheduleEvent> firebaseEvents = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    ScheduleEvent event = child.getValue(ScheduleEvent.class);
                    if (event != null) {
                        if (event.getEventId() == null) event.setEventId(child.getKey());
                        firebaseEvents.add(event);
                    }
                }
                EventRepository.sortScheduleEvents(firebaseEvents);

                events.clear();
                events.addAll(firebaseEvents);
                tvScheduleEmpty.setVisibility(events.isEmpty() ? View.VISIBLE : View.GONE);
                adapter.notifyDataSetChanged();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                // ממשיך להציג את הנתונים האחרונים שנטענו
            }
        };

        activeCoupleRef.addValueEventListener(coupleListener);
        activeScheduleRef.addValueEventListener(scheduleListener);
    }

    private void detachScheduleListeners() {
        if (activeCoupleRef != null && coupleListener != null) {
            activeCoupleRef.removeEventListener(coupleListener);
        }
        if (activeScheduleRef != null && scheduleListener != null) {
            activeScheduleRef.removeEventListener(scheduleListener);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        detachScheduleListeners();
        if (activeEventIdListener != null) {
            rootRef.child(EventRepository.NODE_ACTIVE_EVENT).removeEventListener(activeEventIdListener);
        }
    }

    private static class ScheduleAdapter extends RecyclerView.Adapter<ScheduleAdapter.ScheduleViewHolder> {
        private final List<Displayable> scheduleList;

        ScheduleAdapter(List<Displayable> scheduleList) {
            this.scheduleList = scheduleList;
        }

        @NonNull
        @Override
        public ScheduleViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.menu, parent, false);
            return new ScheduleViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ScheduleViewHolder holder, int position) {
            Displayable item = scheduleList.get(position);
            holder.tvTime.setText(item.getDisplayTitle());
            holder.tvDesc.setText(item.getDisplaySubtitle());
            holder.tvTag.setText(item.getDisplayTag());
        }

        @Override
        public int getItemCount() {
            return scheduleList.size();
        }

        static class ScheduleViewHolder extends RecyclerView.ViewHolder {
            TextView tvTime, tvDesc, tvTag;

            ScheduleViewHolder(@NonNull View itemView) {
                super(itemView);
                tvTime = itemView.findViewById(R.id.tvItemTitle);
                tvDesc = itemView.findViewById(R.id.tvItemDesc);
                tvTag = itemView.findViewById(R.id.tvItemCategory);
            }
        }
    }
}
