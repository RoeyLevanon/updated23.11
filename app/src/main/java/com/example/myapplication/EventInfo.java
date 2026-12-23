package com.example.myapplication;

import com.google.firebase.database.Exclude;
import com.google.firebase.database.IgnoreExtraProperties;

/**
 * ישות המייצגת אירוע של זוג באולם "ימה" (שם הזוג, תאריך ומזהה אירוע).
 */
@IgnoreExtraProperties
public class EventInfo implements FirebaseEntity {
    private String eventId;
    private String coupleName;
    private String eventDate;

    public EventInfo() {} // חובה עבור Firebase

    public EventInfo(String eventId, String coupleName, String eventDate) {
        this.eventId = eventId;
        this.coupleName = coupleName;
        this.eventDate = eventDate;
    }

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }

    public String getCoupleName() { return coupleName; }
    public void setCoupleName(String coupleName) { this.coupleName = coupleName; }

    public String getEventDate() { return eventDate; }
    public void setEventDate(String eventDate) { this.eventDate = eventDate; }

    @Exclude
    @Override
    public String getEntityId() {
        return eventId;
    }

    @Exclude
    @Override
    public String getSummaryInfo() {
        String name = coupleName != null ? coupleName : "אירוע";
        return (eventDate != null && !eventDate.isEmpty()) ? name + " (" + eventDate + ")" : name;
    }

    @Override
    public String toString() {
        return getSummaryInfo();
    }
}
