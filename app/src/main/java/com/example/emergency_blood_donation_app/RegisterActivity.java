package com.example.emergency_blood_donation_app;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Patterns;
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
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.hbb20.CountryCodePicker;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class RegisterActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;
    private String role;

    private EditText etName, etEmail, etPhone, etPassword, etConfirmPass, etHeight, etWeight, etBirthDate;
    private AutoCompleteTextView etBirthPlace;
    private Spinner spinnerBlood;
    private CountryCodePicker ccp;
    private ImageView ivTogglePassword, ivToggleConfirmPassword;
    private Button btnRegister;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        role = getIntent().getStringExtra("ROLE");
        if (role == null || role.isEmpty()) role = "DONOR";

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
        ivToggleConfirmPassword = findViewById(R.id.iv_toggle_confirm_password);
        btnRegister = findViewById(R.id.btn_do_register);

        TextView tvReqLength = findViewById(R.id.tv_req_length);
        TextView tvReqUpper = findViewById(R.id.tv_req_upper);
        TextView tvReqLower = findViewById(R.id.tv_req_lower);
        TextView tvReqNumber = findViewById(R.id.tv_req_number);
        TextView tvReqSymbol = findViewById(R.id.tv_req_symbol);
        TextView tvConfirmStatus = findViewById(R.id.tv_confirm_status);

        String[] bloodOptions = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
        ArrayAdapter<String> bloodAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, bloodOptions);
        bloodAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerBlood.setAdapter(bloodAdapter);

        // DatePicker dengan Validasi Umur 17 Tahun
        etBirthDate.setOnClickListener(v -> {
            Calendar maxDate = Calendar.getInstance();
            maxDate.add(Calendar.YEAR, -17);

            DatePickerDialog datePickerDialog = new DatePickerDialog(this,
                    (view, selectedYear, selectedMonth, selectedDay) -> {
                        Calendar selectedDate = Calendar.getInstance();
                        selectedDate.set(selectedYear, selectedMonth, selectedDay);

                        if (selectedDate.after(maxDate)) {
                            etBirthDate.setError("Umur minimal 17 tahun");
                            Toast.makeText(this, "Maaf, Anda belum cukup umur (Min. 17 tahun)", Toast.LENGTH_LONG).show();
                            etBirthDate.setText("");
                        } else {
                            String date = String.format(Locale.getDefault(), "%02d/%02d/%d", selectedDay, selectedMonth + 1, selectedYear);
                            etBirthDate.setText(date);
                            etBirthDate.setError(null);
                        }
                    }, maxDate.get(Calendar.YEAR), maxDate.get(Calendar.MONTH), maxDate.get(Calendar.DAY_OF_MONTH));

            datePickerDialog.getDatePicker().setMaxDate(maxDate.getTimeInMillis());
            datePickerDialog.show();
        });

        ivTogglePassword.setOnClickListener(v -> togglePasswordVisibility(etPassword));
        ivToggleConfirmPassword.setOnClickListener(v -> togglePasswordVisibility(etConfirmPass));

        int colorDefault = Color.parseColor("#9E9E9E");
        int colorValid = Color.parseColor("#388E3C");
        int colorError = Color.parseColor("#D32F2F");

        etPassword.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String pass = s.toString();
                tvReqLength.setTextColor(pass.length() >= 8 ? colorValid : colorDefault);
                tvReqUpper.setTextColor(pass.matches(".*[A-Z].*") ? colorValid : colorDefault);
                tvReqLower.setTextColor(pass.matches(".*[a-z].*") ? colorValid : colorDefault);
                tvReqNumber.setTextColor(pass.matches(".*[0-9].*") ? colorValid : colorDefault);
                tvReqSymbol.setTextColor(pass.matches(".*[@#$%^&+=!].*") ? colorValid : colorDefault);

                String confirm = etConfirmPass.getText().toString();
                if (!confirm.isEmpty()) {
                    if (confirm.equals(pass)) {
                        tvConfirmStatus.setText("Password sesuai");
                        tvConfirmStatus.setTextColor(colorValid);
                    } else {
                        tvConfirmStatus.setText("Password tidak sama");
                        tvConfirmStatus.setTextColor(colorError);
                    }
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        etConfirmPass.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String confirm = s.toString();
                String pass = etPassword.getText().toString();
                if (confirm.isEmpty()) {
                    tvConfirmStatus.setText("");
                } else if (confirm.equals(pass)) {
                    tvConfirmStatus.setText("Password sesuai");
                    tvConfirmStatus.setTextColor(colorValid);
                } else {
                    tvConfirmStatus.setText("Password tidak sama");
                    tvConfirmStatus.setTextColor(colorError);
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        // AutoComplete Tempat Lahir: Daftar Provinsi Indonesia (muncul sejak 1 karakter)
        String[] provinces = {
                "Aceh", "Sumatera Utara", "Sumatera Barat", "Riau", "Kepulauan Riau",
                "Jambi", "Sumatera Selatan", "Kepulauan Bangka Belitung", "Bengkulu", "Lampung",
                "DKI Jakarta", "Jawa Barat", "Banten", "Jawa Tengah", "DI Yogyakarta", "Jawa Timur",
                "Bali", "Nusa Tenggara Barat", "Nusa Tenggara Timur",
                "Kalimantan Barat", "Kalimantan Tengah", "Kalimantan Selatan", "Kalimantan Timur", "Kalimantan Utara",
                "Sulawesi Utara", "Gorontalo", "Sulawesi Tengah", "Sulawesi Barat", "Sulawesi Selatan", "Sulawesi Tenggara",
                "Maluku", "Maluku Utara", "Papua", "Papua Barat", "Papua Selatan", "Papua Tengah", "Papua Pegunungan", "Papua Barat Daya"
        };
        ArrayAdapter<String> provinceAdapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, provinces);
        etBirthPlace.setThreshold(1);
        etBirthPlace.setAdapter(provinceAdapter);
        etBirthPlace.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) etBirthPlace.showDropDown();
        });

        btnRegister.setOnClickListener(v -> {
            btnRegister.setEnabled(false);
            btnRegister.setText("Memproses...");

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
            String rawPhone = etPhone.getText().toString().trim().replaceAll("^0+", "");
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
            else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { etEmail.setError("Format email tidak valid"); isValid = false; }

            if (rawPhone.isEmpty()) { etPhone.setError("Wajib diisi"); isValid = false; }
            else if (rawPhone.length() < 8) { etPhone.setError("Nomor HP minimal 8 digit"); isValid = false; }

            String passwordPattern = "^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=!]).{8,}$";
            if (password.isEmpty()) { etPassword.setError("Wajib diisi"); isValid = false; }
            else if (!password.matches(passwordPattern)) { etPassword.setError("Password belum memenuhi syarat"); isValid = false; }

            if (confirmPass.isEmpty()) { etConfirmPass.setError("Wajib diisi"); isValid = false; }
            else if (!password.equals(confirmPass)) { etConfirmPass.setError("Password tidak sama"); isValid = false; }

            if (height.isEmpty()) { etHeight.setError("Wajib diisi"); isValid = false; }
            else {
                int h = Integer.parseInt(height);
                if (h < 100 || h > 250) { etHeight.setError("Tinggi tidak valid"); isValid = false; }
            }

            if (weight.isEmpty()) { etWeight.setError("Wajib diisi"); isValid = false; }
            else {
                int w = Integer.parseInt(weight);
                if (w < 45) { etWeight.setError("Berat badan minimal 45 kg untuk donor"); isValid = false; }
            }

            if (birthPlace.isEmpty()) { etBirthPlace.setError("Wajib diisi"); isValid = false; }
            if (birthDate.isEmpty()) { etBirthDate.setError("Wajib diisi"); isValid = false; }

            if (!isValid) {
                Toast.makeText(this, "Mohon periksa kembali kolom yang bertanda merah", Toast.LENGTH_SHORT).show();
                resetButton();
                return;
            }

            String phone = ccp.getSelectedCountryCodeWithPlus() + rawPhone;

            // Jika user baru menekan tombol Back dari Step 2/3 dan akun sudah terbuat dengan email yang sama,
            // langsung perbarui profil Tahap 1 dan lanjut ke Step 2 tanpa error "email already in use".
            FirebaseUser existingUser = mAuth.getCurrentUser();
            if (existingUser != null && existingUser.getEmail() != null
                    && existingUser.getEmail().equalsIgnoreCase(email)) {
                saveStep1AndProceed(existingUser.getUid(), name, email, phone, blood, height, weight, birthPlace, birthDate);
                return;
            }

            dbRef.child("Users").orderByChild("phone").equalTo(phone)
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                            if (snapshot.exists()) {
                                etPhone.setError("Nomor HP ini sudah terdaftar");
                                Toast.makeText(RegisterActivity.this, "Nomor HP sudah digunakan akun lain", Toast.LENGTH_SHORT).show();
                                resetButton();
                                return;
                            }

                            mAuth.createUserWithEmailAndPassword(email, password)
                                    .addOnCompleteListener(RegisterActivity.this, task -> {
                                        if (task.isSuccessful() && mAuth.getCurrentUser() != null) {
                                            saveStep1AndProceed(mAuth.getCurrentUser().getUid(),
                                                    name, email, phone, blood, height, weight, birthPlace, birthDate);
                                        } else {
                                            String errorMsg = task.getException() != null ? task.getException().getMessage() : "";
                                            if (errorMsg != null && errorMsg.contains("email address is already in use")) {
                                                etEmail.setError("Email ini sudah digunakan");
                                            } else {
                                                Toast.makeText(RegisterActivity.this, "Gagal: " + errorMsg, Toast.LENGTH_LONG).show();
                                            }
                                            resetButton();
                                        }
                                    });
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {
                            Toast.makeText(RegisterActivity.this, "Gagal memverifikasi nomor HP", Toast.LENGTH_SHORT).show();
                            resetButton();
                        }
                    });
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        resetButton();
    }

    private void saveStep1AndProceed(String userId, String name, String email, String phone,
                                     String blood, String height, String weight,
                                     String birthPlace, String birthDate) {
        Map<String, Object> userMap = new HashMap<>();
        userMap.put("name", name);
        userMap.put("email", email);
        userMap.put("phone", phone);
        userMap.put("role", "DONOR");
        userMap.put("bloodType", blood);
        userMap.put("height", height);
        userMap.put("weight", weight);
        userMap.put("birthPlace", birthPlace);
        userMap.put("birthDate", birthDate);
        userMap.put("isVerified", "false");
        userMap.put("totalDonation", 0);
        userMap.put("lastDonationDate", "-");
        userMap.put("addressCity", "Kota belum diatur");

        dbRef.child("Users").child(userId).updateChildren(userMap)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(RegisterActivity.this, "Registrasi Tahap 1 Berhasil", Toast.LENGTH_SHORT).show();
                    startActivity(new Intent(RegisterActivity.this, RegisterStep2Activity.class));
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(RegisterActivity.this, "Gagal menyimpan profil: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    resetButton();
                });
    }

    private void togglePasswordVisibility(EditText targetField) {
        int hiddenType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        int visibleType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
        if (targetField.getInputType() == hiddenType) {
            targetField.setInputType(visibleType);
        } else {
            targetField.setInputType(hiddenType);
        }
        targetField.setSelection(targetField.getText().length());
    }

    private void resetButton() {
        if (btnRegister != null) {
            btnRegister.setEnabled(true);
            btnRegister.setText("Selanjutnya");
        }
    }
}