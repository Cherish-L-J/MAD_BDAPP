package com.example.emergency_blood_donation_app;

public class DonorApplicant {
    public String donorId;         // UID Firebase pendonor
    public String name;
    public String bloodType;
    public boolean isVerified;
    public int    totalDonations;
    public float  distanceKm;
    public long   applyTime;       // epoch ms (dari Firebase)
    public String lastDonation;
    public String height;
    public String weight;
    public String status;          // PENDING | APPROVED | REJECTED
}
