package com.example.myapplication;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private static final int CATEGORY_RECEPTION = 0;
    private static final int CATEGORY_CHEF = 1;
    private static final int CATEGORY_MAIN = 2;

    private TextView tvWelcomeGuest, tvTableInfo, tvEventCouple, tvCurrentCategory, tvEmptyMenu;
    private Button btnMenuYamma, btnSchedule, btnRateEvent;
    private Button btnReception, btnChef, btnMainDish;
    private LinearLayout llMenuSection;
    private RecyclerView rvMenu;

    private final List<ReceptionStation> receptionItems = new ArrayList<>();
    private final List<ChefDish> chefItems = new ArrayList<>();
    private final List<MainDish> mainDishItems = new ArrayList<>();
    private final List<Displayable> displayedMenuItems = new ArrayList<>();
    private int currentCategory = CATEGORY_RECEPTION;

    private DisplayableAdapter adapter;
    private DatabaseReference dbRef;
    private SharedPreferences sharedPreferences;
    private String guestPhone = "unknown";
    private long totalRatingsCount = 0;

    private String currentActiveEventId = null;
    private DatabaseReference activeCoupleRef, activeReceptionRef, activeChefRef, activeMainRef;
    private ValueEventListener activeEventIdListener, coupleListener, receptionListener, chefListener, mainListener, ratingsListener;

    // BroadcastReceiver דינמי לניטור מצב חיבור הרשת בזמן אמת
    private final BroadcastReceiver networkReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo activeNetwork = cm != null ? cm.getActiveNetworkInfo() : null;
            boolean isConnected = activeNetwork != null && activeNetwork.isConnected();
            if (!isConnected) {
                Toast.makeText(context, "אין חיבור אינטרנט - הנתונים מוצגים במצב מקומי", Toast.LENGTH_SHORT).show();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.main);

        // קישור רכיבי כותרת
        tvWelcomeGuest = findViewById(R.id.tvWelcomeGuest);
        tvTableInfo = findViewById(R.id.tvTableInfo);
        tvEventCouple = findViewById(R.id.tvEventCouple);

        // 3 הכפתורים הראשיים במסך
        btnMenuYamma = findViewById(R.id.btnMenuYamma);
        btnSchedule = findViewById(R.id.btnSchedule);
        btnRateEvent = findViewById(R.id.btnRateEvent);

        // אזור התפריט שנפתח בלחיצה על תפריט "ימה"
        llMenuSection = findViewById(R.id.llMenuSection);
        btnReception = findViewById(R.id.btnReception);
        btnChef = findViewById(R.id.btnChef);
        btnMainDish = findViewById(R.id.btnMainDish);
        tvCurrentCategory = findViewById(R.id.tvCurrentCategory);
        tvEmptyMenu = findViewById(R.id.tvEmptyMenu);
        rvMenu = findViewById(R.id.rvMenu);

        dbRef = FirebaseDatabase.getInstance().getReference();
        sharedPreferences = getSharedPreferences(Wellcome.PREFS_NAME, MODE_PRIVATE);

        // קבלת נתוני האורח ממסך Wellcome או מ-SharedPreferences
        String guestName = getIntent().getStringExtra("GUEST_NAME");
        if (guestName == null) {
            guestName = sharedPreferences.getString(Wellcome.KEY_GUEST_NAME, "אורח יקר");
        }

        String phoneExtra = getIntent().getStringExtra("GUEST_PHONE");
        if (phoneExtra != null) {
            guestPhone = phoneExtra;
        } else {
            guestPhone = sharedPreferences.getString(Wellcome.KEY_GUEST_PHONE, "unknown");
        }

        int defaultTable = sharedPreferences.getInt(Wellcome.KEY_TABLE_NUMBER, 12);
        int tableNumber = getIntent().getIntExtra("TABLE_NUMBER", defaultTable);

        tvWelcomeGuest.setText("שלום " + guestName + "!");
        tvTableInfo.setText("הושבת בשולחן מספר " + tableNumber + " באולם \"ימה\"");

        // הגדרת RecyclerView לתצוגת התפריט באמצעות ממשק Displayable
        rvMenu.setLayoutManager(new LinearLayoutManager(this));
        adapter = new DisplayableAdapter(displayedMenuItems);
        rvMenu.setAdapter(adapter);

        // אתחול חד-פעמי (רק אם המסד ריק) והאזנה חיה לאירוע הפעיל ולתפריט שלו
        EventRepository.seedDefaultEventIfNeeded(dbRef);
        listenToActiveEvent();
        listenToRatingsFromFirebase();

        // 1. לחיצה על כפתור תפריט "ימה" פותחת את 3 כפתורי הקטגוריות
        btnMenuYamma.setOnClickListener(v -> {
            if (llMenuSection.getVisibility() == View.GONE) {
                llMenuSection.setVisibility(View.VISIBLE);
                refreshDisplayedMenu();
            } else {
                llMenuSection.setVisibility(View.GONE);
            }
        });

        // 2. לחיצה על כפתור לו"ז עוברת למסך Schedule
        btnSchedule.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, Schedule.class)));

        // 3. לחיצה על כפתור דירוג האירוע פותחת את חלונית הדירוג
        btnRateEvent.setOnClickListener(v -> showRatingDialog());

        // פתיחה אוטומטית של הדירוג אם המשתמש לחץ על ה-Notification של 00:00
        if (getIntent().getBooleanExtra("OPEN_RATING_DIALOG", false)) {
            showRatingDialog();
        }

        // 3 כפתורי המשנה בתוך תפריט "ימה"
        btnReception.setOnClickListener(v -> {
            currentCategory = CATEGORY_RECEPTION;
            refreshDisplayedMenu();
        });

        btnChef.setOnClickListener(v -> {
            currentCategory = CATEGORY_CHEF;
            refreshDisplayedMenu();
        });

        btnMainDish.setOnClickListener(v -> {
            currentCategory = CATEGORY_MAIN;
            refreshDisplayedMenu();
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION);
        ContextCompat.registerReceiver(this, networkReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    @Override
    protected void onStop() {
        super.onStop();
        try {
            unregisterReceiver(networkReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        detachEventMenuListeners();
        if (activeEventIdListener != null) {
            dbRef.child(EventRepository.NODE_ACTIVE_EVENT).removeEventListener(activeEventIdListener);
        }
        if (ratingsListener != null) {
            dbRef.child("Ratings").removeEventListener(ratingsListener);
        }
    }

    // יצירת תפריט עליון (Options Menu)
    @Override
    public boolean onCreateOptionsMenu(android.view.Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_schedule) {
            startActivity(new Intent(this, Schedule.class));
            return true;
        } else if (id == R.id.action_rate) {
            showRatingDialog();
            return true;
        } else if (id == R.id.action_manager) {
            EventRepository.showManagerPinDialog(this);
            return true;
        } else if (id == R.id.action_change_guest) {
            sharedPreferences.edit().clear().apply();
            Intent intent = new Intent(this, Wellcome.class);
            startActivity(intent);
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void listenToActiveEvent() {
        activeEventIdListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String newEventId = snapshot.getValue(String.class);
                if (newEventId == null || newEventId.trim().isEmpty()) {
                    newEventId = EventRepository.DEFAULT_EVENT_ID;
                }
                if (!newEventId.equals(currentActiveEventId)) {
                    attachEventMenuListeners(newEventId);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (currentActiveEventId == null) {
                    attachEventMenuListeners(EventRepository.DEFAULT_EVENT_ID);
                }
            }
        };
        dbRef.child(EventRepository.NODE_ACTIVE_EVENT).addValueEventListener(activeEventIdListener);
    }

    private void attachEventMenuListeners(String eventId) {
        detachEventMenuListeners();
        currentActiveEventId = eventId;

        DatabaseReference eventRef = dbRef.child(EventRepository.NODE_EVENTS).child(eventId);
        activeCoupleRef = eventRef.child("coupleName");
        activeReceptionRef = eventRef.child(EventRepository.NODE_MENU).child(EventRepository.NODE_RECEPTION);
        activeChefRef = eventRef.child(EventRepository.NODE_MENU).child(EventRepository.NODE_CHEF);
        activeMainRef = eventRef.child(EventRepository.NODE_MENU).child(EventRepository.NODE_MAIN);

        coupleListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String couple = snapshot.getValue(String.class);
                if (couple != null && !couple.trim().isEmpty()) {
                    tvEventCouple.setText("האירוע של " + couple);
                    tvEventCouple.setVisibility(View.VISIBLE);
                } else {
                    tvEventCouple.setVisibility(View.GONE);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        receptionListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                receptionItems.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    ReceptionStation item = child.getValue(ReceptionStation.class);
                    if (item != null) {
                        if (item.getId() == null) item.setId(child.getKey());
                        receptionItems.add(item);
                    }
                }
                EventRepository.sortReceptionStations(receptionItems);
                if (currentCategory == CATEGORY_RECEPTION) {
                    refreshDisplayedMenu();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        chefListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                chefItems.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    ChefDish item = child.getValue(ChefDish.class);
                    if (item != null) {
                        if (item.getId() == null) item.setId(child.getKey());
                        chefItems.add(item);
                    }
                }
                if (currentCategory == CATEGORY_CHEF) {
                    refreshDisplayedMenu();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        mainListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                mainDishItems.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    MainDish item = child.getValue(MainDish.class);
                    if (item != null) {
                        if (item.getId() == null) item.setId(child.getKey());
                        mainDishItems.add(item);
                    }
                }
                if (currentCategory == CATEGORY_MAIN) {
                    refreshDisplayedMenu();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        activeCoupleRef.addValueEventListener(coupleListener);
        activeReceptionRef.addValueEventListener(receptionListener);
        activeChefRef.addValueEventListener(chefListener);
        activeMainRef.addValueEventListener(mainListener);
    }

    private void detachEventMenuListeners() {
        if (activeCoupleRef != null && coupleListener != null) {
            activeCoupleRef.removeEventListener(coupleListener);
        }
        if (activeReceptionRef != null && receptionListener != null) {
            activeReceptionRef.removeEventListener(receptionListener);
        }
        if (activeChefRef != null && chefListener != null) {
            activeChefRef.removeEventListener(chefListener);
        }
        if (activeMainRef != null && mainListener != null) {
            activeMainRef.removeEventListener(mainListener);
        }
    }

    private void refreshDisplayedMenu() {
        displayedMenuItems.clear();
        if (currentCategory == CATEGORY_RECEPTION) {
            tvCurrentCategory.setText("תפריט \"ימה\" - עמדות קבלת פנים");
            displayedMenuItems.addAll(receptionItems);
        } else if (currentCategory == CATEGORY_CHEF) {
            tvCurrentCategory.setText("תפריט \"ימה\" - מנות שף");
            displayedMenuItems.addAll(chefItems);
        } else {
            tvCurrentCategory.setText("תפריט \"ימה\" - מנות עיקריות");
            displayedMenuItems.addAll(mainDishItems);
        }
        tvEmptyMenu.setVisibility(displayedMenuItems.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    // קריאה מ-Firebase Realtime Database באמצעות ValueEventListener
    private void listenToRatingsFromFirebase() {
        ratingsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                totalRatingsCount = snapshot.getChildrenCount();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                // שמירה על יציבות האפליקציה גם במקרה של שגיאת הרשאות/רשת
            }
        };
        dbRef.child("Ratings").addValueEventListener(ratingsListener);
    }

    private void showRatingDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.rating, null);
        RatingBar rbFood = dialogView.findViewById(R.id.rbFood);
        RatingBar rbLocation = dialogView.findViewById(R.id.rbLocation);
        RatingBar rbService = dialogView.findViewById(R.id.rbService);

        new AlertDialog.Builder(this)
                .setTitle("דירוג האירוע באולם \"ימה\"")
                .setView(dialogView)
                .setPositiveButton("שלח דירוג", (dialog, which) -> {
                    DatabaseReference newRatingRef = dbRef.child("Ratings").push();
                    String ratingId = newRatingRef.getKey();

                    EventRating rating = new EventRating(
                            ratingId,
                            guestPhone,
                            rbFood.getRating(),
                            rbLocation.getRating(),
                            rbService.getRating()
                    );

                    newRatingRef.setValue(rating);
                    Toast.makeText(MainActivity.this,
                            "תודה! " + rating.getSummaryInfo() + " נשמר",
                            Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("ביטול", null)
                .show();
    }

    // מתאם פולימורפי העובד מול ממשק Displayable
    private static class DisplayableAdapter extends RecyclerView.Adapter<DisplayableAdapter.ItemViewHolder> {
        private final List<Displayable> items;

        DisplayableAdapter(List<Displayable> items) {
            this.items = items;
        }

        @NonNull
        @Override
        public ItemViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.menu, parent, false);
            return new ItemViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ItemViewHolder holder, int position) {
            Displayable item = items.get(position);
            holder.tvTitle.setText(item.getDisplayTitle());
            holder.tvDesc.setText(item.getDisplaySubtitle());
            holder.tvCategory.setText(item.getDisplayTag());
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class ItemViewHolder extends RecyclerView.ViewHolder {
            TextView tvTitle, tvDesc, tvCategory;

            ItemViewHolder(@NonNull View itemView) {
                super(itemView);
                tvTitle = itemView.findViewById(R.id.tvItemTitle);
                tvDesc = itemView.findViewById(R.id.tvItemDesc);
                tvCategory = itemView.findViewById(R.id.tvItemCategory);
            }
        }
    }
}
