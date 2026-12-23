package com.example.myapplication;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class WeatherService {

    private static final String TAG = "WeatherService";

    public interface WeatherCallback {
        void onSuccess(double temperatureCelsius, String description);
        void onError(String message);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public void fetchCurrentWeather(double latitude, double longitude, WeatherCallback callback) {
        executor.execute(() -> {
            HttpURLConnection connection = null;
            try {
                String urlStr = String.format(
                        Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code&timezone=auto",
                        latitude,
                        longitude
                );

                URL url = new URL(urlStr);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("User-Agent", "YammaEventApp/1.0");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);

                int responseCode = connection.getResponseCode();
                if (responseCode != HttpURLConnection.HTTP_OK) {
                    Log.e(TAG, "HTTP error code: " + responseCode);
                    postError(callback, "לא ניתן לטעון מזג אוויר כרגע");
                    return;
                }

                StringBuilder responseBuilder = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        responseBuilder.append(line);
                    }
                }

                JSONObject root = new JSONObject(responseBuilder.toString());
                JSONObject current = root.getJSONObject("current");
                double temp = current.getDouble("temperature_2m");
                int weatherCode = current.optInt("weather_code", -1);
                String description = mapWeatherCodeToHebrew(weatherCode);

                mainHandler.post(() -> callback.onSuccess(temp, description));
            } catch (Exception e) {
                Log.e(TAG, "Error fetching weather", e);
                postError(callback, "מזג אוויר אינו זמין כרגע");
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private void postError(WeatherCallback callback, String message) {
        mainHandler.post(() -> callback.onError(message));
    }

    private String mapWeatherCodeToHebrew(int code) {
        if (code == 0) return "בהיר ☀️";
        if (code >= 1 && code <= 3) return "מעונן חלקית ⛅";
        if (code == 45 || code == 48) return "ערפילי 🌫️";
        if (code >= 51 && code <= 57) return "טפטוף 🌦️";
        if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) return "גשם 🌧️";
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return "שלג ❄️";
        if (code >= 95 && code <= 99) return "סופת רעמים ⛈️";
        return "מזג אוויר עדכני";
    }

    public void shutdown() {
        executor.shutdown();
    }
}
