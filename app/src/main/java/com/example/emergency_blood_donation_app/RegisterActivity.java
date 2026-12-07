package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.hbb20.CountryCodePicker;

import java.util.HashMap;
import java.util.Map;

public class RegisterActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;
    private String role;

    private EditText etName, etEmail, etPhone, etPassword, etConfirmPass, etHeight, etWeight, etBirthDate;
    private AutoCompleteTextView etBirthPlace;
    private Spinner spinnerBlood;
    private CountryCodePicker ccp;
    private ImageView ivTogglePassword;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        role = getIntent().getStringExtra("ROLE");
        if (role == null || role.trim().isEmpty()) {
            role = "DONOR";
        }
        TextView tvTitle = findViewById(R.id.tv_register_title);

        // Inisialisasi
        etName = findViewById(R.id.et_reg_name);
        etEmail = findViewById(R.id.et_reg_email);
        etPhone = findViewById(R.id.et_reg_phone);
        etPassword = findViewById(R.id.et_reg_password);
        etConfirmPass = findViewById(R.id.et_reg_confirm_password);
        etHeight = findViewById(R.id.et_reg_height);
        etWeight = findViewById(R.id.et_reg_weight);
        etBirthPlace = findViewById(R.id.et_reg_birth_place);
        etBirthDate = findViewById(R.id.et_reg_birth_date);
        spinnerBlood = findViewById(R.id.spinner_reg_blood);
        ccp = findViewById(R.id.ccp);
        ivTogglePassword = findViewById(R.id.iv_toggle_password);
        Button btnRegister = findViewById(R.id.btn_do_register);

        // Spinner Darah
        String[] bloodOptions = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
        ArrayAdapter<String> bloodAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, bloodOptions);
        bloodAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerBlood.setAdapter(bloodAdapter);

        // DatePicker dengan Validasi Umur 17 Tahun
        etBirthDate.setOnClickListener(v -> {
            java.util.Calendar calendar = java.util.Calendar.getInstance();
            int year = calendar.get(java.util.Calendar.YEAR);
            int month = calendar.get(java.util.Calendar.MONTH);
            int day = calendar.get(java.util.Calendar.DAY_OF_MONTH);

            java.util.Calendar maxDate = java.util.Calendar.getInstance();
            maxDate.add(java.util.Calendar.YEAR, -17);

            android.app.DatePickerDialog datePickerDialog = new android.app.DatePickerDialog(this,
                    (view, selectedYear, selectedMonth, selectedDay) -> {
                        java.util.Calendar selectedDate = java.util.Calendar.getInstance();
                        selectedDate.set(selectedYear, selectedMonth, selectedDay);

                        if (selectedDate.after(maxDate)) {
                            etBirthDate.setError("Umur minimal 17 tahun");
                            Toast.makeText(this, "Maaf, Anda belum cukup umur (Min. 17 tahun)", Toast.LENGTH_LONG).show();
                            etBirthDate.setText("");
                        } else {
                            String date = String.format("%02d/%02d/%d", selectedDay, selectedMonth + 1, selectedYear);
                            etBirthDate.setText(date);
                            etBirthDate.setError(null);
                        }
                    }, maxDate.get(java.util.Calendar.YEAR), maxDate.get(java.util.Calendar.MONTH), maxDate.get(java.util.Calendar.DAY_OF_MONTH));

            datePickerDialog.getDatePicker().setMaxDate(maxDate.getTimeInMillis());
            datePickerDialog.show();
        });

        // Toggle Password
        ivTogglePassword.setOnClickListener(v -> {
            if (etPassword.getInputType() == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)) {
                etPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            } else {
                etPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            }
            etPassword.setSelection(etPassword.getText().length());
        });

        // Setup AutoComplete Tempat Lahir
        String[] provinces = {"DKI Jakarta", "Jawa Barat", "Jawa Tengah", "Jawa Timur", "Banten", "Bali", "Sumatera Utara", "Sulawesi Selatan"};
        ArrayAdapter<String> provinceAdapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, provinces);
        etBirthPlace.setAdapter(provinceAdapter);

        // Aksi Tombol Daftar
        btnRegister.setOnClickListener(v -> {
            btnRegister.setEnabled(false);
            btnRegister.setText("Memproses...");

            // Reset error
            etName.setError(null);
            etEmail.setError(null);
            etPhone.setError(null);
            etPassword.setError(null);
            etConfirmPass.setError(null);
            etHeight.setError(null);
            etWeight.setError(null);
            etBirthPlace.setError(null);
            etBirthDate.setError(null);

            String name = etName.getText().toString().trim();
            String email = etEmail.getText().toString().trim();
            String rawPhone = etPhone.getText().toString().trim();
            String password = etPassword.getText().toString().trim();
            String confirmPass = etConfirmPass.getText().toString().trim();
            String blood = spinnerBlood.getSelectedItem().toString();
            String height = etHeight.getText().toString().trim();
            String weight = etWeight.getText().toString().trim();
            String birthPlace = etBirthPlace.getText().toString().trim();
            String birthDate = etBirthDate.getText().toString().trim();

            boolean isValid = true;
            if (name.isEmpty()) { etName.setError("Wajib diisi"); isValid = false; }
            if (email.isEmpty()) { etEmail.setError("Wajib diisi"); isValid = false; }
            else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) { etEmail.setError("Format email tidak valid"); isValid = false; }
            if (rawPhone.isEmpty()) { etPhone.setError("Wajib diisi"); isValid = false; }

            String passwordPattern = "^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=!]).{8,}$";
            if (password.isEmpty()) { etPassword.setError("Wajib diisi"); isValid = false; }
            else if (!password.matches(passwordPattern)) { etPassword.setError("Password belum memenuhi syarat"); isValid = false; }

            if (confirmPass.isEmpty()) { etConfirmPass.setError("Wajib diisi"); isValid = false; }
            else if (!password.equals(confirmPass)) { etConfirmPass.setError("Password tidak sama"); isValid = false; }

            if (height.isEmpty()) { etHeight.setError("Wajib diisi"); isValid = false; }
            if (weight.isEmpty()) { etWeight.setError("Wajib diisi"); isValid = false; }
            if (birthPlace.isEmpty()) { etBirthPlace.setError("Wajib diisi"); isValid = false; }
            if (birthDate.isEmpty()) { etBirthDate.setError("Wajib diisi"); isValid = false; }

            if (!isValid) {
                Toast.makeText(this, "Mohon periksa kembali kolom yang berwarna merah", Toast.LENGTH_SHORT).show();
                btnRegister.setEnabled(true);
                btnRegister.setText("Selanjutnya (Data Identitas)");
                return;
            }

            String phone = ccp.getSelectedCountryCodeWithPlus() + rawPhone;

            mAuth.createUserWithEmailAndPassword(email, password)
                    .addOnCompleteListener(this, task -> {
                        if (task.isSuccessful()) {
                            String userId = mAuth.getCurrentUser().getUid();
                            Map<String, Object> userMap = new HashMap<>();
                            userMap.put("name", name);
                            userMap.put("email", email);
                            userMap.put("phone", phone);
                            userMap.put("role", role);

                            if ("DONOR".equals(role)) {
                                userMap.put("bloodType", blood);
                                userMap.put("height", height);
                                userMap.put("weight", weight);
                                userMap.put("birthPlace", birthPlace);
                                userMap.put("birthDate", birthDate);

                                // DATA DEFAULT UNTUK BERANDA
                                userMap.put("isVerified", "false");
                                userMap.put("totalDonation", 0);
                                userMap.put("lastDonationDate", "-");
                                userMap.put("addressCity", "Kota belum diatur");
                            }

                            dbRef.child("Users").child(userId).setValue(userMap)
                                    .addOnSuccessListener(aVoid -> {
                                        Toast.makeText(this, "Registrasi Tahap 1 Berhasil", Toast.LENGTH_SHORT).show();
                                        startActivity(new Intent(RegisterActivity.this, RegisterStep2Activity.class));
                                        finish();
                                    })
                                    .addOnFailureListener(e -> {
                                        // Akun Auth sudah terbuat tapi profil gagal disimpan
                                        // Hapus akun Auth agar user bisa daftar ulang
                                        if (mAuth.getCurrentUser() != null) {
                                            mAuth.getCurrentUser().delete();
                                        }
                                        Toast.makeText(this,
                                                "Gagal menyimpan profil. Silakan coba lagi.",
                                                Toast.LENGTH_LONG).show();
                                        btnRegister.setEnabled(true);
                                        btnRegister.setText("Selanjutnya (Data Identitas)");
                                    });
                        } else {
                            Exception ex = task.getException();
                            String errorMsg = ex != null ? ex.getMessage() : "Terjadi kesalahan";
                            if (errorMsg != null && errorMsg.contains("email address is already in use")) {
                                etEmail.setError("Email ini sudah terdaftar");
                            } else {
                                Toast.makeText(this, "Gagal: " + errorMsg, Toast.LENGTH_LONG).show();
                            }
                            btnRegister.setEnabled(true);
                            btnRegister.setText("Selanjutnya (Data Identitas)");
                        }
                    });
        });
    }
}