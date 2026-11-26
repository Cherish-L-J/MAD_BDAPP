package com.example.emergency_blood_donation_app;

public class Donor {
    public String name;
    public String bloodType;
    public double lat;
    public double lng;
    public long lastDonationDate;

    public Donor() {}

    public Donor(String name, String bloodType, double lat, double lng) {
        this.name = name;
        this.bloodType = bloodType;
        this.lat = lat;
        this.lng = lng;
        this.lastDonationDate = 0;
    }
}