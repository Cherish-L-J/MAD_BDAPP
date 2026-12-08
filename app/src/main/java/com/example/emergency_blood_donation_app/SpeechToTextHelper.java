package com.example.emergency_blood_donation_app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import java.util.ArrayList;
import java.util.Locale;

public class SpeechToTextHelper {

    public interface OnResultListener {
        void onTextRecognized(String recognizedText);
    }

    private static final String[] LANGUAGE_LABELS = {
            "🇮🇩 Bahasa Indonesia (id-ID)",
            "🇺🇸 English (en-US)",
            "🇬🇧 English UK (en-GB)",
            "🇨🇳 中文 Mandarin (zh-CN)",
            "🇯🇵 日本語 Jepang (ja-JP)",
            "🇰🇷 한국어 Korea (ko-KR)",
            "🇸🇦 العربية Arab (ar-SA)",
            "🌐 Otomatis (Bahasa Sistem)"
    };

    private static final String[] LANGUAGE_CODES = {
            "id-ID",
            "en-US",
            "en-GB",
            "zh-CN",
            "ja-JP",
            "ko-KR",
            "ar-SA",
            ""
    };

    public static void showDictationDialog(Activity activity, OnResultListener listener) {
        if (!SpeechRecognizer.isRecognitionAvailable(activity)) {
            // Fallback ke Google Voice Intent jika layanan SpeechRecognizer tertanam tidak tersedia
            launchFallbackVoiceIntent(activity);
            return;
        }

        final SpeechRecognizer[] recognizerHolder = new SpeechRecognizer[1];
        final String[] latestTranscript = {""};
        final boolean[] isListening = {false};

        int pad = dp(activity, 18);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, dp(activity, 12));

        // Header judul
        TextView tvTitle = new TextView(activity);
        tvTitle.setText("🗣️ Speech-to-Text (Dikte Suara)");
        tvTitle.setTextSize(17f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(Color.parseColor("#1A1A1A"));
        root.addView(tvTitle);

        // Pemilih Bahasa
        TextView tvLangLabel = new TextView(activity);
        tvLangLabel.setText("Pilih Bahasa Ucapan:");
        tvLangLabel.setTextSize(12f);
        tvLangLabel.setTextColor(Color.parseColor("#666666"));
        tvLangLabel.setPadding(0, dp(activity, 10), 0, dp(activity, 4));
        root.addView(tvLangLabel);

        Spinner spinnerLang = new Spinner(activity);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                activity,
                android.R.layout.simple_spinner_dropdown_item,
                LANGUAGE_LABELS
        );
        spinnerLang.setAdapter(adapter);
        root.addView(spinnerLang);

        // Status Mendengarkan
        TextView tvStatus = new TextView(activity);
        tvStatus.setText("🎙️ Mendengarkan... Silakan mulai berbicara");
        tvStatus.setTextSize(13f);
        tvStatus.setTypeface(null, Typeface.BOLD);
        tvStatus.setTextColor(Color.parseColor("#D32F2F"));
        tvStatus.setPadding(0, dp(activity, 14), 0, dp(activity, 6));
        root.addView(tvStatus);

        // Kotak Preview Teks Hasil Ucapan Real-time
        TextView tvPreview = new TextView(activity);
        tvPreview.setHint("Teks hasil ucapan Anda akan muncul secara langsung di sini...");
        tvPreview.setTextSize(15f);
        tvPreview.setTextColor(Color.parseColor("#111111"));
        tvPreview.setMinLines(3);
        tvPreview.setGravity(Gravity.TOP | Gravity.START);
        int boxPad = dp(activity, 12);
        tvPreview.setPadding(boxPad, boxPad, boxPad, boxPad);

        GradientDrawable boxBg = new GradientDrawable();
        boxBg.setColor(Color.parseColor("#F5F6F8"));
        boxBg.setCornerRadius(dp(activity, 12));
        boxBg.setStroke(dp(activity, 1), Color.parseColor("#E0E0E0"));
        tvPreview.setBackground(boxBg);
        root.addView(tvPreview);

        // Tombol Ulangi Rekam di dalam dialog
        Button btnRetry = new Button(activity);
        btnRetry.setText("🔄 Ulangi Bicara");
        btnRetry.setVisibility(View.GONE);
        LinearLayout.LayoutParams retryParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        retryParams.topMargin = dp(activity, 8);
        btnRetry.setLayoutParams(retryParams);
        root.addView(btnRetry);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(root)
                .setCancelable(true)
                .setNegativeButton("Batal", (d, w) -> {
                    destroyRecognizer(recognizerHolder);
                })
                .setPositiveButton("Masukkan ke Pesan", (d, w) -> {
                    destroyRecognizer(recognizerHolder);
                    String result = latestTranscript[0].trim();
                    if (!result.isEmpty() && listener != null) {
                        listener.onTextRecognized(result);
                    }
                })
                .create();

