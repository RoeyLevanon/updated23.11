package com.example.myapplication;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * מסך ניהול לאולם "ימה": מאפשר למנהל המקום להקים זוגות חדשים,
 * להפעיל את האירוע הפעיל לאורחים, לבחור מנות ועמדות מתוך מאגר האולם (Catalog)
 * באמצעות סימון צ'קבוקסים, ולערוך לוח זמנים בזמן אמת ב-Firebase.
 */
public class ManagerActivity extends AppCompatActivity {

    private static final int TAB_RECEPTION = 0;
    private static final int TAB_CHEF = 1;
    private static final int TAB_MAIN = 2;
    private static final int TAB_SCHEDULE = 3;

    private static final int COLOR_TAB_ACTIVE = Color.parseColor("#1B5E20");
    private static final int COLOR_TAB_INACTIVE = Color.parseColor("#78909C");

    private TextView tvActiveEventBanner, tvManagerCategory, tvManagerEmpty;
    private Spinner spEvents;
    private Button btnActivateEvent, btnAddEvent, btnEditEvent, btnDeleteEvent, btnManageCatalog;
    private Button btnTabReception, btnTabChef, btnTabMain, btnTabSchedule;
    private Button btnPickFromCatalog, btnAddItem, btnBackManager;
    private RecyclerView rvManagerItems;

    private DatabaseReference rootRef;
    private ValueEventListener activeEventIdListener, eventsListListener;

    private DatabaseReference selectedReceptionRef, selectedChefRef, selectedMainRef, selectedScheduleRef;
    private ValueEventListener receptionListener, chefListener, mainListener, scheduleListener;

    private DatabaseReference catalogReceptionRef, catalogChefRef, catalogMainRef;
    private ValueEventListener catalogReceptionListener, catalogChefListener, catalogMainListener;

    private final List<EventInfo> eventList = new ArrayList<>();
    private ArrayAdapter<EventInfo> spinnerAdapter;
    private boolean suppressSpinnerCallback = false;

    private String activeEventId = null;
    private String selectedEventId = null;
    private String pendingSelectEventId = null;
    private int currentTab = TAB_MAIN;

    private final List<ReceptionStation> receptionList = new ArrayList<>();
    private final List<ChefDish> chefList = new ArrayList<>();
    private final List<MainDish> mainDishList = new ArrayList<>();
    private final List<ScheduleEvent> scheduleList = new ArrayList<>();

    private final List<ReceptionStation> catalogReceptionList = new ArrayList<>();
    private final List<ChefDish> catalogChefList = new ArrayList<>();
    private final List<MainDish> catalogMainDishList = new ArrayList<>();

