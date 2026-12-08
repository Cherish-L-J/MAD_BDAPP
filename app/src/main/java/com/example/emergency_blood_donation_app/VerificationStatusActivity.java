package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class VerificationStatusActivity extends AppCompatActivity {

    private static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";

    private static final int REQ_CAMERA_KTP     = 801;
    private static final int REQ_GALLERY_KTP    = 802;
    private static final int REQ_CAMERA_SELFIE  = 803;
    private static final int REQ_GALLERY_SELFIE = 804;
    private static final int REQ_CAMERA_LICENSE = 805;
    private static final int REQ_GALLERY_LICENSE= 806;
    private static final int PERM_CAMERA        = 900;

    private static final String STATE_CAMERA_URI = "state_verif_camera_uri";
    private static final String STATE_TARGET     = "state_verif_target";

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    private MaterialCardView cardVerifBanner;
    private TextView tvVerifBadge, tvVerifTitle, tvVerifDescription;
    private TextView tvReasonHeader, tvReasonDetail;

    private LinearLayout layoutDonorForm, layoutHospitalForm;
    private ImageView ivKtpPreview, ivSelfiePreview, ivLicensePreview;
    private EditText etLicenseNumber;
    private Button btnSubmit;

    private String userRole = "DONOR";
    private boolean hasExistingKtp = false;
    private boolean hasExistingSelfie = false;
    private boolean hasExistingLicense = false;

    private Bitmap newKtpBitmap = null;
    private Bitmap newSelfieBitmap = null;
    private Bitmap newLicenseBitmap = null;

    private Uri cameraImageUri = null;
    private String pendingCameraTarget = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_verification_status);

        if (savedInstanceState != null) {
            cameraImageUri = savedInstanceState.getParcelable(STATE_CAMERA_URI);
            pendingCameraTarget = savedInstanceState.getString(STATE_TARGET, "");
        }

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance(DB_URL).getReference();

        ImageButton btnBack = findViewById(R.id.btn_back_verification);
        btnBack.setOnClickListener(v -> finish());

        cardVerifBanner    = findViewById(R.id.card_verif_banner);
        tvVerifBadge       = findViewById(R.id.tv_verif_badge);
        tvVerifTitle       = findViewById(R.id.tv_verif_title);
        tvVerifDescription = findViewById(R.id.tv_verif_description);
        tvReasonHeader     = findViewById(R.id.tv_reason_header);
        tvReasonDetail     = findViewById(R.id.tv_reason_detail);

        layoutDonorForm    = findViewById(R.id.layout_donor_verif_form);
        layoutHospitalForm = findViewById(R.id.layout_hospital_verif_form);

        ivKtpPreview       = findViewById(R.id.iv_verif_ktp_preview);
        ivSelfiePreview    = findViewById(R.id.iv_verif_selfie_preview);
        ivLicensePreview   = findViewById(R.id.iv_verif_license_preview);
        etLicenseNumber    = findViewById(R.id.et_verif_license_number);

        Button btnUploadKtp     = findViewById(R.id.btn_verif_upload_ktp);
        Button btnUploadSelfie  = findViewById(R.id.btn_verif_upload_selfie);
        Button btnUploadLicense = findViewById(R.id.btn_verif_upload_license);
        btnSubmit               = findViewById(R.id.btn_submit_verification);

        btnUploadKtp.setOnClickListener(v -> showImageSourceDialog("KTP", "Pilih Sumber Foto KTP"));
        btnUploadSelfie.setOnClickListener(v -> showImageSourceDialog("SELFIE", "Pilih Sumber Foto Selfie"));
        btnUploadLicense.setOnClickListener(v -> showImageSourceDialog("LICENSE", "Pilih Sumber Foto Surat Izin"));

        btnSubmit.setOnClickListener(v -> submitVerificationDocuments());

        loadVerificationData();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (cameraImageUri != null) outState.putParcelable(STATE_CAMERA_URI, cameraImageUri);
        outState.putString(STATE_TARGET, pendingCameraTarget);
    }

    private void loadVerificationData() {
        if (DemoSessionManager.isDemoMode()) {
            cardVerifBanner.setCardBackgroundColor(Color.parseColor("#E8F5E9"));
            cardVerifBanner.setStrokeColor(Color.parseColor("#A5D6A7"));
            tvVerifBadge.setBackgroundColor(Color.parseColor("#2E7D32"));
            tvVerifBadge.setText("TERVERIFIKASI (DEMO)");
            tvVerifTitle.setText("Akun Mode Demo Aktif");
            tvVerifDescription.setText("Akun demo sudah berstatus terverifikasi penuh untuk pengujian fitur.");
            tvReasonHeader.setText("Status Kelengkapan");
            tvReasonHeader.setTextColor(Color.parseColor("#2E7D32"));
            tvReasonDetail.setText("• Identitas & legalitas demo lengkap.");
            btnSubmit.setVisibility(View.GONE);
            return;
        }

        if (mAuth.getCurrentUser() == null) {
            finish();
            return;
        }

        String uid = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(uid).addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snap) {
                if (isFinishing() || isDestroyed() || !snap.exists()) return;

                String role = snap.child("role").getValue(String.class);
                userRole = (role != null && !role.isEmpty()) ? role : "DONOR";

                String isVerified = snap.child("isVerified").getValue(String.class);
                String rejectionReason = snap.child("rejectionReason").getValue(String.class);
                if (rejectionReason == null || rejectionReason.trim().isEmpty()) {
                    rejectionReason = snap.child("verificationNote").getValue(String.class);
                }

                boolean verified = "true".equalsIgnoreCase(isVerified);
                boolean rejected = "rejected".equalsIgnoreCase(isVerified)
                        || (rejectionReason != null && !rejectionReason.trim().isEmpty() && !verified);

                List<String> missingItems = new ArrayList<>();

                if ("HOSPITAL".equalsIgnoreCase(userRole)) {
                    layoutDonorForm.setVisibility(View.GONE);
                    layoutHospitalForm.setVisibility(View.VISIBLE);

                    String licenseNum = snap.child("licenseNumber").getValue(String.class);
                    String licenseB64 = snap.child("licensePhotoBase64").getValue(String.class);

                    if (licenseNum != null && !licenseNum.trim().isEmpty()) {
                        if (etLicenseNumber.getText().toString().trim().isEmpty()) {
                            etLicenseNumber.setText(licenseNum);
                        }
                    } else {
                        missingItems.add("Nomor Surat Izin Operasional RS belum diisi.");
                    }

                    if (licenseB64 != null && !licenseB64.trim().isEmpty()) {
                        hasExistingLicense = true;
                        if (newLicenseBitmap == null) {
                            Bitmap bmp = decodeBase64ToBitmap(licenseB64);
                            if (bmp != null) ivLicensePreview.setImageBitmap(bmp);
                        }
                    } else {
                        hasExistingLicense = false;
                        missingItems.add("Foto/scan Surat Izin Rumah Sakit belum diunggah.");
                    }
                } else {
                    layoutHospitalForm.setVisibility(View.GONE);
                    layoutDonorForm.setVisibility(View.VISIBLE);

                    String ktpB64 = snap.child("ktpPhotoBase64").getValue(String.class);
                    String selfieB64 = snap.child("selfiePhotoBase64").getValue(String.class);

                    if (ktpB64 != null && !ktpB64.trim().isEmpty()) {
                        hasExistingKtp = true;
                        if (newKtpBitmap == null) {
                            Bitmap bmp = decodeBase64ToBitmap(ktpB64);
                            if (bmp != null) ivKtpPreview.setImageBitmap(bmp);
                        }
                    } else {
                        hasExistingKtp = false;
                        missingItems.add("Foto KTP belum diunggah.");
                    }

                    if (selfieB64 != null && !selfieB64.trim().isEmpty()) {
                        hasExistingSelfie = true;
                        if (newSelfieBitmap == null) {
                            Bitmap bmp = decodeBase64ToBitmap(selfieB64);
                            if (bmp != null) ivSelfiePreview.setImageBitmap(bmp);
                        }
                    } else {
                        hasExistingSelfie = false;
                        missingItems.add("Foto selfie verifikasi belum diunggah.");
                    }
                }

                // Atur Banner Status & Alasan
                if (verified) {
                    cardVerifBanner.setCardBackgroundColor(Color.parseColor("#E8F5E9"));
                    cardVerifBanner.setStrokeColor(Color.parseColor("#A5D6A7"));
                    tvVerifBadge.setBackgroundColor(Color.parseColor("#2E7D32"));
                    tvVerifBadge.setText("LULUS VERIFIKASI KYC");
                    tvVerifTitle.setText("Akun Anda Sudah Terverifikasi");
                    tvVerifDescription.setText("HOSPITAL".equalsIgnoreCase(userRole)
                            ? "Rumah Sakit Anda telah terverifikasi dan dapat membuat permintaan darah darurat, memperbarui stok, serta memindai pendonor."
                            : "Identitas Anda telah terverifikasi. Anda dapat merespons permintaan donor darah darurat maupun rutin.");

                    tvReasonHeader.setText("Status Kelengkapan Berkas");
                    tvReasonHeader.setTextColor(Color.parseColor("#2E7D32"));
                    tvReasonDetail.setText("✓ Semua dokumen KYC telah divalidasi dan disetujui oleh Admin.");
                } else if (rejected) {
                    cardVerifBanner.setCardBackgroundColor(Color.parseColor("#FFEBEE"));
                    cardVerifBanner.setStrokeColor(Color.parseColor("#EF9A9A"));
                    tvVerifBadge.setBackgroundColor(Color.parseColor("#C62828"));
                    tvVerifBadge.setText("VERIFIKASI DITOLAK / PERLU PERBAIKAN");
                    tvVerifTitle.setText("Pengajuan KYC Belum Lulus");
                    tvVerifDescription.setText("Perbaiki dokumen sesuai catatan Admin di bawah ini, lalu tekan tombol Kirim Ulang Dokumen.");

                    tvReasonHeader.setText("Alasan Belum Lulus Verifikasi:");
                    tvReasonHeader.setTextColor(Color.parseColor("#C62828"));
                    StringBuilder sb = new StringBuilder();
                    if (rejectionReason != null && !rejectionReason.trim().isEmpty()) {
                        sb.append("• Catatan Admin: ").append(rejectionReason.trim());
                    }
                    for (String m : missingItems) {
                        if (sb.length() > 0) sb.append("\n");
                        sb.append("• ").append(m);
                    }
                    tvReasonDetail.setText(sb.toString());
                } else {
                    cardVerifBanner.setCardBackgroundColor(Color.parseColor("#FFF8E1"));
                    cardVerifBanner.setStrokeColor(Color.parseColor("#FFE082"));
                    tvVerifBadge.setBackgroundColor(Color.parseColor("#F57F17"));
                    tvVerifBadge.setText("MENUNGGU VERIFIKASI");
                    tvVerifTitle.setText("Belum Lulus Verifikasi (Dalam Antrean)");
                    tvVerifDescription.setText("HOSPITAL".equalsIgnoreCase(userRole)
                            ? "Fitur pembuatan broadcast darurat dan pembaruan stok darah terkunci sementara hingga Admin memverifikasi legalitas Rumah Sakit."
                            : "Status donor Anda masih Tidak Layak sementara hingga Admin memverifikasi KTP dan foto selfie Anda.");

                    tvReasonHeader.setText("Kenapa Belum Terverifikasi?");
                    tvReasonHeader.setTextColor(Color.parseColor("#E65100"));
                    StringBuilder sb = new StringBuilder();
                    if (missingItems.isEmpty()) {
                        sb.append("• Seluruh dokumen wajib sudah terunggah, namun masih menunggu peninjauan dan persetujuan manual oleh Admin.\n");
                        sb.append("• Anda tetap dapat memperbarui ulang dokumen di bawah jika ada foto yang buram atau salah.");
                    } else {
                        for (String m : missingItems) {
                            sb.append("• ").append(m).append("\n");
                        }
                        sb.append("• Lengkapi dokumen yang kurang di bawah ini agar dapat segera diproses Admin.");
                    }
                    tvReasonDetail.setText(sb.toString());
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void submitVerificationDocuments() {
        if (mAuth.getCurrentUser() == null) return;
        String uid = mAuth.getCurrentUser().getUid();

        Map<String, Object> updates = new HashMap<>();

        if ("HOSPITAL".equalsIgnoreCase(userRole)) {
            String licenseNum = etLicenseNumber.getText().toString().trim();
            if (licenseNum.isEmpty()) {
                etLicenseNumber.setError("Nomor surat izin wajib diisi");
                etLicenseNumber.requestFocus();
                return;
            }
            if (!hasExistingLicense && newLicenseBitmap == null) {
                Toast.makeText(this, "Unggah foto Surat Izin Rumah Sakit terlebih dahulu", Toast.LENGTH_SHORT).show();
                return;
            }

            updates.put("licenseNumber", licenseNum);
            if (newLicenseBitmap != null) {
                updates.put("licensePhotoBase64", encodeBitmapToBase64(newLicenseBitmap));
            }
        } else {
            if (!hasExistingKtp && newKtpBitmap == null) {
                Toast.makeText(this, "Foto KTP wajib diunggah terlebih dahulu", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!hasExistingSelfie && newSelfieBitmap == null) {
                Toast.makeText(this, "Foto selfie wajib diunggah terlebih dahulu", Toast.LENGTH_SHORT).show();
                return;
            }

            if (newKtpBitmap != null) {
                updates.put("ktpPhotoBase64", encodeBitmapToBase64(newKtpBitmap));
            }
            if (newSelfieBitmap != null) {
                updates.put("selfiePhotoBase64", encodeBitmapToBase64(newSelfieBitmap));
            }
        }

        // Reset status menjadi menunggu tinjauan ulang & bersihkan alasan penolakan sebelumnya
        updates.put("isVerified", "false");
        updates.put("rejectionReason", "");
        updates.put("verificationSubmittedAt", System.currentTimeMillis());

        btnSubmit.setEnabled(false);
        btnSubmit.setText("Mengirim Dokumen...");

        dbRef.child("Users").child(uid).updateChildren(updates)
                .addOnSuccessListener(aVoid -> {
                    newKtpBitmap = null;
                    newSelfieBitmap = null;
                    newLicenseBitmap = null;
                    btnSubmit.setEnabled(true);
                    btnSubmit.setText("Simpan & Kirim Dokumen Verifikasi");
                    Toast.makeText(this, "Dokumen verifikasi berhasil diperbarui & dikirim ke Admin!", Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(e -> {
                    btnSubmit.setEnabled(true);
                    btnSubmit.setText("Simpan & Kirim Dokumen Verifikasi");
                    Toast.makeText(this, "Gagal menyimpan: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void showImageSourceDialog(String target, String title) {
        pendingCameraTarget = target;
        String[] options = {"Buka Kamera", "Pilih dari Galeri"};
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                                != PackageManager.PERMISSION_GRANTED) {
                            ActivityCompat.requestPermissions(this,
                                    new String[]{Manifest.permission.CAMERA}, PERM_CAMERA);
                        } else {
                            openCameraForTarget(target);
                        }
                    } else {
                        openGalleryForTarget(target);
                    }
                })
                .show();
    }

    private void openCameraForTarget(String target) {
        int reqCode = REQ_CAMERA_KTP;
        if ("SELFIE".equals(target)) reqCode = REQ_CAMERA_SELFIE;
        else if ("LICENSE".equals(target)) reqCode = REQ_CAMERA_LICENSE;

        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if ("SELFIE".equals(target)) {
            intent.putExtra("android.intent.extras.CAMERA_FACING", 1);
        }

        try {
            File photoFile = new File(getCacheDir(), "verif_" + target.toLowerCase() + "_" + System.currentTimeMillis() + ".jpg");
            cameraImageUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", photoFile);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, cameraImageUri);
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
            cameraImageUri = null;
        }

        try {
            startActivityForResult(intent, reqCode);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Kamera tidak ditemukan. Silakan pilih dari Galeri.", Toast.LENGTH_LONG).show();
        }
    }

    private void openGalleryForTarget(String target) {
        int reqCode = REQ_GALLERY_KTP;
        if ("SELFIE".equals(target)) reqCode = REQ_GALLERY_SELFIE;
        else if ("LICENSE".equals(target)) reqCode = REQ_GALLERY_LICENSE;

        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        startActivityForResult(intent, reqCode);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERM_CAMERA) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openCameraForTarget(pendingCameraTarget);
            } else {
                Toast.makeText(this, "Izin kamera ditolak.", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK) return;

        Bitmap photo = null;
        boolean isCamera = (requestCode == REQ_CAMERA_KTP || requestCode == REQ_CAMERA_SELFIE || requestCode == REQ_CAMERA_LICENSE);

        if (isCamera) {
            if (cameraImageUri != null) {
                photo = decodeUriToBitmap(cameraImageUri);
            }
            if (photo == null && data != null && data.getExtras() != null) {
                photo = (Bitmap) data.getExtras().get("data");
            }
        } else if (data != null && data.getData() != null) {
            photo = decodeUriToBitmap(data.getData());
        }

        if (photo == null) return;

        if (requestCode == REQ_CAMERA_KTP || requestCode == REQ_GALLERY_KTP) {
            newKtpBitmap = photo;
            ivKtpPreview.setImageBitmap(photo);
            Toast.makeText(this, "Foto KTP siap dikirim", Toast.LENGTH_SHORT).show();
        } else if (requestCode == REQ_CAMERA_SELFIE || requestCode == REQ_GALLERY_SELFIE) {
            newSelfieBitmap = photo;
            ivSelfiePreview.setImageBitmap(photo);
            Toast.makeText(this, "Foto selfie siap dikirim", Toast.LENGTH_SHORT).show();
        } else if (requestCode == REQ_CAMERA_LICENSE || requestCode == REQ_GALLERY_LICENSE) {
            newLicenseBitmap = photo;
            ivLicensePreview.setImageBitmap(photo);
            Toast.makeText(this, "Foto Surat Izin siap dikirim", Toast.LENGTH_SHORT).show();
        }
    }

    private Bitmap decodeUriToBitmap(Uri uri) {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(is);
        } catch (Exception e) {
            return null;
        }
    }

    private Bitmap decodeBase64ToBitmap(String base64Str) {
        try {
            byte[] decoded = Base64.decode(base64Str, Base64.DEFAULT);
            return BitmapFactory.decodeByteArray(decoded, 0, decoded.length);
        } catch (Exception e) {
            return null;
        }
    }

    private String encodeBitmapToBase64(Bitmap bmp) {
        Bitmap scaled = Bitmap.createScaledBitmap(bmp, 480,
                Math.max(1, (int) (bmp.getHeight() * (480.0 / bmp.getWidth()))), true);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        scaled.compress(Bitmap.CompressFormat.JPEG, 70, baos);
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
    }
}