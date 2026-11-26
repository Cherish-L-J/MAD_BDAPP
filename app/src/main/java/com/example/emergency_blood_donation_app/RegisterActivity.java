package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.ArrayAdapter;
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

    private EditText etName, etEmail, etPhone, etPassword, etConfirmPass, etHeight, etWeight, etBirthPlace, etBirthDate;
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
        TextView tvTitle = findViewById(R.id.tv_register_title);
        if ("HOSPITAL".equals(role)) {
            tvTitle.setText("Daftar Rumah Sakit / PMI");
        } else {
            tvTitle.setText("Daftar Pendonor Darah");
        }

        // Inisialisasi komponen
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

        // Setup Spinner
        String[] bloodOptions = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
        ArrayAdapter<String> bloodAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, bloodOptions);
        bloodAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerBlood.setAdapter(bloodAdapter);

        // DatePicker
        etBirthDate.setOnClickListener(v -> {
            java.util.Calendar calendar = java.util.Calendar.getInstance();
            int year = calendar.get(java.util.Calendar.YEAR);
            int month = calendar.get(java.util.Calendar.MONTH);
            int day = calendar.get(java.util.Calendar.DAY_OF_MONTH);

            android.app.DatePickerDialog datePickerDialog = new android.app.DatePickerDialog(this,
                    (view, selectedYear, selectedMonth, selectedDay) -> {
                        String date = String.format("%02d/%02d/%d", selectedDay, selectedMonth + 1, selectedYear);
                        etBirthDate.setText(date);
                    }, year, month, day);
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

        // Logika Tombol Daftar
        btnRegister.setOnClickListener(v -> {
            etName.setError(null);
            etEmail.setError(null);
            etPhone.setError(null);
            etPassword.setError(null);
            etConfirmPass.setError(null);
            etBirthPlace.setError(null);
            etBirthDate.setError(null);

            String name = etName.getText().toString().trim();
            String email = etEmail.getText().toString().trim();
            String password = etPassword.getText().toString().trim();
            String confirmPass = etConfirmPass.getText().toString().trim();
            String blood = spinnerBlood.getSelectedItem().toString();
            String height = etHeight.getText().toString().trim();
            String weight = etWeight.getText().toString().trim();
            String birthPlace = etBirthPlace.getText().toString().trim();
            String birthDate = etBirthDate.getText().toString().trim();

            // --- PERBAIKAN DI SINI ---
            String rawPhone = etPhone.getText().toString().trim();
            String phone;

            // Hanya panggil CountryCodePicker JIKA kolomnya tidak kosong
            if (!rawPhone.isEmpty()) {
                phone = ccp.getFullNumberWithPlus() + rawPhone;
            } else {
                phone = "";
            }
            // --------------------------

            // Validasi Form
            boolean isValid = true;
            if (name.isEmpty()) { etName.setError("Nama wajib diisi"); isValid = false; }
            if (email.isEmpty()) { etEmail.setError("Email wajib diisi"); isValid = false; }
            else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) { etEmail.setError("Format email tidak valid"); isValid = false; }

            // Validasi No HP menggunakan rawPhone
            if (rawPhone.isEmpty()) { etPhone.setError("No HP wajib diisi"); isValid = false; }

            String passwordPattern = "^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=!]).{8,}$";
            if (password.isEmpty()) { etPassword.setError("Password wajib diisi"); isValid = false; }
            else if (!password.matches(passwordPattern)) { etPassword.setError("Password belum memenuhi syarat"); isValid = false; }

            if (confirmPass.isEmpty()) { etConfirmPass.setError("Konfirmasi wajib diisi"); isValid = false; }
            else if (!password.equals(confirmPass)) { etConfirmPass.setError("Password tidak sama"); isValid = false; }

            if (birthPlace.isEmpty()) { etBirthPlace.setError("Tempat lahir wajib diisi"); isValid = false; }
            if (birthDate.isEmpty()) { etBirthDate.setError("Tanggal lahir wajib diisi"); isValid = false; }

            // Jika ada isian yang salah, STOP di sini (layar tidak akan pindah)
            if (!isValid) {
                Toast.makeText(this, "Mohon periksa kembali kolom yang berwarna merah", Toast.LENGTH_SHORT).show();
                return;
            }

            // ... (Kode Firebase di bawahnya biarkan sama) ...
            // Jika form valid, daftar ke Firebase Auth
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
                            }

                            dbRef.child("Users").child(userId).setValue(userMap)
                                    .addOnSuccessListener(aVoid -> {
                                        Toast.makeText(this, "Registrasi Tahap 1 Berhasil", Toast.LENGTH_SHORT).show();
                                        startActivity(new Intent(RegisterActivity.this, RegisterStep2Activity.class));
                                    });
                        } else {
                            // Error jika email sudah dipakai
                            String errorMsg = task.getException().getMessage();
                            if (errorMsg != null && errorMsg.contains("email address is already in use")) {
                                etEmail.setError("Email ini sudah terdaftar. Gunakan email lain.");
                            } else {
                                Toast.makeText(this, "Gagal: " + errorMsg, Toast.LENGTH_LONG).show();
                            }
                        }
                    });
        });
    }
}