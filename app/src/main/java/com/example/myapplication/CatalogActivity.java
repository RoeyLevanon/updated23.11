package com.example.myapplication;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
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
import java.util.List;

/**
 * מסך לניהול מאגר המנות והעמדות הקבוע של אולם "ימה" (Catalog).
 * שינוי או מחיקה כאן לא פוגעים בתפריטים שכבר נשמרו לזוגות קיימים.
 */
public class CatalogActivity extends AppCompatActivity {

    public static final String EXTRA_INITIAL_TAB = "initial_tab";
    public static final int TAB_RECEPTION = 0;
    public static final int TAB_CHEF = 1;
    public static final int TAB_MAIN = 2;

    private static final int COLOR_TAB_ACTIVE = Color.parseColor("#1B5E20");
    private static final int COLOR_TAB_INACTIVE = Color.parseColor("#78909C");

    private Button btnTabReception, btnTabChef, btnTabMain;
    private TextView tvCatalogCategory, tvCatalogEmpty;
    private RecyclerView rvCatalogItems;
    private Button btnAddCatalogItem, btnBackCatalog;

    private DatabaseReference catalogReceptionRef, catalogChefRef, catalogMainRef;
    private ValueEventListener receptionListener, chefListener, mainListener;

    private final List<ReceptionStation> receptionList = new ArrayList<>();
    private final List<ChefDish> chefList = new ArrayList<>();
    private final List<MainDish> mainDishList = new ArrayList<>();
    private final List<Displayable> displayedItems = new ArrayList<>();
    private CatalogAdapter adapter;

