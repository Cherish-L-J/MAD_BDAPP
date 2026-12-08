package com.example.emergency_blood_donation_app;

import android.content.Context;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;

public class AddressHelper {

    public static void setup(
            Context context,
            AutoCompleteTextView autoProvince,
            AutoCompleteTextView autoCity,
            AutoCompleteTextView autoDistrict,
            AutoCompleteTextView autoVillage
    ) {
        autoProvince.setThreshold(1);
        autoCity.setThreshold(1);
        autoDistrict.setThreshold(1);
        autoVillage.setThreshold(1);

        String[] provinces = {
                "DKI Jakarta", "Jawa Barat", "Jawa Tengah", "Jawa Timur",
                "Banten", "Bali", "Sumatera Utara", "Sulawesi Selatan",
                "Sumatera Selatan", "Kalimantan Timur", "Provinsi Lainnya"
        };
        autoProvince.setAdapter(new ArrayAdapter<>(
                context, android.R.layout.simple_dropdown_item_1line, provinces));

        autoProvince.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) autoProvince.showDropDown();
        });
        autoCity.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && autoCity.getAdapter() != null) autoCity.showDropDown();
        });
        autoDistrict.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && autoDistrict.getAdapter() != null) autoDistrict.showDropDown();
        });
        autoVillage.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && autoVillage.getAdapter() != null) autoVillage.showDropDown();
        });

        autoProvince.setOnItemClickListener((parent, view, position, id) -> {
            String selected = autoProvince.getText().toString();
            String[] cities;
            switch (selected) {
                case "DKI Jakarta":
                    cities = new String[]{"Jakarta Pusat", "Jakarta Utara", "Jakarta Barat",
                            "Jakarta Selatan", "Jakarta Timur"};
                    break;
                case "Jawa Barat":
                    cities = new String[]{"Bandung", "Bekasi", "Kabupaten Bekasi", "Bogor", "Depok", "Cimahi"};
                    break;
                case "Jawa Tengah":
                    cities = new String[]{"Semarang", "Solo", "Yogyakarta", "Magelang"};
                    break;
                case "Jawa Timur":
                    cities = new String[]{"Surabaya", "Malang", "Sidoarjo", "Gresik"};
                    break;
                case "Banten":
                    cities = new String[]{"Tangerang", "Tangerang Selatan", "Serang", "Cilegon"};
                    break;
                default:
                    cities = new String[]{"Kota Lainnya"};
            }
            autoCity.setAdapter(new ArrayAdapter<>(
                    context, android.R.layout.simple_dropdown_item_1line, cities));
            autoCity.setText(""); autoDistrict.setText(""); autoVillage.setText("");
        });

        autoCity.setOnItemClickListener((parent, view, position, id) -> {
            String selected = autoCity.getText().toString();
            String[] districts;
            switch (selected) {
                case "Jakarta Utara":
                    districts = new String[]{"Penjaringan", "Kelapa Gading", "Tanjung Priok", "Koja"};
                    break;
                case "Jakarta Pusat":
                    districts = new String[]{"Gambir", "Menteng", "Senen", "Tanah Abang"};
                    break;
                case "Jakarta Selatan":
                    districts = new String[]{"Kebayoran Baru", "Pasar Minggu", "Mampang", "Cilandak"};
                    break;
                case "Bekasi":
                    districts = new String[]{"Bekasi Barat", "Bekasi Timur", "Bekasi Utara", "Bekasi Selatan"};
                    break;
                case "Kabupaten Bekasi":
                    districts = new String[]{"Cikarang Utara", "Cikarang Selatan", "Cikarang Barat", "Tambun Selatan"};
                    break;
                case "Bandung":
                    districts = new String[]{"Coblong", "Cicendo", "Bojongloa", "Sumur Bandung"};
                    break;
                default:
                    districts = new String[]{"Kecamatan Lainnya"};
            }
            autoDistrict.setAdapter(new ArrayAdapter<>(
                    context, android.R.layout.simple_dropdown_item_1line, districts));
            autoDistrict.setText(""); autoVillage.setText("");
        });

        autoDistrict.setOnItemClickListener((parent, view, position, id) -> {
            String selected = autoDistrict.getText().toString();
            String[] villages;
            switch (selected) {
                case "Penjaringan":
                    villages = new String[]{"Kapuk Muara", "Pejagalan", "Pluit", "Penjaringan"};
                    break;
                case "Kelapa Gading":
                    villages = new String[]{"Kelapa Gading Barat", "Kelapa Gading Timur", "Pegangsaan Dua"};
                    break;
                case "Bekasi Barat":
                    villages = new String[]{"Bintara", "Kranji", "Kota Baru"};
                    break;
                case "Cikarang Utara":
                    villages = new String[]{"Mekarmukti", "Simpangan", "Pasirgombong", "Harjamekar"};
                    break;
                default:
                    villages = new String[]{"Kelurahan Lainnya"};
            }
            autoVillage.setAdapter(new ArrayAdapter<>(
                    context, android.R.layout.simple_dropdown_item_1line, villages));
            autoVillage.setText("");
        });
    }
}