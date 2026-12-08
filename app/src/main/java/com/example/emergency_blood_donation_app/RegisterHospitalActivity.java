package com.example.emergency_blood_donation_app;

import android.app.TimePickerDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Patterns;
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
import java.util.Locale;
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

        ivTogglePassword.setOnClickListener(v -> togglePasswordVisibility(etPassword));
        ivToggleConfirmPassword.setOnClickListener(v -> togglePasswordVisibility(etConfirmPass));

        TextView tvReqLength = findViewById(R.id.tv_hosp_req_length);
        TextView tvReqUpper = findViewById(R.id.tv_hosp_req_upper);
        TextView tvReqLower = findViewById(R.id.tv_hosp_req_lower);
        TextView tvReqNumber = findViewById(R.id.tv_hosp_req_number);
        TextView tvReqSymbol = findViewById(R.id.tv_hosp_req_symbol);
        TextView tvConfirmStatus = findViewById(R.id.tv_hosp_confirm_status);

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

        etOpenTime.setOnClickListener(v -> showTimePicker(etOpenTime));
        etCloseTime.setOnClickListener(v -> showTimePicker(etCloseTime));

        btnNext.setOnClickListener(v -> {
            btnNext.setEnabled(false);
            btnNext.setText("Memproses...");

            etName.setError(null);
            etEmail.setError(null);
            etPassword.setError(null);
            etConfirmPass.setError(null);
            etPhone.setError(null);
            etOpenTime.setError(null);
            etCloseTime.setError(null);

            String name = etName.getText().toString().trim();
            String email = etEmail.getText().toString().trim();
            String password = etPassword.getText().toString().trim();
            String confirmPass = etConfirmPass.getText().toString().trim();
            String rawPhone = etPhone.getText().toString().trim().replaceAll("^0+", "");
            String openTime = etOpenTime.getText().toString().trim();
            String closeTime = etCloseTime.getText().toString().trim();

            boolean isValid = true;
            if (name.isEmpty()) { etName.setError("Wajib diisi"); isValid = false; }
            if (email.isEmpty()) { etEmail.setError("Wajib diisi"); isValid = false; }
            else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { etEmail.setError("Format email tidak valid"); isValid = false; }
            if (password.isEmpty()) { etPassword.setError("Wajib diisi"); isValid = false; }
            else if (!password.matches("^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=!]).{8,}$")) { etPassword.setError("Password belum memenuhi syarat"); isValid = false; }
            if (confirmPass.isEmpty()) { etConfirmPass.setError("Wajib diisi"); isValid = false; }
            else if (!password.equals(confirmPass)) { etConfirmPass.setError("Password tidak sama"); isValid = false; }
            if (rawPhone.isEmpty()) { etPhone.setError("Wajib diisi"); isValid = false; }
            else if (rawPhone.length() < 7) { etPhone.setError("Nomor telepon minimal 7 digit"); isValid = false; }
            if (openTime.isEmpty()) { etOpenTime.setError("Wajib diisi"); isValid = false; }
            if (closeTime.isEmpty()) { etCloseTime.setError("Wajib diisi"); isValid = false; }

            if (!isValid) {
                Toast.makeText(this, "Mohon periksa kembali form", Toast.LENGTH_SHORT).show();
                resetButton(btnNext);
                return;
            }

            String phone = ccp.getSelectedCountryCodeWithPlus() + rawPhone;

            dbRef.child("Users").orderByChild("phone").equalTo(phone)
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                            if (snapshot.exists()) {
                                etPhone.setError("Nomor telepon ini sudah terdaftar");
                                Toast.makeText(RegisterHospitalActivity.this, "Nomor telepon sudah digunakan", Toast.LENGTH_SHORT).show();
                                resetButton(btnNext);
                                return;
                            }

                            mAuth.createUserWithEmailAndPassword(email, password)
                                    .addOnCompleteListener(RegisterHospitalActivity.this, task -> {
                                        if (task.isSuccessful() && mAuth.getCurrentUser() != null) {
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
                                                        Toast.makeText(RegisterHospitalActivity.this, "Tahap 1 Berhasil", Toast.LENGTH_SHORT).show();
                                                        startActivity(new Intent(RegisterHospitalActivity.this, RegisterHospitalStep2Activity.class));
                                                    })
                                                    .addOnFailureListener(e -> {
                                                        Toast.makeText(RegisterHospitalActivity.this, "Gagal menyimpan: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                                        resetButton(btnNext);
                                                    });
                                        } else {
                                            String errorMsg = task.getException() != null ? task.getException().getMessage() : "";
                                            if (errorMsg != null && errorMsg.contains("email address is already in use")) {
                                                etEmail.setError("Email ini sudah terdaftar");
                                            } else {
                                                Toast.makeText(RegisterHospitalActivity.this, "Gagal: " + errorMsg, Toast.LENGTH_LONG).show();
                                            }
                                            resetButton(btnNext);
                                        }
                                    });
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {
                            Toast.makeText(RegisterHospitalActivity.this, "Gagal memverifikasi nomor telepon", Toast.LENGTH_SHORT).show();
                            resetButton(btnNext);
                        }
                    });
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

    private void resetButton(Button btn) {
        btn.setEnabled(true);
        btn.setText("Selanjutnya");
    }

    private void showTimePicker(EditText editText) {
        Calendar calendar = Calendar.getInstance();
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        int minute = calendar.get(Calendar.MINUTE);

        TimePickerDialog timePickerDialog = new TimePickerDialog(this,
                (view, hourOfDay, minute1) -> {
                    String time = String.format(Locale.getDefault(), "%02d:%02d", hourOfDay, minute1);
                    editText.setText(time);
                    editText.setError(null);
                }, hour, minute, true);
        timePickerDialog.show();
    }
}