    private int currentTab = TAB_MAIN;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_catalog);

        btnTabReception = findViewById(R.id.btnCatTabReception);
        btnTabChef = findViewById(R.id.btnCatTabChef);
        btnTabMain = findViewById(R.id.btnCatTabMain);
        tvCatalogCategory = findViewById(R.id.tvCatalogCategory);
        tvCatalogEmpty = findViewById(R.id.tvCatalogEmpty);
        rvCatalogItems = findViewById(R.id.rvCatalogItems);
        btnAddCatalogItem = findViewById(R.id.btnAddCatalogItem);
        btnBackCatalog = findViewById(R.id.btnBackCatalog);

        int initialTab = getIntent().getIntExtra(EXTRA_INITIAL_TAB, TAB_MAIN);
        if (initialTab >= TAB_RECEPTION && initialTab <= TAB_MAIN) {
            currentTab = initialTab;
        }

        DatabaseReference rootRef = FirebaseDatabase.getInstance().getReference();
        EventRepository.seedCatalogIfNeeded(rootRef);

        DatabaseReference catalogRef = rootRef.child(EventRepository.NODE_CATALOG);
        catalogReceptionRef = catalogRef.child(EventRepository.NODE_RECEPTION);
        catalogChefRef = catalogRef.child(EventRepository.NODE_CHEF);
        catalogMainRef = catalogRef.child(EventRepository.NODE_MAIN);

        rvCatalogItems.setLayoutManager(new LinearLayoutManager(this));
        adapter = new CatalogAdapter(displayedItems, new CatalogAdapter.OnActionListener() {
            @Override
            public void onEdit(int position) {
                openEditDialog(position);
            }

            @Override
            public void onDelete(int position) {
                confirmDelete(position);
            }
        });
        rvCatalogItems.setAdapter(adapter);

        btnTabReception.setOnClickListener(v -> selectTab(TAB_RECEPTION));
        btnTabChef.setOnClickListener(v -> selectTab(TAB_CHEF));
        btnTabMain.setOnClickListener(v -> selectTab(TAB_MAIN));

        btnAddCatalogItem.setOnClickListener(v -> openAddDialog());
        btnBackCatalog.setOnClickListener(v -> finish());

        updateTabVisuals();
        updateHeader();
        attachListeners();
    }

    private void attachListeners() {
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
                if (currentTab == TAB_RECEPTION) refreshList();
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
                if (currentTab == TAB_CHEF) refreshList();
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
                if (currentTab == TAB_MAIN) refreshList();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        catalogReceptionRef.addValueEventListener(receptionListener);
        catalogChefRef.addValueEventListener(chefListener);
        catalogMainRef.addValueEventListener(mainListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (catalogReceptionRef != null && receptionListener != null) {
            catalogReceptionRef.removeEventListener(receptionListener);
        }
        if (catalogChefRef != null && chefListener != null) {
            catalogChefRef.removeEventListener(chefListener);
        }
        if (catalogMainRef != null && mainListener != null) {
            catalogMainRef.removeEventListener(mainListener);
        }
    }

    private void selectTab(int tab) {
        currentTab = tab;
        updateTabVisuals();
        updateHeader();
        refreshList();
    }

    private void updateTabVisuals() {
        styleTab(btnTabReception, currentTab == TAB_RECEPTION);
        styleTab(btnTabChef, currentTab == TAB_CHEF);
        styleTab(btnTabMain, currentTab == TAB_MAIN);
    }

    private void styleTab(Button btn, boolean active) {
        btn.setBackgroundTintList(ColorStateList.valueOf(active ? COLOR_TAB_ACTIVE : COLOR_TAB_INACTIVE));
        btn.setTextColor(Color.WHITE);
    }

    private void updateHeader() {
        if (currentTab == TAB_RECEPTION) {
            tvCatalogCategory.setText("מאגר עמדות קבלת פנים (" + receptionList.size() + ")");
            btnAddCatalogItem.setText("+ הוסף עמדה למאגר");
        } else if (currentTab == TAB_CHEF) {
            tvCatalogCategory.setText("מאגר מנות שף (" + chefList.size() + ")");
            btnAddCatalogItem.setText("+ הוסף מנת שף למאגר");
        } else {
            tvCatalogCategory.setText("מאגר מנות עיקריות (" + mainDishList.size() + ")");
            btnAddCatalogItem.setText("+ הוסף מנה עיקרית למאגר");
        }
    }

    private void refreshList() {
        displayedItems.clear();
        if (currentTab == TAB_RECEPTION) {
            displayedItems.addAll(receptionList);
        } else if (currentTab == TAB_CHEF) {
            displayedItems.addAll(chefList);
        } else {
            displayedItems.addAll(mainDishList);
        }
        updateHeader();
        tvCatalogEmpty.setVisibility(displayedItems.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void openAddDialog() {
        if (currentTab == TAB_RECEPTION) {
            showReceptionDialog(null);
        } else if (currentTab == TAB_CHEF) {
            showChefDialog(null);
        } else {
            showMainDishDialog(null);
        }
    }

    private void openEditDialog(int position) {
        if (position < 0) return;
        if (currentTab == TAB_RECEPTION && position < receptionList.size()) {
            showReceptionDialog(receptionList.get(position));
        } else if (currentTab == TAB_CHEF && position < chefList.size()) {
            showChefDialog(chefList.get(position));
        } else if (currentTab == TAB_MAIN && position < mainDishList.size()) {
            showMainDishDialog(mainDishList.get(position));
        }
    }

    private void confirmDelete(int position) {
        if (position < 0) return;
        String title;
        DatabaseReference targetRef;

        if (currentTab == TAB_RECEPTION && position < receptionList.size()) {
            ReceptionStation st = receptionList.get(position);
            title = st.getName();
            targetRef = catalogReceptionRef.child(st.getId());
        } else if (currentTab == TAB_CHEF && position < chefList.size()) {
            ChefDish dish = chefList.get(position);
            title = dish.getName();
            targetRef = catalogChefRef.child(dish.getId());
        } else if (currentTab == TAB_MAIN && position < mainDishList.size()) {
            MainDish dish = mainDishList.get(position);
            title = dish.getName();
            targetRef = catalogMainRef.child(dish.getId());
        } else {
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("מחיקה ממאגר האולם")
                .setMessage("למחוק את \"" + title + "\" מהמאגר? (אירועים שכבר שמרו את המנה לא ייפגעו)")
                .setPositiveButton("מחק", (d, w) -> targetRef.removeValue()
                        .addOnSuccessListener(u -> Toast.makeText(this, "נמחק מהמאגר", Toast.LENGTH_SHORT).show()))
                .setNegativeButton("ביטול", null)
                .show();
    }

    private void showReceptionDialog(ReceptionStation existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_dish, null);
        EditText etName = view.findViewById(R.id.etDishName);
        EditText etDesc = view.findViewById(R.id.etDishDesc);
        LinearLayout llRec = view.findViewById(R.id.llReceptionFields);
        EditText etStationNum = view.findViewById(R.id.etStationNumber);
        EditText etLocation = view.findViewById(R.id.etLocationArea);
        llRec.setVisibility(View.VISIBLE);

        boolean isEdit = existing != null;
        if (isEdit) {
            etName.setText(existing.getName());
            etDesc.setText(existing.getDescription());
            etStationNum.setText(String.valueOf(existing.getStationNumber()));
            etLocation.setText(existing.getLocationArea());
        } else {
            etStationNum.setText(String.valueOf(receptionList.size() + 1));
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(isEdit ? "עריכת עמדה במאגר" : "הוספת עמדה למאגר")
                .setView(view)
                .setPositiveButton("שמור", null)
                .setNegativeButton("ביטול", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String desc = etDesc.getText().toString().trim();
            String numStr = etStationNum.getText().toString().trim();
            String location = etLocation.getText().toString().trim();

            if (name.isEmpty()) {
                etName.setError("נא להזין שם עמדה");
                return;
            }
            int num = receptionList.size() + 1;
            if (!numStr.isEmpty()) {
                try {
                    num = Integer.parseInt(numStr);
                } catch (NumberFormatException e) {
                    etStationNum.setError("נא להזין מספר תקין");
                    return;
                }
            }
            if (location.isEmpty()) {
                location = "מתחם קבלת הפנים";
            }

            String id = isEdit ? existing.getId() : catalogReceptionRef.push().getKey();
            if (id == null) return;

            ReceptionStation station = new ReceptionStation(id, name, desc, num, location);
            catalogReceptionRef.child(id).setValue(station)
                    .addOnSuccessListener(u -> Toast.makeText(this, "נשמר במאגר האולם", Toast.LENGTH_SHORT).show());
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void showChefDialog(ChefDish existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_dish, null);
        EditText etName = view.findViewById(R.id.etDishName);
        EditText etDesc = view.findViewById(R.id.etDishDesc);
        CheckBox cbShared = view.findViewById(R.id.cbSharedOnTable);
        cbShared.setVisibility(View.VISIBLE);

        boolean isEdit = existing != null;
        if (isEdit) {
            etName.setText(existing.getName());
            etDesc.setText(existing.getDescription());
            cbShared.setChecked(existing.isSharedOnTable());
        } else {
            cbShared.setChecked(true);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(isEdit ? "עריכת מנת שף במאגר" : "הוספת מנת שף למאגר")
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

            String id = isEdit ? existing.getId() : catalogChefRef.push().getKey();
            if (id == null) return;

            ChefDish dish = new ChefDish(id, name, desc, cbShared.isChecked());
            catalogChefRef.child(id).setValue(dish)
                    .addOnSuccessListener(u -> Toast.makeText(this, "נשמר במאגר האולם", Toast.LENGTH_SHORT).show());
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void showMainDishDialog(MainDish existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_dish, null);
        EditText etName = view.findViewById(R.id.etDishName);
        EditText etDesc = view.findViewById(R.id.etDishDesc);
        LinearLayout llMain = view.findViewById(R.id.llMainFields);
        EditText etSideDish = view.findViewById(R.id.etSideDish);
        CheckBox cbVeg = view.findViewById(R.id.cbVegetarian);
        llMain.setVisibility(View.VISIBLE);

        boolean isEdit = existing != null;
        if (isEdit) {
            etName.setText(existing.getName());
            etDesc.setText(existing.getDescription());
            etSideDish.setText(existing.getSideDish());
            cbVeg.setChecked(existing.isVegetarian());
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(isEdit ? "עריכת מנה עיקרית במאגר" : "הוספת מנה עיקרית למאגר")
                .setView(view)
                .setPositiveButton("שמור", null)
                .setNegativeButton("ביטול", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String desc = etDesc.getText().toString().trim();
            String side = etSideDish.getText().toString().trim();
            if (name.isEmpty()) {
                etName.setError("נא להזין שם מנה");
                return;
            }
            if (side.isEmpty()) {
                side = "לפי בחירת השף";
            }

            String id = isEdit ? existing.getId() : catalogMainRef.push().getKey();
            if (id == null) return;

            MainDish dish = new MainDish(id, name, desc, cbVeg.isChecked(), side);
            catalogMainRef.child(id).setValue(dish)
                    .addOnSuccessListener(u -> Toast.makeText(this, "נשמר במאגר האולם", Toast.LENGTH_SHORT).show());
            dialog.dismiss();
        }));
        dialog.show();
    }

    private static class CatalogAdapter extends RecyclerView.Adapter<CatalogAdapter.VH> {
        interface OnActionListener {
            void onEdit(int position);
            void onDelete(int position);
        }

        private final List<Displayable> items;
        private final OnActionListener listener;

        CatalogAdapter(List<Displayable> items, OnActionListener listener) {
            this.items = items;
            this.listener = listener;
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