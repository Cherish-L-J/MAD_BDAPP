package com.example.emergency_blood_donation_app;

/**
 * DemoSessionManager — Menyimpan state dan data palsu untuk mode demo.
 * Semua data diambil dari sini saat DEMO_MODE = true.
 * Tidak ada yang diubah dari alur login/fitur asli.
 */
public class DemoSessionManager {

    private static boolean DEMO_MODE = false;

    // ===== Data Demo Pendonor =====
    public static final String DEMO_DONOR_NAME      = "Demo Pendonor";
    public static final String DEMO_DONOR_EMAIL     = "demo@donordarah.id";
    public static final String DEMO_DONOR_PHONE     = "+62812345678";
    public static final String DEMO_DONOR_BLOOD     = "O+";
    public static final String DEMO_DONOR_ROLE      = "DONOR";
    public static final String DEMO_DONOR_UID       = "DEMO-PENDONOR-UID-001";

    // ===== Data Demo Rumah Sakit =====
    public static final String DEMO_HOSPITAL_NAME   = "RS Demo Medika";
    public static final String DEMO_HOSPITAL_EMAIL  = "rs@demomedika.id";
    public static final String DEMO_HOSPITAL_PHONE  = "+62211234567";
    public static final String DEMO_HOSPITAL_ROLE   = "HOSPITAL";
    public static final String DEMO_HOSPITAL_UID    = "DEMO-HOSPITAL-UID-002";

    public static boolean isDemoMode() {
        return DEMO_MODE;
    }

    public static void enableDemoAsDonor() {
        DEMO_MODE = true;
        currentRole = DEMO_DONOR_ROLE;
        currentName = DEMO_DONOR_NAME;
        currentUid  = DEMO_DONOR_UID;
    }

    public static void enableDemoAsHospital() {
        DEMO_MODE = true;
        currentRole = DEMO_HOSPITAL_ROLE;
        currentName = DEMO_HOSPITAL_NAME;
        currentUid  = DEMO_HOSPITAL_UID;
    }

    public static void disableDemo() {
        DEMO_MODE = false;
        currentRole = null;
        currentName = null;
        currentUid  = null;
    }

    // ===== Akses Sesi Aktif =====
    private static String currentRole;
    private static String currentName;
    private static String currentUid;

    public static String getCurrentName()  { return currentName; }
    public static String getCurrentRole()  { return currentRole; }
    public static String getCurrentUid()   { return currentUid; }

    public static boolean isDonorDemo()    { return DEMO_DONOR_ROLE.equals(currentRole); }
    public static boolean isHospitalDemo() { return DEMO_HOSPITAL_ROLE.equals(currentRole); }
}