        Runnable startListeningAction = () -> {
            destroyRecognizer(recognizerHolder);
            SpeechRecognizer sr = SpeechRecognizer.createSpeechRecognizer(activity);
            recognizerHolder[0] = sr;

            int selectedIdx = spinnerLang.getSelectedItemPosition();
            String langTag = (selectedIdx >= 0 && selectedIdx < LANGUAGE_CODES.length)
                    ? LANGUAGE_CODES[selectedIdx]
                    : "id-ID";

            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);

            if (!langTag.isEmpty()) {
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag);
            } else {
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag());
            }

            sr.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {
                    isListening[0] = true;
                    tvStatus.setTextColor(Color.parseColor("#D32F2F"));
                    tvStatus.setText("🎙️ Mendengarkan... Silakan berbicara");
                    btnRetry.setVisibility(View.GONE);
                }

                @Override
                public void onBeginningOfSpeech() {
                    tvStatus.setText("🗣️ Sedang menangkap suara...");
                }

                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}

                @Override
                public void onEndOfSpeech() {
                    isListening[0] = false;
                    tvStatus.setTextColor(Color.parseColor("#2E7D32"));
                    tvStatus.setText("⏳ Memproses teks...");
                }

                @Override
                public void onError(int error) {
                    isListening[0] = false;
                    tvStatus.setTextColor(Color.parseColor("#E65100"));
                    tvStatus.setText("⚠️ " + mapErrorMessage(error));
                    btnRetry.setVisibility(View.VISIBLE);
                }

                @Override
                public void onResults(Bundle results) {
                    isListening[0] = false;
                    ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches != null && !matches.isEmpty()) {
                        latestTranscript[0] = matches.get(0);
                        tvPreview.setText(latestTranscript[0]);
                    }
                    tvStatus.setTextColor(Color.parseColor("#2E7D32"));
                    tvStatus.setText("✅ Selesai! Ketuk 'Masukkan ke Pesan' atau ulangi.");
                    btnRetry.setVisibility(View.VISIBLE);
                }

                @Override
                public void onPartialResults(Bundle partialResults) {
                    ArrayList<String> partial = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (partial != null && !partial.isEmpty()) {
                        String text = partial.get(0);
                        if (!text.isEmpty()) {
                            latestTranscript[0] = text;
                            tvPreview.setText(text);
                        }
                    }
                }

                @Override public void onEvent(int eventType, Bundle params) {}
            });

            sr.startListening(intent);
        };

        btnRetry.setOnClickListener(v -> {
            latestTranscript[0] = "";
            tvPreview.setText("");
            startListeningAction.run();
        });

        final boolean[] initialSpinnerEvent = {true};
        spinnerLang.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (initialSpinnerEvent[0]) {
                    initialSpinnerEvent[0] = false;
                    return;
                }
                latestTranscript[0] = "";
                tvPreview.setText("");
                startListeningAction.run();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        dialog.setOnDismissListener(d -> destroyRecognizer(recognizerHolder));
        dialog.show();

        // Mulai mendengarkan segera setelah dialog terbuka
        startListeningAction.run();
    }

    private static void launchFallbackVoiceIntent(Activity activity) {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Ucapkan pesan Anda...");
            activity.startActivityForResult(intent, 505);
        } catch (Exception e) {
            Toast.makeText(activity, "Layanan Speech-to-Text tidak tersedia di perangkat ini", Toast.LENGTH_SHORT).show();
        }
    }

    private static void destroyRecognizer(SpeechRecognizer[] holder) {
        if (holder[0] != null) {
            try {
                holder[0].stopListening();
                holder[0].cancel();
                holder[0].destroy();
            } catch (Exception ignored) {}
            holder[0] = null;
        }
    }

    private static String mapErrorMessage(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "Suara tidak dikenali. Coba ucapkan lebih jelas.";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "Tidak ada suara terdeteksi.";
            case SpeechRecognizer.ERROR_AUDIO:
                return "Gangguan mikrofon saat merekam.";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "Koneksi internet dibutuhkan untuk bahasa ini.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Izin mikrofon belum diberikan.";
            default:
                return "Gagal mengenali suara (Kode " + error + ").";
        }
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}