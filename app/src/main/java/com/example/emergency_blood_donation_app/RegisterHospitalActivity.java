package com.example.emergency_blood_donation_app;

import android.app.TimePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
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

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

public class RegisterHospitalActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    private EditText etName, etEmail, etPassword, etConfirmPass, etPhone, etOpenTime, etCloseTime;
    private CountryCodePicker ccp;
    private ImageView ivTogglePassword, ivToggleConfirmPassword;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_hospital);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        etName = findViewById(R.id.et_reg_hospital_name);
        etEmail = findViewById(R.id.et_reg_hospital_email);
        etPassword = findViewById(R.id.et_reg_hospital_password);
        etConfirmPass = findViewById(R.id.et_reg_hospital_confirm_password);
        etPhone = findViewById(R.id.et_reg_hospital_phone);
        etOpenTime = findViewById(R.id.et_hospital_open_time);
        etCloseTime = findViewById(R.id.et_hospital_close_time);
        ccp = findViewById(R.id.ccp_hospital);
        ivTogglePassword = findViewById(R.id.iv_toggle_hospital_password);
        ivToggleConfirmPassword = findViewById(R.id.iv_toggle_hospital_confirm_password);
        Button btnNext = findViewById(R.id.btn_next_to_address);

        // Toggle Password Utama
        ivTogglePassword.setOnClickListener(v -> {
            if (etPassword.getInputType() == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)) {
                etPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            } else {
                etPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            }
            etPassword.setSelection(etPassword.getText().length());
        });

        // Toggle Konfirmasi Password
        ivToggleConfirmPassword.setOnClickListener(v -> {
            if (etConfirmPass.getInputType() == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)) {
                etConfirmPass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            } else {
                etConfirmPass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            }
            etConfirmPass.setSelection(etConfirmPass.getText().length());
        });

        // Indikator Password
        TextView tvReqLength = findViewById(R.id.tv_hosp_req_length);
        TextView tvReqUpper = findViewById(R.id.tv_hosp_req_upper);
        TextView tvReqLower = findViewById(R.id.tv_hosp_req_lower);
        TextView tvReqNumber = findViewById(R.id.tv_hosp_req_number);
        TextView tvReqSymbol = findViewById(R.id.tv_hosp_req_symbol);
        TextView tvConfirmStatus = findViewById(R.id.tv_hosp_confirm_status);

        int colorDefault = android.graphics.Color.parseColor("#9E9E9E");
        int colorValid = android.graphics.Color.parseColor("#388E3C");

        etPassword.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String pass = s.toString();
                tvReqLength.setTextColor(pass.length() >= 8 ? colorValid : colorDefault);
                tvReqUpper.setTextColor(pass.matches(".*[A-Z].*") ? colorValid : colorDefault);
                tvReqLower.setTextColor(pass.matches(".*[a-z].*") ? colorValid : colorDefault);
                tvReqNumber.setTextColor(pass.matches(".*[0-9].*") ? colorValid : colorDefault);
                tvReqSymbol.setTextColor(pass.matches(".*[@#$%^&+=!].*") ? colorValid : colorDefault);
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        // Indikator Konfirmasi Real-time
        etConfirmPass.addTextChangedListener(new android.text.TextWatcher() {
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
                    tvConfirmStatus.setTextColor(android.graphics.Color.parseColor("#D32F2F"));
                }
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        // Time Picker untuk Jam Buka
        etOpenTime.setOnClickListener(v -> showTimePicker(etOpenTime));
        etCloseTime.setOnClickListener(v -> showTimePicker(etCloseTime));

        // Aksi Tombol Selanjutnya
        btnNext.setOnClickListener(v -> {
            btnNext.setEnabled(false);
            btnNext.setText("Memproses...");

            String name = etName.getText().toString().trim();
            String email = etEmail.getText().toString().trim();
            String password = etPassword.getText().toString().trim();
            String confirmPass = etConfirmPass.getText().toString().trim();
            String rawPhone = etPhone.getText().toString().trim();
            String openTime = etOpenTime.getText().toString().trim();
            String closeTime = etCloseTime.getText().toString().trim();

            boolean isValid = true;
            if (name.isEmpty()) { etName.setError("Wajib diisi"); isValid = false; }
            if (email.isEmpty()) { etEmail.setError("Wajib diisi"); isValid = false; }
            else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) { etEmail.setError("Format email tidak valid"); isValid = false; }
            if (password.isEmpty()) { etPassword.setError("Wajib diisi"); isValid = false; }
            else if (!password.matches("^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=!]).{8,}$")) { etPassword.setError("Password belum memenuhi syarat"); isValid = false; }
            if (confirmPass.isEmpty()) { etConfirmPass.setError("Wajib diisi"); isValid = false; }
            else if (!password.equals(confirmPass)) { etConfirmPass.setError("Password tidak sama"); isValid = false; }
            if (rawPhone.isEmpty()) { etPhone.setError("Wajib diisi"); isValid = false; }
            if (openTime.isEmpty()) { etOpenTime.setError("Wajib diisi"); isValid = false; }
            if (closeTime.isEmpty()) { etCloseTime.setError("Wajib diisi"); isValid = false; }

            if (!isValid) {
                Toast.makeText(this, "Mohon periksa kembali form", Toast.LENGTH_SHORT).show();
                btnNext.setEnabled(true);
                btnNext.setText("Selanjutnya (Alamat)");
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
                            userMap.put("role", "HOSPITAL");
                            userMap.put("openTime", openTime);
                            userMap.put("closeTime", closeTime);
                            userMap.put("isVerified", "false");

                            dbRef.child("Users").child(userId).setValue(userMap)
                                    .addOnSuccessListener(aVoid -> {
                                        Toast.makeText(this, "Tahap 1 Berhasil", Toast.LENGTH_SHORT).show();
                                        startActivity(new Intent(RegisterHospitalActivity.this, RegisterHospitalStep2Activity.class));
                                        finish();
                                    })
                                    .addOnFailureListener(e -> {
                                        if (mAuth.getCurrentUser() != null) {
                                            mAuth.getCurrentUser().delete();
                                        }
                                        Toast.makeText(this,
                                                "Gagal menyimpan profil: " + e.getMessage(),
                                                Toast.LENGTH_LONG).show();
                                        btnNext.setEnabled(true);
                                        btnNext.setText("Selanjutnya (Alamat)");
                                    });
                        } else {
                            Exception ex = task.getException();
                            String errorMsg = ex != null ? ex.getMessage() : "Terjadi kesalahan";
                            if (errorMsg != null && errorMsg.contains("email address is already in use")) {
                                etEmail.setError("Email ini sudah terdaftar");
                            } else {
                                Toast.makeText(this, "Gagal: " + errorMsg, Toast.LENGTH_LONG).show();
                            }
                            btnNext.setEnabled(true);
                            btnNext.setText("Selanjutnya (Alamat)");
                        }
                    });
        });
    }

    private void showTimePicker(EditText editText) {
        Calendar calendar = Calendar.getInstance();
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        int minute = calendar.get(Calendar.MINUTE);

        TimePickerDialog timePickerDialog = new TimePickerDialog(this,
                (view, hourOfDay, minute1) -> {
                    String time = String.format("%02d:%02d", hourOfDay, minute1);
                    editText.setText(time);
                    editText.setError(null);
                }, hour, minute, true);
        timePickerDialog.show();
    }
}