    private final List<Displayable> displayedItems = new ArrayList<>();
    private ManagerItemAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manager);

        tvActiveEventBanner = findViewById(R.id.tvActiveEventBanner);
        spEvents = findViewById(R.id.spEvents);
        btnActivateEvent = findViewById(R.id.btnActivateEvent);
        btnAddEvent = findViewById(R.id.btnAddEvent);
        btnEditEvent = findViewById(R.id.btnEditEvent);
        btnDeleteEvent = findViewById(R.id.btnDeleteEvent);
        btnManageCatalog = findViewById(R.id.btnManageCatalog);

        btnTabReception = findViewById(R.id.btnTabReception);
        btnTabChef = findViewById(R.id.btnTabChef);
        btnTabMain = findViewById(R.id.btnTabMain);
        btnTabSchedule = findViewById(R.id.btnTabSchedule);

        tvManagerCategory = findViewById(R.id.tvManagerCategory);
        tvManagerEmpty = findViewById(R.id.tvManagerEmpty);
        rvManagerItems = findViewById(R.id.rvManagerItems);
        btnPickFromCatalog = findViewById(R.id.btnPickFromCatalog);
        btnAddItem = findViewById(R.id.btnAddItem);
        btnBackManager = findViewById(R.id.btnBackManager);

        rootRef = FirebaseDatabase.getInstance().getReference();
        EventRepository.seedDefaultEventIfNeeded(rootRef);

        spinnerAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, eventList);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spEvents.setAdapter(spinnerAdapter);

        spEvents.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (suppressSpinnerCallback || position < 0 || position >= eventList.size()) {
                    return;
                }
                EventInfo chosen = eventList.get(position);
                if (chosen.getEventId() != null && !chosen.getEventId().equals(selectedEventId)) {
                    attachSelectedEventListeners(chosen.getEventId());
                    updateCategoryHeaderAndButtons();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        rvManagerItems.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ManagerItemAdapter(displayedItems, new ManagerItemAdapter.OnItemActionListener() {
            @Override
            public void onEdit(int position) {
                openEditDialogForPosition(position);
            }

            @Override
            public void onDelete(int position) {
                confirmDeleteAtPosition(position);
            }
        });
        rvManagerItems.setAdapter(adapter);

        // כפתורי ניהול זוגות ומאגר
        btnActivateEvent.setOnClickListener(v -> activateSelectedEvent());
        btnAddEvent.setOnClickListener(v -> showEventDialog(null));
        btnEditEvent.setOnClickListener(v -> {
            EventInfo current = getSelectedEventInfo();
            if (current != null) {
                showEventDialog(current);
            }
        });
        btnDeleteEvent.setOnClickListener(v -> confirmDeleteSelectedEvent());
        btnManageCatalog.setOnClickListener(v -> {
            Intent intent = new Intent(this, CatalogActivity.class);
            int initialTab = (currentTab == TAB_SCHEDULE) ? CatalogActivity.TAB_MAIN : currentTab;
            intent.putExtra(CatalogActivity.EXTRA_INITIAL_TAB, initialTab);
            startActivity(intent);
        });

        // כפתורי קטגוריות
        btnTabReception.setOnClickListener(v -> selectTab(TAB_RECEPTION));
        btnTabChef.setOnClickListener(v -> selectTab(TAB_CHEF));
        btnTabMain.setOnClickListener(v -> selectTab(TAB_MAIN));
        btnTabSchedule.setOnClickListener(v -> selectTab(TAB_SCHEDULE));

        btnPickFromCatalog.setOnClickListener(v -> showCatalogPickerDialog());
        btnAddItem.setOnClickListener(v -> openAddDialogForCurrentTab());
        btnBackManager.setOnClickListener(v -> finish());

        updateTabVisuals();
        updateCategoryHeaderAndButtons();
        listenToCatalog();
        listenToActiveEventId();
        listenToEventsMetadata();
    }

    private void listenToCatalog() {
        DatabaseReference catalogRef = rootRef.child(EventRepository.NODE_CATALOG);
        catalogReceptionRef = catalogRef.child(EventRepository.NODE_RECEPTION);
        catalogChefRef = catalogRef.child(EventRepository.NODE_CHEF);
        catalogMainRef = catalogRef.child(EventRepository.NODE_MAIN);

        catalogReceptionListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                catalogReceptionList.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    ReceptionStation st = child.getValue(ReceptionStation.class);
                    if (st != null) {
                        if (st.getId() == null) st.setId(child.getKey());
                        catalogReceptionList.add(st);
                    }
                }
                EventRepository.sortReceptionStations(catalogReceptionList);
                if (currentTab == TAB_RECEPTION) updateCategoryHeaderAndButtons();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        catalogChefListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                catalogChefList.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    ChefDish dish = child.getValue(ChefDish.class);
                    if (dish != null) {
                        if (dish.getId() == null) dish.setId(child.getKey());
                        catalogChefList.add(dish);
                    }
                }
                if (currentTab == TAB_CHEF) updateCategoryHeaderAndButtons();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        catalogMainListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                catalogMainDishList.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    MainDish dish = child.getValue(MainDish.class);
                    if (dish != null) {
                        if (dish.getId() == null) dish.setId(child.getKey());
                        catalogMainDishList.add(dish);
                    }
                }
                if (currentTab == TAB_MAIN) updateCategoryHeaderAndButtons();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        catalogReceptionRef.addValueEventListener(catalogReceptionListener);
        catalogChefRef.addValueEventListener(catalogChefListener);
        catalogMainRef.addValueEventListener(catalogMainListener);
    }

    private void listenToActiveEventId() {
        activeEventIdListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                activeEventId = snapshot.getValue(String.class);
                updateActiveBanner();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        rootRef.child(EventRepository.NODE_ACTIVE_EVENT).addValueEventListener(activeEventIdListener);
    }

    private void listenToEventsMetadata() {
        eventsListListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<EventInfo> updated = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    String id = child.getKey();
                    String coupleName = child.child("coupleName").getValue(String.class);
                    String eventDate = child.child("eventDate").getValue(String.class);
                    if (coupleName == null || coupleName.trim().isEmpty()) {
                        coupleName = "אירוע ללא שם";
                    }
                    updated.add(new EventInfo(id, coupleName, eventDate != null ? eventDate : ""));
                }

                if (!isEventMetadataSame(eventList, updated)) {
                    eventList.clear();
                    eventList.addAll(updated);

                    String targetId = pendingSelectEventId != null
                            ? pendingSelectEventId
                            : (selectedEventId != null ? selectedEventId : activeEventId);
                    pendingSelectEventId = null;

                    int targetIndex = findEventIndexById(targetId);
                    if (targetIndex == -1 && !eventList.isEmpty()) {
                        targetIndex = 0;
                    }

                    suppressSpinnerCallback = true;
                    spinnerAdapter.notifyDataSetChanged();
                    if (targetIndex >= 0) {
                        spEvents.setSelection(targetIndex, false);
                        String chosenId = eventList.get(targetIndex).getEventId();
                        if (chosenId != null && !chosenId.equals(selectedEventId)) {
                            attachSelectedEventListeners(chosenId);
                        }
                    } else {
                        detachSelectedEventListeners();
                        selectedEventId = null;
                        receptionList.clear();
                        chefList.clear();
                        mainDishList.clear();
                        scheduleList.clear();
                        refreshDisplayedList();
                    }
                    suppressSpinnerCallback = false;
                }

                updateActiveBanner();
                updateCategoryHeaderAndButtons();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(ManagerActivity.this, "שגיאה בטעינת אירועים: " + error.getMessage(), Toast.LENGTH_SHORT).show();
            }
        };
        rootRef.child(EventRepository.NODE_EVENTS).addValueEventListener(eventsListListener);
    }

    private boolean isEventMetadataSame(List<EventInfo> a, List<EventInfo> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            EventInfo x = a.get(i);
            EventInfo y = b.get(i);
            if (!safeEq(x.getEventId(), y.getEventId())
                    || !safeEq(x.getCoupleName(), y.getCoupleName())
                    || !safeEq(x.getEventDate(), y.getEventDate())) {
                return false;
            }
        }
        return true;
    }

    private boolean safeEq(String s1, String s2) {
        return s1 == null ? s2 == null : s1.equals(s2);
    }

    private String safeLower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }

    private int findEventIndexById(String eventId) {
        if (eventId == null) return -1;
        for (int i = 0; i < eventList.size(); i++) {
            if (eventId.equals(eventList.get(i).getEventId())) {
                return i;
            }
        }
        return -1;
    }

    private EventInfo getSelectedEventInfo() {
        int idx = findEventIndexById(selectedEventId);
        return idx >= 0 ? eventList.get(idx) : null;
    }

    private void updateActiveBanner() {
        int idx = findEventIndexById(activeEventId);
        if (idx >= 0) {
            tvActiveEventBanner.setText("פעיל כרגע לאורחים: " + eventList.get(idx).getSummaryInfo());
        } else {
            tvActiveEventBanner.setText("טרם נבחר אירוע פעיל לאורחים");
        }
    }

    private void attachSelectedEventListeners(String eventId) {
        detachSelectedEventListeners();
        selectedEventId = eventId;

        DatabaseReference eventRef = rootRef.child(EventRepository.NODE_EVENTS).child(eventId);
        selectedReceptionRef = eventRef.child(EventRepository.NODE_MENU).child(EventRepository.NODE_RECEPTION);
        selectedChefRef = eventRef.child(EventRepository.NODE_MENU).child(EventRepository.NODE_CHEF);
        selectedMainRef = eventRef.child(EventRepository.NODE_MENU).child(EventRepository.NODE_MAIN);
        selectedScheduleRef = eventRef.child(EventRepository.NODE_SCHEDULE);

        receptionListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                receptionList.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    ReceptionStation st = child.getValue(ReceptionStation.class);
                    if (st != null) {
                        if (st.getId() == null) st.setId(child.getKey());
                        receptionList.add(st);
                    }
                }
                EventRepository.sortReceptionStations(receptionList);
                if (currentTab == TAB_RECEPTION) refreshDisplayedList();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        chefListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                chefList.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    ChefDish dish = child.getValue(ChefDish.class);
                    if (dish != null) {
                        if (dish.getId() == null) dish.setId(child.getKey());
                        chefList.add(dish);
                    }
                }
                if (currentTab == TAB_CHEF) refreshDisplayedList();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        mainListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                mainDishList.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    MainDish dish = child.getValue(MainDish.class);
                    if (dish != null) {
                        if (dish.getId() == null) dish.setId(child.getKey());
                        mainDishList.add(dish);
                    }
                }
                if (currentTab == TAB_MAIN) refreshDisplayedList();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        scheduleListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                scheduleList.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    ScheduleEvent ev = child.getValue(ScheduleEvent.class);
                    if (ev != null) {
                        if (ev.getEventId() == null) ev.setEventId(child.getKey());
                        scheduleList.add(ev);
                    }
                }
                EventRepository.sortScheduleEvents(scheduleList);
                if (currentTab == TAB_SCHEDULE) refreshDisplayedList();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        selectedReceptionRef.addValueEventListener(receptionListener);
        selectedChefRef.addValueEventListener(chefListener);
        selectedMainRef.addValueEventListener(mainListener);
        selectedScheduleRef.addValueEventListener(scheduleListener);
    }

    private void detachSelectedEventListeners() {
        if (selectedReceptionRef != null && receptionListener != null) {
            selectedReceptionRef.removeEventListener(receptionListener);
        }
        if (selectedChefRef != null && chefListener != null) {
            selectedChefRef.removeEventListener(chefListener);
        }
        if (selectedMainRef != null && mainListener != null) {
            selectedMainRef.removeEventListener(mainListener);
        }
        if (selectedScheduleRef != null && scheduleListener != null) {
            selectedScheduleRef.removeEventListener(scheduleListener);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        detachSelectedEventListeners();
        if (catalogReceptionRef != null && catalogReceptionListener != null) {
            catalogReceptionRef.removeEventListener(catalogReceptionListener);
        }
        if (catalogChefRef != null && catalogChefListener != null) {
            catalogChefRef.removeEventListener(catalogChefListener);
        }
        if (catalogMainRef != null && catalogMainListener != null) {
            catalogMainRef.removeEventListener(catalogMainListener);
        }
        if (activeEventIdListener != null) {
            rootRef.child(EventRepository.NODE_ACTIVE_EVENT).removeEventListener(activeEventIdListener);
        }
        if (eventsListListener != null) {
            rootRef.child(EventRepository.NODE_EVENTS).removeEventListener(eventsListListener);
        }
    }

    private void selectTab(int tab) {
        currentTab = tab;
        updateTabVisuals();
        updateCategoryHeaderAndButtons();
        refreshDisplayedList();
    }

    private void updateTabVisuals() {
        styleTabButton(btnTabReception, currentTab == TAB_RECEPTION);
        styleTabButton(btnTabChef, currentTab == TAB_CHEF);
        styleTabButton(btnTabMain, currentTab == TAB_MAIN);
        styleTabButton(btnTabSchedule, currentTab == TAB_SCHEDULE);
    }

    private void styleTabButton(Button button, boolean active) {
        button.setBackgroundTintList(ColorStateList.valueOf(active ? COLOR_TAB_ACTIVE : COLOR_TAB_INACTIVE));
        button.setTextColor(Color.WHITE);
    }

    private void updateCategoryHeaderAndButtons() {
        EventInfo info = getSelectedEventInfo();
        String coupleSuffix = info != null ? " - " + info.getCoupleName() : "";

        if (currentTab == TAB_RECEPTION) {
            tvManagerCategory.setText("עמדות קבלת פנים" + coupleSuffix);
            btnPickFromCatalog.setVisibility(View.VISIBLE);
            btnPickFromCatalog.setText("בחר מהמאגר (" + catalogReceptionList.size() + ")");
            btnAddItem.setText("+ חדש");
            tvManagerEmpty.setText("עדיין לא נבחרו עמדות לזוג - לחץ על \"בחר מהמאגר\" למטה");
        } else if (currentTab == TAB_CHEF) {
            tvManagerCategory.setText("מנות שף" + coupleSuffix);
            btnPickFromCatalog.setVisibility(View.VISIBLE);
            btnPickFromCatalog.setText("בחר מהמאגר (" + catalogChefList.size() + ")");
            btnAddItem.setText("+ חדש");
            tvManagerEmpty.setText("עדיין לא נבחרו מנות שף לזוג - לחץ על \"בחר מהמאגר\" למטה");
        } else if (currentTab == TAB_MAIN) {
            tvManagerCategory.setText("מנות עיקריות" + coupleSuffix);
            btnPickFromCatalog.setVisibility(View.VISIBLE);
            btnPickFromCatalog.setText("בחר מהמאגר (" + catalogMainDishList.size() + ")");
            btnAddItem.setText("+ חדש");
            tvManagerEmpty.setText("עדיין לא נבחרו מנות עיקריות לזוג - לחץ על \"בחר מהמאגר\" למטה");
        } else {
            tvManagerCategory.setText("לוח זמנים" + coupleSuffix);
            btnPickFromCatalog.setVisibility(View.GONE);
            btnAddItem.setText("+ הוסף שלב בלו\"ז");
            tvManagerEmpty.setText("עדיין לא הוזן לוח זמנים לאירוע זה");
        }
    }

    private void refreshDisplayedList() {
        displayedItems.clear();
        boolean isMenuTab = currentTab != TAB_SCHEDULE;
        if (currentTab == TAB_RECEPTION) {
            displayedItems.addAll(receptionList);
        } else if (currentTab == TAB_CHEF) {
            displayedItems.addAll(chefList);
        } else if (currentTab == TAB_MAIN) {
            displayedItems.addAll(mainDishList);
        } else {
            displayedItems.addAll(scheduleList);
        }
        adapter.setMenuMode(isMenuTab);
        tvManagerEmpty.setVisibility(displayedItems.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    // ---------- בחירת מנות ועמדות מתוך מאגר האולם ----------

    private void showCatalogPickerDialog() {
        if (selectedEventId == null) {
            Toast.makeText(this, "צור או בחר זוג תחילה", Toast.LENGTH_SHORT).show();
            return;
        }
        if (currentTab == TAB_SCHEDULE) {
            return;
        }

        final int tab = currentTab;
        final List<PickableEntry> allEntries = new ArrayList<>();
        final Set<String> catalogIds = new HashSet<>();
        final Set<String> selectedIds = new HashSet<>();
        final String dialogTitle;

        if (tab == TAB_RECEPTION) {
            dialogTitle = "בחר עמדות קבלת פנים";
            for (ReceptionStation st : catalogReceptionList) {
                allEntries.add(new PickableEntry(st.getId(), st));
                catalogIds.add(st.getId());
            }
            for (ReceptionStation st : receptionList) {
                if (catalogIds.contains(st.getId())) {
                    selectedIds.add(st.getId());
                }
            }
        } else if (tab == TAB_CHEF) {
            dialogTitle = "בחר מנות שף";
            for (ChefDish dish : catalogChefList) {
                allEntries.add(new PickableEntry(dish.getId(), dish));
                catalogIds.add(dish.getId());
            }
            for (ChefDish dish : chefList) {
                if (catalogIds.contains(dish.getId())) {
                    selectedIds.add(dish.getId());
                }
            }
        } else {
            dialogTitle = "בחר מנות עיקריות";
            for (MainDish dish : catalogMainDishList) {
                allEntries.add(new PickableEntry(dish.getId(), dish));
                catalogIds.add(dish.getId());
            }
            for (MainDish dish : mainDishList) {
                if (catalogIds.contains(dish.getId())) {
                    selectedIds.add(dish.getId());
                }
            }
        }

        if (allEntries.isEmpty()) {
            Toast.makeText(this, "המאגר ריק - הוסף פריטים דרך \"ניהול מאגר האולם\"", Toast.LENGTH_LONG).show();
            return;
        }

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_catalog_picker, null);
        EditText etSearch = dialogView.findViewById(R.id.etCatalogSearch);
        TextView tvCount = dialogView.findViewById(R.id.tvPickerCount);
        TextView tvEmpty = dialogView.findViewById(R.id.tvPickerEmpty);
        Button btnSelectAll = dialogView.findViewById(R.id.btnSelectAllVisible);
        Button btnClearAll = dialogView.findViewById(R.id.btnClearVisible);
        RecyclerView rvPicker = dialogView.findViewById(R.id.rvCatalogPicker);

        // התאמת גובה הרשימה כדי שהחלונית תיראה טוב גם במסכים קטנים
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int minH = (int) (220 * getResources().getDisplayMetrics().density);
        int maxH = (int) (360 * getResources().getDisplayMetrics().density);
        ViewGroup.LayoutParams lp = rvPicker.getLayoutParams();
        lp.height = Math.max(minH, Math.min(maxH, (int) (screenH * 0.45f)));
        rvPicker.setLayoutParams(lp);

        final List<PickableEntry> visibleEntries = new ArrayList<>(allEntries);
        final Runnable updateCount = () ->
                tvCount.setText("נבחרו " + selectedIds.size() + " מתוך " + allEntries.size());

        rvPicker.setLayoutManager(new LinearLayoutManager(this));
        CatalogPickerAdapter pickerAdapter = new CatalogPickerAdapter(visibleEntries, selectedIds, updateCount);
        rvPicker.setAdapter(pickerAdapter);
        updateCount.run();

        final Runnable applyFilter = () -> {
            String query = safeLower(etSearch.getText().toString().trim());
            visibleEntries.clear();
            for (PickableEntry entry : allEntries) {
                if (query.isEmpty()
                        || safeLower(entry.item.getDisplayTitle()).contains(query)
                        || safeLower(entry.item.getDisplaySubtitle()).contains(query)
                        || safeLower(entry.item.getDisplayTag()).contains(query)) {
                    visibleEntries.add(entry);
                }
            }
            tvEmpty.setVisibility(visibleEntries.isEmpty() ? View.VISIBLE : View.GONE);
            pickerAdapter.notifyDataSetChanged();
        };

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyFilter.run();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        btnSelectAll.setOnClickListener(v -> {
            for (PickableEntry entry : visibleEntries) {
                selectedIds.add(entry.id);
            }
            pickerAdapter.notifyDataSetChanged();
            updateCount.run();
        });

        btnClearAll.setOnClickListener(v -> {
            for (PickableEntry entry : visibleEntries) {
                selectedIds.remove(entry.id);
            }
            pickerAdapter.notifyDataSetChanged();
            updateCount.run();
        });

        EventInfo info = getSelectedEventInfo();
        String fullTitle = info != null ? dialogTitle + " - " + info.getCoupleName() : dialogTitle;

        new AlertDialog.Builder(this)
                .setTitle(fullTitle)
                .setView(dialogView)
                .setPositiveButton("שמור בחירה לזוג", (dialog, which) -> applyCatalogSelectionToEvent(tab, selectedIds))
                .setNegativeButton("ביטול", null)
                .show();
    }

    private void applyCatalogSelectionToEvent(int tab, Set<String> selectedIds) {
        Map<String, Object> updates = new HashMap<>();
        Set<String> existingIds = new HashSet<>();
        DatabaseReference targetRef;

        if (tab == TAB_RECEPTION) {
            targetRef = selectedReceptionRef;
            for (ReceptionStation st : receptionList) existingIds.add(st.getId());
            for (ReceptionStation cat : catalogReceptionList) {
                String id = cat.getId();
                if (selectedIds.contains(id)) {
                    // שומרים התאמה אישית קיימת לזוג אם המנה כבר הייתה מסומנת
                    if (!existingIds.contains(id)) {
                        updates.put(id, new ReceptionStation(
                                id, cat.getName(), cat.getDescription(), cat.getStationNumber(), cat.getLocationArea()));
                    }
                } else if (existingIds.contains(id)) {
                    updates.put(id, null);
                }
            }
        } else if (tab == TAB_CHEF) {
            targetRef = selectedChefRef;
            for (ChefDish dish : chefList) existingIds.add(dish.getId());
            for (ChefDish cat : catalogChefList) {
                String id = cat.getId();
                if (selectedIds.contains(id)) {
                    if (!existingIds.contains(id)) {
                        updates.put(id, new ChefDish(
                                id, cat.getName(), cat.getDescription(), cat.isSharedOnTable()));
                    }
                } else if (existingIds.contains(id)) {
                    updates.put(id, null);
                }
            }
        } else {
            targetRef = selectedMainRef;
            for (MainDish dish : mainDishList) existingIds.add(dish.getId());
            for (MainDish cat : catalogMainDishList) {
                String id = cat.getId();
                if (selectedIds.contains(id)) {
                    if (!existingIds.contains(id)) {
                        updates.put(id, new MainDish(
                                id, cat.getName(), cat.getDescription(), cat.isVegetarian(), cat.getSideDish()));
                    }
                } else if (existingIds.contains(id)) {
                    updates.put(id, null);
                }
            }
        }

        if (updates.isEmpty()) {
            Toast.makeText(this, "לא בוצעו שינויים", Toast.LENGTH_SHORT).show();
            return;
        }

        targetRef.updateChildren(updates)
                .addOnSuccessListener(unused ->
                        Toast.makeText(this, "הבחירה עודכנה לזוג בהצלחה!", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e ->
                        Toast.makeText(this, "שגיאה בעדכון: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    // ---------- ניהול זוגות / אירועים ----------

    private void activateSelectedEvent() {
        EventInfo selected = getSelectedEventInfo();
        if (selected == null || selected.getEventId() == null) {
            Toast.makeText(this, "בחר אירוע מהרשימה", Toast.LENGTH_SHORT).show();
            return;
        }
        rootRef.child(EventRepository.NODE_ACTIVE_EVENT).setValue(selected.getEventId())
                .addOnSuccessListener(unused ->
                        Toast.makeText(this, "הופעל! האורחים רואים כעת את האירוע של " + selected.getCoupleName(), Toast.LENGTH_LONG).show())
                .addOnFailureListener(e ->
                        Toast.makeText(this, "שגיאה בהפעלה: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void showEventDialog(EventInfo existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_event, null);
        EditText etCoupleName = view.findViewById(R.id.etCoupleName);
        EditText etEventDate = view.findViewById(R.id.etEventDate);
        CheckBox cbTemplateSchedule = view.findViewById(R.id.cbTemplateSchedule);

        boolean isEdit = existing != null;
        if (isEdit) {
            etCoupleName.setText(existing.getCoupleName());
            etEventDate.setText(existing.getEventDate());
            cbTemplateSchedule.setVisibility(View.GONE);
        } else {
            Calendar cal = Calendar.getInstance();
            etEventDate.setText(String.format(Locale.US, "%02d/%02d/%04d",
                    cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR)));
        }

        etEventDate.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            DatePickerDialog picker = new DatePickerDialog(this, (dp, year, month, day) ->
                    etEventDate.setText(String.format(Locale.US, "%02d/%02d/%04d", day, month + 1, year)),
                    cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
            picker.show();
        });

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(isEdit ? "עריכת פרטי זוג" : "הוספת זוג חדש")
                .setView(view)
                .setPositiveButton("שמור", null)
                .setNegativeButton("ביטול", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String coupleName = etCoupleName.getText().toString().trim();
            String eventDate = etEventDate.getText().toString().trim();
            if (coupleName.isEmpty()) {
                etCoupleName.setError("נא להזין את שם הזוג");
                return;
            }

            if (isEdit) {
                Map<String, Object> updates = new HashMap<>();
                updates.put("eventId", existing.getEventId());
                updates.put("coupleName", coupleName);
                updates.put("eventDate", eventDate);
                rootRef.child(EventRepository.NODE_EVENTS).child(existing.getEventId())
                        .updateChildren(updates)
                        .addOnSuccessListener(unused ->
                                Toast.makeText(this, "פרטי הזוג עודכנו", Toast.LENGTH_SHORT).show());
            } else {
                DatabaseReference newEventRef = rootRef.child(EventRepository.NODE_EVENTS).push();
                String newId = newEventRef.getKey();
                if (newId == null) return;

                Map<String, Object> meta = new HashMap<>();
                meta.put("eventId", newId);
                meta.put("coupleName", coupleName);
                meta.put("eventDate", eventDate);
                pendingSelectEventId = newId;

                newEventRef.updateChildren(meta).addOnSuccessListener(unused -> {
                    if (cbTemplateSchedule.isChecked()) {
                        DatabaseReference schedRef = newEventRef.child(EventRepository.NODE_SCHEDULE);
                        for (ScheduleEvent ev : EventRepository.getDefaultScheduleEvents()) {
                            schedRef.child(ev.getEventId()).setValue(ev);
                        }
                    }
                    Toast.makeText(this, "הזוג נוצר! לחץ על \"בחר מהמאגר\" כדי לסמן מנות ועמדות", Toast.LENGTH_LONG).show();
                });
            }
            dialog.dismiss();
        }));

        dialog.show();
    }

    private void confirmDeleteSelectedEvent() {
        EventInfo selected = getSelectedEventInfo();
        if (selected == null || selected.getEventId() == null) return;
        if (eventList.size() <= 1) {
            Toast.makeText(this, "חייב להישאר לפחות אירוע אחד במערכת", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("מחיקת אירוע")
                .setMessage("למחוק את האירוע של " + selected.getCoupleName() + " כולל התפריט והלו\"ז שלו?")
                .setPositiveButton("מחק", (dialog, which) -> {
                    String deleteId = selected.getEventId();
                    String replacementId = null;
                    for (EventInfo info : eventList) {
                        if (!deleteId.equals(info.getEventId())) {
                            replacementId = info.getEventId();
                            break;
                        }
                    }
                    final String nextId = replacementId;
                    pendingSelectEventId = nextId;

                    rootRef.child(EventRepository.NODE_EVENTS).child(deleteId).removeValue()
                            .addOnSuccessListener(unused -> {
                                if (deleteId.equals(activeEventId) && nextId != null) {
                                    rootRef.child(EventRepository.NODE_ACTIVE_EVENT).setValue(nextId);
                                }
                                Toast.makeText(this, "האירוע נמחק", Toast.LENGTH_SHORT).show();
                            });
                })
                .setNegativeButton("ביטול", null)
                .show();
    }

    // ---------- הוספה / עריכה / הסרה נקודתית לזוג ----------

    private void openAddDialogForCurrentTab() {
        if (selectedEventId == null) {
            Toast.makeText(this, "צור או בחר זוג תחילה", Toast.LENGTH_SHORT).show();
            return;
        }
        if (currentTab == TAB_RECEPTION) {
            showReceptionDialog(null);
        } else if (currentTab == TAB_CHEF) {
            showChefDialog(null);
        } else if (currentTab == TAB_MAIN) {
            showMainDishDialog(null);
        } else {
            showScheduleDialog(null);
        }
    }

    private void openEditDialogForPosition(int position) {
        if (position < 0) return;
        if (currentTab == TAB_RECEPTION && position < receptionList.size()) {
            showReceptionDialog(receptionList.get(position));
        } else if (currentTab == TAB_CHEF && position < chefList.size()) {
            showChefDialog(chefList.get(position));
        } else if (currentTab == TAB_MAIN && position < mainDishList.size()) {
            showMainDishDialog(mainDishList.get(position));
        } else if (currentTab == TAB_SCHEDULE && position < scheduleList.size()) {
            showScheduleDialog(scheduleList.get(position));
        }
    }

    private void confirmDeleteAtPosition(int position) {
        if (selectedEventId == null || position < 0) return;

        String title;
        String message;
        String actionLabel;
        DatabaseReference targetRef;

        if (currentTab == TAB_RECEPTION && position < receptionList.size()) {
            ReceptionStation item = receptionList.get(position);
            title = item.getName();
            message = "להסיר את \"" + title + "\" מהאירוע של הזוג? (תישאר במאגר האולם)";
            actionLabel = "הסר";
            targetRef = selectedReceptionRef.child(item.getId());
        } else if (currentTab == TAB_CHEF && position < chefList.size()) {
            ChefDish item = chefList.get(position);
            title = item.getName();
            message = "להסיר את \"" + title + "\" מהאירוע של הזוג? (תישאר במאגר האולם)";
            actionLabel = "הסר";
            targetRef = selectedChefRef.child(item.getId());
        } else if (currentTab == TAB_MAIN && position < mainDishList.size()) {
            MainDish item = mainDishList.get(position);
            title = item.getName();
            message = "להסיר את \"" + title + "\" מהאירוע של הזוג? (תישאר במאגר האולם)";
            actionLabel = "הסר";
            targetRef = selectedMainRef.child(item.getId());
        } else if (currentTab == TAB_SCHEDULE && position < scheduleList.size()) {
            ScheduleEvent item = scheduleList.get(position);
            title = item.getSummaryInfo();
            message = "למחוק את \"" + title + "\"?";
            actionLabel = "מחק";
            targetRef = selectedScheduleRef.child(item.getEventId());
        } else {
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle(actionLabel.equals("הסר") ? "הסרה מהאירוע" : "אישור מחיקה")
                .setMessage(message)
                .setPositiveButton(actionLabel, (dialog, which) -> targetRef.removeValue()
                        .addOnSuccessListener(unused ->
                                Toast.makeText(this, actionLabel.equals("הסר") ? "הוסר מהזוג" : "נמחק", Toast.LENGTH_SHORT).show()))
                .setNegativeButton("ביטול", null)
                .show();
    }

    private void showReceptionDialog(ReceptionStation existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_dish, null);
        EditText etName = view.findViewById(R.id.etDishName);
        EditText etDesc = view.findViewById(R.id.etDishDesc);
        View llReceptionFields = view.findViewById(R.id.llReceptionFields);
        EditText etStationNum = view.findViewById(R.id.etStationNumber);
        EditText etLocationArea = view.findViewById(R.id.etLocationArea);
        CheckBox cbSaveToCatalog = view.findViewById(R.id.cbSaveToCatalog);

        llReceptionFields.setVisibility(View.VISIBLE);

        boolean isEdit = existing != null;
        if (isEdit) {
            etName.setText(existing.getName());
            etDesc.setText(existing.getDescription());
            etStationNum.setText(String.valueOf(existing.getStationNumber()));
            etLocationArea.setText(existing.getLocationArea());
            cbSaveToCatalog.setVisibility(View.GONE);
        } else {
            etStationNum.setText(String.valueOf(receptionList.size() + 1));
            cbSaveToCatalog.setVisibility(View.VISIBLE);
            cbSaveToCatalog.setChecked(true);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(isEdit ? "עריכת עמדה לזוג בלבד" : "הוספת עמדה חדשה")
                .setView(view)
                .setPositiveButton("שמור", null)
                .setNegativeButton("ביטול", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String desc = etDesc.getText().toString().trim();
            String numStr = etStationNum.getText().toString().trim();
            String location = etLocationArea.getText().toString().trim();

            if (name.isEmpty()) {
                etName.setError("נא להזין שם עמדה");
                return;
            }
            int stationNumber = receptionList.size() + 1;
            if (!numStr.isEmpty()) {
                try {
                    stationNumber = Integer.parseInt(numStr);
                } catch (NumberFormatException e) {
                    etStationNum.setError("נא להזין מספר תקין");
                    return;
                }
            }
            if (location.isEmpty()) {
                location = "מתחם קבלת הפנים";
            }

            boolean saveCatalog = !isEdit && cbSaveToCatalog.isChecked();
            String id = isEdit ? existing.getId()
                    : (saveCatalog ? catalogReceptionRef.push().getKey() : selectedReceptionRef.push().getKey());
            if (id == null) return;

            ReceptionStation station = new ReceptionStation(id, name, desc, stationNumber, location);
            selectedReceptionRef.child(id).setValue(station);
            if (saveCatalog) {
                catalogReceptionRef.child(id).setValue(station);
                Toast.makeText(this, "העמדה נשמרה לזוג ולמאגר האולם", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "העמדה נשמרה לזוג", Toast.LENGTH_SHORT).show();
            }
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void showChefDialog(ChefDish existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_dish, null);
        EditText etName = view.findViewById(R.id.etDishName);
        EditText etDesc = view.findViewById(R.id.etDishDesc);
        CheckBox cbShared = view.findViewById(R.id.cbSharedOnTable);
        CheckBox cbSaveToCatalog = view.findViewById(R.id.cbSaveToCatalog);

        cbShared.setVisibility(View.VISIBLE);

        boolean isEdit = existing != null;
        if (isEdit) {
            etName.setText(existing.getName());
            etDesc.setText(existing.getDescription());
            cbShared.setChecked(existing.isSharedOnTable());
            cbSaveToCatalog.setVisibility(View.GONE);
        } else {
            cbShared.setChecked(true);
            cbSaveToCatalog.setVisibility(View.VISIBLE);
            cbSaveToCatalog.setChecked(true);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(isEdit ? "עריכת מנת שף לזוג בלבד" : "הוספת מנת שף חדשה")
                .setView(view)
                .setPositiveButton("שמור", null)
                .setNegativeButton("ביטול", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String desc = etDesc.getText().toString().trim();
            if (name.isEmpty()) {
                etName.setError("נא להזין שם מנה");
                return;
            }

            boolean saveCatalog = !isEdit && cbSaveToCatalog.isChecked();
            String id = isEdit ? existing.getId()
                    : (saveCatalog ? catalogChefRef.push().getKey() : selectedChefRef.push().getKey());
            if (id == null) return;

            ChefDish dish = new ChefDish(id, name, desc, cbShared.isChecked());
            selectedChefRef.child(id).setValue(dish);
            if (saveCatalog) {
                catalogChefRef.child(id).setValue(dish);
                Toast.makeText(this, "מנת השף נשמרה לזוג ולמאגר האולם", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "מנת השף נשמרה לזוג", Toast.LENGTH_SHORT).show();
            }
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void showMainDishDialog(MainDish existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_dish, null);
        EditText etName = view.findViewById(R.id.etDishName);
        EditText etDesc = view.findViewById(R.id.etDishDesc);
        View llMainFields = view.findViewById(R.id.llMainFields);
        EditText etSideDish = view.findViewById(R.id.etSideDish);
        CheckBox cbVegetarian = view.findViewById(R.id.cbVegetarian);
        CheckBox cbSaveToCatalog = view.findViewById(R.id.cbSaveToCatalog);

        llMainFields.setVisibility(View.VISIBLE);

        boolean isEdit = existing != null;
        if (isEdit) {
            etName.setText(existing.getName());
            etDesc.setText(existing.getDescription());
            etSideDish.setText(existing.getSideDish());
            cbVegetarian.setChecked(existing.isVegetarian());
            cbSaveToCatalog.setVisibility(View.GONE);
        } else {
            cbSaveToCatalog.setVisibility(View.VISIBLE);
            cbSaveToCatalog.setChecked(true);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(isEdit ? "עריכת מנה עיקרית לזוג בלבד" : "הוספת מנה עיקרית חדשה")
                .setView(view)
                .setPositiveButton("שמור", null)
                .setNegativeButton("ביטול", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String desc = etDesc.getText().toString().trim();
            String sideDish = etSideDish.getText().toString().trim();
            if (name.isEmpty()) {
                etName.setError("נא להזין שם מנה");
                return;
            }
            if (sideDish.isEmpty()) {
                sideDish = "לפי בחירת השף";
            }

            boolean saveCatalog = !isEdit && cbSaveToCatalog.isChecked();
            String id = isEdit ? existing.getId()
                    : (saveCatalog ? catalogMainRef.push().getKey() : selectedMainRef.push().getKey());
            if (id == null) return;

            MainDish dish = new MainDish(id, name, desc, cbVegetarian.isChecked(), sideDish);
            selectedMainRef.child(id).setValue(dish);
            if (saveCatalog) {
                catalogMainRef.child(id).setValue(dish);
                Toast.makeText(this, "המנה העיקרית נשמרה לזוג ולמאגר האולם", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "המנה העיקרית נשמרה לזוג", Toast.LENGTH_SHORT).show();
            }
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void showScheduleDialog(ScheduleEvent existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_schedule_item, null);
        EditText etTime = view.findViewById(R.id.etSchedTime);
        EditText etTitle = view.findViewById(R.id.etSchedTitle);
        EditText etDesc = view.findViewById(R.id.etSchedDesc);

        boolean isEdit = existing != null;
        final int[] chosenHour = {20};
        final int[] chosenMinute = {0};

        if (isEdit) {
            etTime.setText(existing.getTime());
            etTitle.setText(existing.getTitle());
            etDesc.setText(existing.getDescription());
            if (existing.getTime() != null && existing.getTime().contains(":")) {
                String[] parts = existing.getTime().split(":");
                try {
                    chosenHour[0] = Integer.parseInt(parts[0].trim());
                    chosenMinute[0] = Integer.parseInt(parts[1].trim());
                } catch (NumberFormatException ignored) {}
            }
        } else {
            etTime.setText("20:00");
        }

        etTime.setOnClickListener(v -> {
            TimePickerDialog picker = new TimePickerDialog(this, (tp, h, m) -> {
                chosenHour[0] = h;
                chosenMinute[0] = m;
                etTime.setText(String.format(Locale.US, "%02d:%02d", h, m));
            }, chosenHour[0], chosenMinute[0], true);
            picker.show();
        });

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(isEdit ? "עריכת שלב בלו\"ז" : "הוספת שלב בלו\"ז")
                .setView(view)
                .setPositiveButton("שמור", null)
                .setNegativeButton("ביטול", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String time = etTime.getText().toString().trim();
            String title = etTitle.getText().toString().trim();
            String desc = etDesc.getText().toString().trim();

            if (time.isEmpty()) {
                etTime.setError("נא לבחור שעה");
                return;
            }
            if (title.isEmpty()) {
                etTitle.setError("נא להזין כותרת לשלב");
                return;
            }

            String id = isEdit ? existing.getEventId() : selectedScheduleRef.push().getKey();
            if (id == null) return;

            ScheduleEvent ev = new ScheduleEvent(id, time, title, desc);
            selectedScheduleRef.child(id).setValue(ev)
                    .addOnSuccessListener(unused -> Toast.makeText(this, "השלב בלו\"ז נשמר", Toast.LENGTH_SHORT).show());
            dialog.dismiss();
        }));
        dialog.show();
    }

    // ---------- מחלקות עזר למתאמים ----------

    private static class PickableEntry {
        final String id;
        final Displayable item;

        PickableEntry(String id, Displayable item) {
            this.id = id;
            this.item = item;
        }
    }

    private static class CatalogPickerAdapter extends RecyclerView.Adapter<CatalogPickerAdapter.VH> {
        private final List<PickableEntry> entries;
        private final Set<String> selectedIds;
        private final Runnable onSelectionChanged;

        CatalogPickerAdapter(List<PickableEntry> entries, Set<String> selectedIds, Runnable onSelectionChanged) {
            this.entries = entries;
            this.selectedIds = selectedIds;
            this.onSelectionChanged = onSelectionChanged;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_catalog_pick, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            PickableEntry entry = entries.get(position);
            holder.tvTitle.setText(entry.item.getDisplayTitle());
            holder.tvDesc.setText(entry.item.getDisplaySubtitle());
            holder.tvTag.setText(entry.item.getDisplayTag());
            holder.cbPick.setChecked(selectedIds.contains(entry.id));

            holder.itemView.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return;
                PickableEntry clicked = entries.get(pos);
                boolean nowSelected;
                if (selectedIds.contains(clicked.id)) {
                    selectedIds.remove(clicked.id);
                    nowSelected = false;
                } else {
                    selectedIds.add(clicked.id);
                    nowSelected = true;
                }
                holder.cbPick.setChecked(nowSelected);
                onSelectionChanged.run();
            });
        }

        @Override
        public int getItemCount() {
            return entries.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            CheckBox cbPick;
            TextView tvTitle, tvDesc, tvTag;

            VH(@NonNull View itemView) {
                super(itemView);
                cbPick = itemView.findViewById(R.id.cbPickItem);
                tvTitle = itemView.findViewById(R.id.tvPickTitle);
                tvDesc = itemView.findViewById(R.id.tvPickDesc);
                tvTag = itemView.findViewById(R.id.tvPickTag);
            }
        }
    }

    private static class ManagerItemAdapter extends RecyclerView.Adapter<ManagerItemAdapter.VH> {
        interface OnItemActionListener {
            void onEdit(int position);
            void onDelete(int position);
        }

        private final List<Displayable> items;
        private final OnItemActionListener listener;
        private boolean menuMode = true;

        ManagerItemAdapter(List<Displayable> items, OnItemActionListener listener) {
            this.items = items;
            this.listener = listener;
        }

        void setMenuMode(boolean menuMode) {
            this.menuMode = menuMode;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_manager, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            Displayable item = items.get(position);
            holder.tvTitle.setText(item.getDisplayTitle());
            holder.tvDesc.setText(item.getDisplaySubtitle());
            holder.tvTag.setText(item.getDisplayTag());
            holder.btnEdit.setText(menuMode ? "עריכה לזוג" : "עריכה");
            holder.btnDelete.setText(menuMode ? "הסר" : "מחיקה");

            holder.itemView.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) listener.onEdit(pos);
            });
            holder.btnEdit.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) listener.onEdit(pos);
            });
            holder.btnDelete.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) listener.onDelete(pos);
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            TextView tvTitle, tvDesc, tvTag;
            Button btnEdit, btnDelete;

            VH(@NonNull View itemView) {
                super(itemView);
                tvTitle = itemView.findViewById(R.id.tvMgrItemTitle);
                tvDesc = itemView.findViewById(R.id.tvMgrItemDesc);
                tvTag = itemView.findViewById(R.id.tvMgrItemTag);
                btnEdit = itemView.findViewById(R.id.btnMgrEdit);
                btnDelete = itemView.findViewById(R.id.btnMgrDelete);
            }
        }
    }
}