package com.example.myapplication;

import android.content.Intent;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * מרכז את שמות הענפים ב-Firebase, אתחול חד-פעמי של מאגר המנות ואירוע לדוגמה,
 * מיון לו"ז ועמדות, וכניסת מנהל.
 */
public final class EventRepository {

    public static final String NODE_ACTIVE_EVENT = "ActiveEventId";
    public static final String NODE_EVENTS = "Events";
    public static final String NODE_CATALOG = "Catalog";
    public static final String NODE_MENU = "menu";
    public static final String NODE_RECEPTION = "reception";
    public static final String NODE_CHEF = "chef";
    public static final String NODE_MAIN = "main";
    public static final String NODE_SCHEDULE = "schedule";

    public static final String DEFAULT_EVENT_ID = "event_default";

    // קוד דמו בלבד לפרויקט לימודי. לאפליקציה אמיתית יש להחליף ב-Firebase Authentication ובחוקי אבטחה בשרת.
    public static final String MANAGER_PIN = "1234";

    private EventRepository() {}

    /**
     * יוצר אירוע ראשוני לדוגמה רק אם הענף Events ריק לגמרי ב-Firebase,
     * ודואג במקביל שגם מאגר המנות (Catalog) יאותחל פעם אחת אם הוא ריק.
     */
    public static void seedDefaultEventIfNeeded(DatabaseReference rootRef) {
        seedCatalogIfNeeded(rootRef);

        rootRef.child(NODE_EVENTS).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || !snapshot.hasChildren()) {
                    DatabaseReference eventRef = rootRef.child(NODE_EVENTS).child(DEFAULT_EVENT_ID);

                    Map<String, Object> meta = new HashMap<>();
                    meta.put("eventId", DEFAULT_EVENT_ID);
                    meta.put("coupleName", "נועה ואיתי");
                    meta.put("eventDate", "15/06/2026");
                    eventRef.updateChildren(meta);

                    DatabaseReference recRef = eventRef.child(NODE_MENU).child(NODE_RECEPTION);
                    for (ReceptionStation st : getDefaultReceptionStations()) {
                        recRef.child(st.getId()).setValue(st);
                    }

                    DatabaseReference chefRef = eventRef.child(NODE_MENU).child(NODE_CHEF);
                    for (ChefDish dish : getDefaultChefDishes()) {
                        chefRef.child(dish.getId()).setValue(dish);
                    }

                    DatabaseReference mainRef = eventRef.child(NODE_MENU).child(NODE_MAIN);
                    for (MainDish dish : getDefaultMainDishes()) {
                        mainRef.child(dish.getId()).setValue(dish);
                    }

                    DatabaseReference schedRef = eventRef.child(NODE_SCHEDULE);
                    for (ScheduleEvent ev : getDefaultScheduleEvents()) {
                        schedRef.child(ev.getEventId()).setValue(ev);
                    }

                    rootRef.child(NODE_ACTIVE_EVENT).setValue(DEFAULT_EVENT_ID);
                } else {
                    ensureActiveEventExists(rootRef, snapshot);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                // שמירה על יציבות גם כשאין חיבור רשת
            }
        });
    }

    /**
     * מאתחל את מאגר המנות והעמדות הקבוע של האולם (Catalog) רק אם הענף ריק לגמרי.
     * כך עריכות או מחיקות של מנהל המקום לא נדרסות לעולם.
     */
    public static void seedCatalogIfNeeded(DatabaseReference rootRef) {
        rootRef.child(NODE_CATALOG).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || !snapshot.hasChildren()) {
                    DatabaseReference catalogRef = rootRef.child(NODE_CATALOG);

                    DatabaseReference recRef = catalogRef.child(NODE_RECEPTION);
                    for (ReceptionStation st : getDefaultCatalogReceptionStations()) {
                        recRef.child(st.getId()).setValue(st);
                    }

                    DatabaseReference chefRef = catalogRef.child(NODE_CHEF);
                    for (ChefDish dish : getDefaultCatalogChefDishes()) {
                        chefRef.child(dish.getId()).setValue(dish);
                    }

                    DatabaseReference mainRef = catalogRef.child(NODE_MAIN);
                    for (MainDish dish : getDefaultCatalogMainDishes()) {
                        mainRef.child(dish.getId()).setValue(dish);
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                // שמירה על יציבות גם כשאין חיבור רשת
            }
        });
    }

    private static void ensureActiveEventExists(DatabaseReference rootRef, DataSnapshot eventsSnapshot) {
        String firstKey = null;
        for (DataSnapshot child : eventsSnapshot.getChildren()) {
            firstKey = child.getKey();
            break;
        }
        if (firstKey == null) {
            return;
        }
        final String fallbackId = firstKey;
        rootRef.child(NODE_ACTIVE_EVENT).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot activeSnap) {
                String current = activeSnap.getValue(String.class);
                if (current == null || current.trim().isEmpty() || !eventsSnapshot.hasChild(current)) {
                    rootRef.child(NODE_ACTIVE_EVENT).setValue(fallbackId);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    public static List<ReceptionStation> getDefaultCatalogReceptionStations() {
        List<ReceptionStation> list = new ArrayList<>();
        list.add(new ReceptionStation("cat_r1", "עמדת אסאדו מעושן",
                "נתחי אסאדו בבישול איטי על גחלי עץ אלון לצד ירקות מדורה", 1, "מרפסת הים הצפונית"));
        list.add(new ReceptionStation("cat_r2", "סושי בר פרונטלי",
                "מבחר רולים טריים, ניגירי וסשימי מדגי ים טריים המוכנים במקום", 2, "רחבת קבלת הפנים"));
        list.add(new ReceptionStation("cat_r3", "טאבון אבן פתוח",
                "פוקאצ'ות חמות מהטאבון עם שמן זית כתית, בלסמי מצומצם ומטבלי הבית", 3, "הכניסה לגן"));
        list.add(new ReceptionStation("cat_r4", "שווארמה גלילית מהשיפוד",
                "נתחי הודו ועגל מתובלים בלאפה דקה עם טחינה, עמבה וסלטים טריים", 4, "חצר הגן המערבית"));
        list.add(new ReceptionStation("cat_r5", "בר שוק ים תיכוני",
                "חומוס חם, פלאפל פריך, חציל בלאדי שרוף ומזטים עונתיים", 5, "מרכז הגן"));
        list.add(new ReceptionStation("cat_r6", "עמדת סביצ'ה וטרטר דגים",
                "דגי ים טריים קצוצים על קרח עם הדרים, צ'ילי ועשבי תיבול", 6, "מרפסת השקיעה"));
        list.add(new ReceptionStation("cat_r7", "בר ירקות גריל ופסטו",
                "אספרגוס, ארטישוק, בטטה ופלפלים קלויים עם טפנד זיתים ובלסמי", 7, "שביל הדקלים"));
        list.add(new ReceptionStation("cat_r8", "עמדת דים סאם ואגרול",
                "כופתאות מאודות בסלסילות במבוק במילוי עוף, בקר או ירקות לצד רטבי הבית", 8, "אזור הבר"));
        return list;
    }

    public static List<ChefDish> getDefaultCatalogChefDishes() {
        List<ChefDish> list = new ArrayList<>();
        list.add(new ChefDish("cat_c1", "סביצ'ה מוסר ים",
                "קוביות מוסר ים טרי, כוסברה, צ'ילי אדום, בצל סגול, קרם אבוקדו וליים", true));
        list.add(new ChefDish("cat_c2", "קרפצ'יו פילה בקר",
                "פרוסות פילה דקות עם איולי כמהין, עלי רוקט, צנוברים קלויים ובלסמי מיושן", true));
        list.add(new ChefDish("cat_c3", "ריזוטו פטריות יער",
                "אורז ארבוריו מבושל בציר פורצ'יני עשיר, ערמונים קלויים ושמן זית", false));
        list.add(new ChefDish("cat_c4", "טרטר טונה אדומה",
                "קוביות טונה אדומה טרייה על קריספי אורז עם יוזו, שומשום שחור ועירית", false));
        list.add(new ChefDish("cat_c5", "טרטר חציל שרוף וטחינה",
                "חציל בלאדי על האש עם טחינה גולמית, סילאן, שקדים קלויים ורימונים", true));
        list.add(new ChefDish("cat_c6", "סלט אנדיב ואגסים בויניגרט הדרים",
                "עלי אנדיב פריכים, פלחי אגס צלוי, אגוזי מלך מסוכרים ורוטב הדרים", true));
        list.add(new ChefDish("cat_c7", "פטה כבד עוף וריבת בצל",
                "מוגש על בריוש קלוי עם קונפיטורת בצל סגול ויין מתוק", false));
        list.add(new ChefDish("cat_c8", "טטאקי סלמון צרוב",
                "פרוסות סלמון צרובות קלות בקראסט שומשום עם רוטב פונזו ומיקרו עלים", false));
        return list;
    }

    public static List<MainDish> getDefaultCatalogMainDishes() {
        List<MainDish> list = new ArrayList<>();
        list.add(new MainDish("cat_m1", "אנטריקוט מיושן על הגריל",
                "נתח אנטריקוט עסיסי בצלייה מדויקת עם ציר בקר ויין אדום", false, "תפוחי אדמה מדורה"));
        list.add(new MainDish("cat_m2", "פילה לברק ים תיכוני",
                "פילה לברק צרוב על הפלנצ'ה ברוטב לימון כבוש, שום קונפי ועשבי תיבול", false, "ירקות שורש צלויים"));
        list.add(new MainDish("cat_m3", "סטייק כרובית וטחינה גולמית",
                "כרובית שלמה צלויה בתנור אבן עם סילאן טבעי, שקדים קלויים ורימונים", true, "אורז בר ועשבי תיבול"));
        list.add(new MainDish("cat_m4", "מדליוני פילה בקר",
                "פילה בקר מיושן ברוטב פטריות כמהין וציר יין מצומצם", false, "פירה שורשים חלק"));
        list.add(new MainDish("cat_m5", "צלעות טלה על הגריל",
                "צלעות טלה עסיסיות בתיבול רוזמרין ושום צלוי", false, "פריקי ועגבניות שרי צלויות"));
        list.add(new MainDish("cat_m6", "פילה סלמון בזיגוג מיסו והדרים",
                "סלמון אפוי בתנור עם זיגוג הדרים מתקתק-מלוח", false, "שעועית ירוקה מוקפצת ובוטנים"));
        list.add(new MainDish("cat_m7", "פרגית צלויה במרינדת עשבים",
                "נתח פרגית עסיסי בגריל פחמים עם סומק ולימון", false, "אורז שקדים וצימוקים"));
        list.add(new MainDish("cat_m8", "אסאדו על העצם בבישול ארוך",
                "נתח אסאדו נימוח המבושל 8 שעות ברוטב יין, תמרים וירקות שורש", false, "קוסקוס פנינים ודלעת צלויה"));
        list.add(new MainDish("cat_m9", "ניוקי בטטה וערמונים בעשבי תיבול",
                "ניוקי ביתי מוקפץ בשמן זית, מרווה, תרד, עגבניות מיובשות וערמונים קלויים", true, "סלט ירוק מרענן"));
        return list;
    }

    public static List<ReceptionStation> getDefaultReceptionStations() {
        List<ReceptionStation> all = getDefaultCatalogReceptionStations();
        return new ArrayList<>(all.subList(0, 3));
    }

    public static List<ChefDish> getDefaultChefDishes() {
        List<ChefDish> all = getDefaultCatalogChefDishes();
        return new ArrayList<>(all.subList(0, 3));
    }

    public static List<MainDish> getDefaultMainDishes() {
        List<MainDish> all = getDefaultCatalogMainDishes();
        return new ArrayList<>(all.subList(0, 3));
    }

    public static List<ScheduleEvent> getDefaultScheduleEvents() {
        List<ScheduleEvent> list = new ArrayList<>();
        list.add(new ScheduleEvent("s1", "19:30", "קבלת פנים ועמדות שף", "מוזיקה חיה ודרינק ראשון בגן"));
        list.add(new ScheduleEvent("s2", "20:30", "חופה וקידושין", "התכנסות ברחבת החופה המרכזית"));
        list.add(new ScheduleEvent("s3", "21:15", "מנות שף ועיקריות", "הגשה לשולחנות וברכות"));
        list.add(new ScheduleEvent("s4", "22:30", "מסיבת ריקודים וקינוחים", "פתיחת רחבת הריקודים ובר מתוקים"));
        list.add(new ScheduleEvent("s5", "00:00", "סיום האירוע ומשוב", "קבלת התראה לדירוג החוויה"));
        return list;
    }

    public static void sortScheduleEvents(List<ScheduleEvent> list) {
        Collections.sort(list, Comparator.comparingInt(ev -> toEventSortMinutes(ev.getTime())));
    }

    private static int toEventSortMinutes(String time) {
        if (time == null) {
            return Integer.MAX_VALUE;
        }
        String[] parts = time.trim().split(":");
        if (parts.length != 2) {
            return Integer.MAX_VALUE;
        }
        try {
            int hour = Integer.parseInt(parts[0]);
            int minute = Integer.parseInt(parts[1]);
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
                return Integer.MAX_VALUE;
            }
            int total = hour * 60 + minute;
            if (hour < 10) {
                total += 24 * 60;
            }
            return total;
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    public static void sortReceptionStations(List<ReceptionStation> list) {
        Collections.sort(list, (a, b) -> {
            int numCompare = Integer.compare(a.getStationNumber(), b.getStationNumber());
            if (numCompare != 0) {
                return numCompare;
            }
            String na = a.getName() != null ? a.getName() : "";
            String nb = b.getName() != null ? b.getName() : "";
            return na.compareTo(nb);
        });
    }

    public static void showManagerPinDialog(AppCompatActivity activity) {
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * activity.getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText etPin = new EditText(activity);
        etPin.setHint("הזן קוד מנהל");
        etPin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        container.addView(etPin);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("כניסת מנהל המקום")
                .setMessage("הזן את קוד המנהל לניהול תפריטים, לו\"ז וזוגות")
                .setView(container)
                .setPositiveButton("כניסה", null)
                .setNegativeButton("ביטול", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String entered = etPin.getText().toString().trim();
            if (MANAGER_PIN.equals(entered)) {
                dialog.dismiss();
                activity.startActivity(new Intent(activity, ManagerActivity.class));
            } else {
                etPin.setError("קוד מנהל שגוי");
                Toast.makeText(activity, "קוד מנהל שגוי", Toast.LENGTH_SHORT).show();
            }
        }));

        dialog.show();
    }
}