package com.example.myapplication;

public abstract class Menu implements FirebaseEntity, Displayable {
    protected String id;
    protected String name;
    protected String description;

    public Menu() {} // חובה עבור Firebase

    public Menu(String id, String name, String description) {
        this.id = id;
        this.name = name;
        this.description = description;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    // פולימורפיזם: כל תת-מחלקה מחזירה מידע ייחודי משלה
    public abstract String getCategoryDetails();

    @Override
    public String getEntityId() {
        return id != null ? id : name;
    }

    @Override
    public String getSummaryInfo() {
        return name + " (" + getCategoryDetails() + ")";
    }

    @Override
    public String getDisplayTitle() {
        return name;
    }

    @Override
    public String getDisplaySubtitle() {
        return description;
    }

    @Override
    public String getDisplayTag() {
        return getCategoryDetails();
    }
}
