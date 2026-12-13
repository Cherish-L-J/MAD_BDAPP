package com.example.emergency_blood_donation_app;

import android.content.Context;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

public class CancellationHelper {

    public interface OnCancellationConfirmedListener {
        void onCancelled(String reason);
    }

    public static void showCancellationDialog(Context context, boolean isHospital, OnCancellationConfirmedListener listener) {
        android.widget.LinearLayout layout = new android.widget.LinearLayout(context);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        int p = (int) (16 * context.getResources().getDisplayMetrics().density);
        layout.setPadding(p, p, p, p);

        TextView tvPrompt = new TextView(context);
        tvPrompt.setText("Pilih alasan pembatalan (wajib):");
        tvPrompt.setTextColor(context.getResources().getColor(R.color.ink, context.getTheme()));
        tvPrompt.setTextSize(14f);
        layout.addView(tvPrompt);

        android.widget.RadioGroup radioGroup = new android.widget.RadioGroup(context);
        radioGroup.setOrientation(android.widget.RadioGroup.VERTICAL);
        radioGroup.setPadding(0, 8, 0, 8);

        String[] presets;
        if (isHospital) {
            presets = new String[] {
                "Stok darah di rumah sakit sudah tercukupi / aman",
                "Pasien sudah dipindahkan / membaik / sembuh",
                "Kesalahan input data golongan darah / jumlah kantong",
                "Lainnya (Kustom)"
            };
        } else {
            presets = new String[] {
                "Berhalangan hadir / Ada keperluan mendadak",
                "Kondisi kesehatan kurang fit / tidak layak donor",
                "Sudah mendonor di tempat lain",
                "Lainnya (Kustom)"
            };
        }

        final android.widget.RadioButton[] radioButtons = new android.widget.RadioButton[presets.length];
        for (int i = 0; i < presets.length; i++) {
            radioButtons[i] = new android.widget.RadioButton(context);
            radioButtons[i].setText(presets[i]);
            radioButtons[i].setTextColor(context.getResources().getColor(R.color.ink, context.getTheme()));
            radioGroup.addView(radioButtons[i]);
        }
        radioButtons[0].setChecked(true);
        layout.addView(radioGroup);

        EditText etCustomReason = new EditText(context);
        etCustomReason.setHint("Tuliskan alasan pembatalan secara detail...");
        etCustomReason.setMinLines(2);
        etCustomReason.setPadding(12, 12, 12, 12);
        etCustomReason.setTextSize(14f);
        layout.addView(etCustomReason);

        etCustomReason.setText(presets[0]);

        radioGroup.setOnCheckedChangeListener((group, checkedId) -> {
            for (int i = 0; i < radioButtons.length; i++) {
                if (radioButtons[i].getId() == checkedId) {
                    if (i == presets.length - 1) {
                        etCustomReason.setText("");
                        etCustomReason.setHint("Tuliskan alasan kustom...");
                    } else {
                        etCustomReason.setText(presets[i]);
                    }
                }
            }
        });

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(isHospital ? "Batalkan Emergency Broadcast?" : "Batalkan Kehadiran Donor?")
                .setView(layout)
                .setPositiveButton("Ya, Batalkan", null)
                .setNegativeButton("Tidak", (d, w) -> d.dismiss())
                .create();

        dialog.setOnShowListener(d -> {
            Button btnPositive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnPositive.setOnClickListener(v -> {
                String reason = etCustomReason.getText().toString().trim();
                if (reason.isEmpty()) {
                    Toast.makeText(context, "Alasan pembatalan wajib diisi dan tidak boleh kosong.", Toast.LENGTH_SHORT).show();
                    etCustomReason.requestFocus();
                } else {
                    dialog.dismiss();
                    listener.onCancelled(reason);
                }
            });
        });

        dialog.show();
    }
}
