package com.example.emergency_blood_donation_app;

import android.graphics.Color;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;

public class HistoryDetailActivity extends AppCompatActivity {

    public static final String EXTRA_ID         = "EXTRA_ID";
    public static final String EXTRA_STATUS     = "EXTRA_STATUS";
    public static final String EXTRA_TITLE      = "EXTRA_TITLE";
    public static final String EXTRA_SUBTITLE   = "EXTRA_SUBTITLE";
    public static final String EXTRA_INFO_BODY  = "EXTRA_INFO_BODY";
    public static final String EXTRA_NOTE_LABEL = "EXTRA_NOTE_LABEL";
    public static final String EXTRA_NOTE_BODY  = "EXTRA_NOTE_BODY";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history_detail);

        ImageView btnBack = findViewById(R.id.btn_history_detail_back);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        String id        = getIntent().getStringExtra(EXTRA_ID);
        String status    = getIntent().getStringExtra(EXTRA_STATUS);
        String title     = getIntent().getStringExtra(EXTRA_TITLE);
        String subtitle  = getIntent().getStringExtra(EXTRA_SUBTITLE);
        String infoBody  = getIntent().getStringExtra(EXTRA_INFO_BODY);
        String noteLabel = getIntent().getStringExtra(EXTRA_NOTE_LABEL);
        String noteBody  = getIntent().getStringExtra(EXTRA_NOTE_BODY);

        if (status == null) status = "BERHASIL";

        TextView tvIdSub       = findViewById(R.id.tv_hd_id_sub);
        TextView tvStatusBadge = findViewById(R.id.tv_hd_status_badge);
        TextView tvTitle       = findViewById(R.id.tv_hd_title);
        TextView tvSubtitle    = findViewById(R.id.tv_hd_subtitle);
        TextView tvInfoBody    = findViewById(R.id.tv_hd_info_body);

        MaterialCardView cardNote = findViewById(R.id.card_hd_note);
        TextView tvNoteLabel      = findViewById(R.id.tv_hd_note_label);
        TextView tvNoteBody       = findViewById(R.id.tv_hd_note_body);

        tvIdSub.setText("ID Riwayat: " + (id != null ? id : "-"));
        tvTitle.setText(title != null ? title : "-");
        tvSubtitle.setText(subtitle != null ? subtitle : "-");
        tvInfoBody.setText(infoBody != null ? infoBody : "-");
        tvNoteLabel.setText(noteLabel != null ? noteLabel : "KETERANGAN");
        tvNoteBody.setText(noteBody != null ? noteBody : "-");

        if ("BERHASIL".equalsIgnoreCase(status)) {
            tvStatusBadge.setText("● BERHASIL");
            tvStatusBadge.setBackgroundColor(Color.parseColor("#E8F5E9"));
            tvStatusBadge.setTextColor(Color.parseColor("#2E7D32"));

            cardNote.setCardBackgroundColor(Color.parseColor("#F1F8E9"));
            cardNote.setStrokeColor(Color.parseColor("#C5E1A5"));
            tvNoteLabel.setTextColor(Color.parseColor("#2E7D32"));
        } else if ("DIBATALKAN".equalsIgnoreCase(status)) {
            tvStatusBadge.setText("● DIBATALKAN");
            tvStatusBadge.setBackgroundColor(Color.parseColor("#FFF3E0"));
            tvStatusBadge.setTextColor(Color.parseColor("#E65100"));

            cardNote.setCardBackgroundColor(Color.parseColor("#FFF8E1"));
            cardNote.setStrokeColor(Color.parseColor("#FFE082"));
            tvNoteLabel.setTextColor(Color.parseColor("#E65100"));
        } else {
            tvStatusBadge.setText("● GAGAL");
            tvStatusBadge.setBackgroundColor(Color.parseColor("#FFEBEE"));
            tvStatusBadge.setTextColor(Color.parseColor("#C62828"));

            cardNote.setCardBackgroundColor(Color.parseColor("#FFEBEE"));
            cardNote.setStrokeColor(Color.parseColor("#FFCDD2"));
            tvNoteLabel.setTextColor(Color.parseColor("#C62828"));
        }
    }
}