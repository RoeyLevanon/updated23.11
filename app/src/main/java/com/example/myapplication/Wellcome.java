package com.example.myapplication;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.nfc.NfcAdapter;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class Wellcome extends AppCompatActivity {

    public static final String PREFS_NAME = "YammaEventPrefs";
    public static final String KEY_GUEST_NAME = "guest_name";
    public static final String KEY_GUEST_PHONE = "guest_phone";
    public static final String KEY_TABLE_NUMBER = "table_number";

    // קבועי מיקום האולם בחיפה (אפשר לעדכן לקואורדינטות המדויקות של המבנה ממפה)
    private static final String HALL_WEATHER_LABEL = "ימה - בית אירועים על הים, חיפה";
    private static final double HALL_LAT = 32.7940;
    private static final double HALL_LON = 34.9896;

    private EditText etFullName, etPhone;
    private TextView tvNfcStatus, tvWeather;
    private Button btnContinue, btnManagerLogin;
    private NfcAdapter nfcAdapter;
    private DatabaseReference dbRef;
    private SharedPreferences sharedPreferences;
    private WeatherService weatherService;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.wellcome);

        etFullName = findViewById(R.id.etFullName);
        etPhone = findViewById(R.id.etPhone);
        tvNfcStatus = findViewById(R.id.tvNfcStatus);
        tvWeather = findViewById(R.id.tvWeather);
        btnContinue = findViewById(R.id.btnContinue);
        btnManagerLogin = findViewById(R.id.btnManagerLogin);

        weatherService = new WeatherService();
        loadHallWeather();

        dbRef = FirebaseDatabase.getInstance().getReference();
        sharedPreferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        // אתחול חד-פעמי של אירוע לדוגמה ב-Firebase רק אם אין עדיין אירועים
        EventRepository.seedDefaultEventIfNeeded(dbRef);

        // טעינת פרטים שמורים מ-SharedPreferences אם המשתמש כבר נרשם בעבר
        String savedName = sharedPreferences.getString(KEY_GUEST_NAME, "");
        String savedPhone = sharedPreferences.getString(KEY_GUEST_PHONE, "");
        if (!savedName.isEmpty()) {
            etFullName.setText(savedName);
        }
        if (!savedPhone.isEmpty()) {
            etPhone.setText(savedPhone);
        }

        // בקשת הרשאת התראות לאנדרואיד 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, 100);
            }
        }

        // בדיקת רכיב NFC במכשיר
        nfcAdapter = NfcAdapter.getDefaultAdapter(this);
        if (nfcAdapter == null) {
            tvNfcStatus.setText("רכיב NFC אינו נתמך במכשיר זה - ניתן להירשם ידנית");
        } else if (!nfcAdapter.isEnabled()) {
            tvNfcStatus.setText("יש להפעיל NFC בהגדרות או להזין פרטים ידנית");
        } else {
            tvNfcStatus.setText("קרב את הטלפון לתג ה-NFC בכניסה או הזן פרטים:");
        }

        // בדיקה אם המסך נפתח מסריקת תג NFC
        if (NfcAdapter.ACTION_NDEF_DISCOVERED.equals(getIntent().getAction())) {
            tvNfcStatus.setText("תג NFC נסרק בהצלחה! הזן שם וטלפון להמשך");
        }

        // הדגמת פולימורפיזם ושמירת צוות האירוע (Worker היורש מ-Person) ב-Firebase
        initEventStaff();

        btnContinue.setOnClickListener(v -> registerGuestAndProceed());
        btnManagerLogin.setOnClickListener(v -> EventRepository.showManagerPinDialog(this));

        // תזמון התראת דירוג לשעה 00:00
        scheduleMidnightRatingNotification();
    }

    private void initEventStaff() {
        List<Person> staffList = new ArrayList<>();
        staffList.add(new Worker("דני כהן", "0500000000", "מנהל אירוע", 1));
        staffList.add(new Worker("רוני לוי", "0501111111", "שף ראשי", 2));

        for (Person person : staffList) {
            dbRef.child("Workers").child(person.getEntityId()).setValue(person);
        }
    }

    private void registerGuestAndProceed() {
        String fullName = etFullName.getText().toString().trim();
        String phone = etPhone.getText().toString().trim();

        if (fullName.isEmpty() || phone.isEmpty()) {
            Toast.makeText(this, "נא למלא שם מלא ומספר טלפון", Toast.LENGTH_SHORT).show();
            return;
        }

        // אופציונלי: הסר את הערות הבלוק הבא כשאתה רוצה לאכוף שמות בעברית בלבד (בדיקה נוחה בטלפון אמיתי).
        /*
        if (!isValidHebrewName(fullName)) {
            etFullName.setError("נא להזין שם בעברית בלבד");
            etFullName.requestFocus();
            Toast.makeText(this, "שם האורח חייב להיות בעברית בלבד", Toast.LENGTH_SHORT).show();
            return;
        }
        */

        // שמירה על מספר השולחן הקיים אם האורח כבר נרשם, אחרת הקצאת שולחן 1-15
        int savedTable = sharedPreferences.getInt(KEY_TABLE_NUMBER, -1);
        String savedPhone = sharedPreferences.getString(KEY_GUEST_PHONE, "");
        int tableNumber = (savedTable > 0 && phone.equals(savedPhone))
                ? savedTable
                : (int) (Math.random() * 15) + 1;

        Guest guest = new Guest(fullName, phone, tableNumber, true);

        // שמירה מקומית ב-SharedPreferences
        sharedPreferences.edit()
                .putString(KEY_GUEST_NAME, guest.getFullName())
                .putString(KEY_GUEST_PHONE, guest.getPhone())
                .putInt(KEY_TABLE_NUMBER, guest.getTableNumber())
                .apply();

        // שמירה ב-Firebase Realtime Database ומעבר למסך הראשי
        dbRef.child("Guests").child(guest.getEntityId()).setValue(guest)
                .addOnSuccessListener(unused -> {
                    Intent intent = new Intent(Wellcome.this, MainActivity.class);
                    intent.putExtra("GUEST_NAME", guest.getFullName());
                    intent.putExtra("GUEST_PHONE", guest.getPhone());
                    intent.putExtra("TABLE_NUMBER", guest.getTableNumber());
                    startActivity(intent);
                    finish();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "שגיאה בשמירה: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
    }

    @SuppressWarnings("unused")
    private boolean isValidHebrewName(String name) {
        return name.matches("^[א-ת][א-ת\\s'׳\\-]*[א-ת]$");
    }

    private void scheduleMidnightRatingNotification() {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);

        // אם חצות כבר עבר היום, תזמן לחצות הבא
        if (calendar.getTimeInMillis() <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_MONTH, 1);
        }

        Intent intent = new Intent(this, RatingReceiver.class);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null) {
            alarmManager.set(AlarmManager.RTC_WAKEUP, calendar.getTimeInMillis(), pendingIntent);
        }
    }

    private void loadHallWeather() {
        weatherService.fetchCurrentWeather(HALL_LAT, HALL_LON, new WeatherService.WeatherCallback() {
            @Override
            public void onSuccess(double temperatureCelsius, String description) {
                if (!isFinishing() && !isDestroyed()) {
                    String formattedTemp = String.format(Locale.US, "%.1f°C", temperatureCelsius);
                    tvWeather.setText("מזג האוויר ב" + HALL_WEATHER_LABEL + ": " + formattedTemp + " | " + description);
                }
            }

            @Override
            public void onError(String message) {
                if (!isFinishing() && !isDestroyed()) {
                    tvWeather.setText(message);
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (weatherService != null) {
            weatherService.shutdown();
        }
    }

    // מחלקה פנימית סטטית לקבלת ההתראה בשעה 00:00
    public static class RatingReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            String channelId = "wedding_rating_channel";
            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager != null) {
                NotificationChannel channel = new NotificationChannel(
                        channelId, "דירוג אירוע", NotificationManager.IMPORTANCE_HIGH);
                manager.createNotificationChannel(channel);
            }

            Intent openAppIntent = new Intent(context, MainActivity.class);
            openAppIntent.putExtra("OPEN_RATING_DIALOG", true);
            openAppIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent contentIntent = PendingIntent.getActivity(
                    context, 1, openAppIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(android.R.drawable.btn_star_big_on)
                    .setContentTitle("תודה שהשתתפתם בשמחתנו!")
                    .setContentText("לחץ כאן לדירוג האוכל, המיקום והשירות (5 כוכבים)")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setContentIntent(contentIntent)
                    .setAutoCancel(true);

            if (manager != null) {
                manager.notify(2026, builder.build());
            }
        }
    }
}
