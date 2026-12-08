<div align="center">

# 🩸 Emergency Blood Donation App

**Aplikasi Android darurat donor darah yang menghubungkan pendonor dengan rumah sakit secara real-time.**

[![Android](https://img.shields.io/badge/Platform-Android-green?logo=android)](https://developer.android.com)
[![Min SDK](https://img.shields.io/badge/Min%20SDK-24%20(Android%207.0)-blue)](https://developer.android.com/about/versions/nougat)
[![Target SDK](https://img.shields.io/badge/Target%20SDK-37-blue)](https://developer.android.com)
[![Firebase](https://img.shields.io/badge/Backend-Firebase-orange?logo=firebase)](https://firebase.google.com)
[![Java](https://img.shields.io/badge/Language-Java-red?logo=java)](https://www.java.com)
[![License](https://img.shields.io/badge/License-MIT-yellow)](LICENSE)

</div>

---

## 📖 Tentang Proyek

**Emergency Blood Donation App** adalah aplikasi mobile Android yang dirancang untuk mempercepat respons darurat donor darah. Aplikasi ini menjembatani dua pihak secara real-time:

- **Pendonor** — dapat melihat permintaan darah darurat terdekat, mendaftar sebagai sukarelawan, dan menyelesaikan proses donor dari genggaman tangan.
- **Rumah Sakit** — dapat menyiarkan permintaan darah darurat dengan tingkat urgensi berbeda, mengelola antrian pendonor, memverifikasi kedatangan, hingga melakukan checkup dan konfirmasi selesai donor.

Seluruh komunikasi antar pihak dilindungi enkripsi AES-128 CBC, dan lokasi pendonor dipantau secara real-time menggunakan GPS foreground service.

---

## ✨ Fitur Utama

### 🚨 Emergency Broadcast (Rumah Sakit)
- Buat siaran darurat dengan **3 tingkat urgensi**:
  | Level | Label | Warna |
  |-------|-------|-------|
  | 🔴 HIGH | Sangat Urgent | Merah |
  | 🟡 MID | Urgent Biasa | Amber |
  | 🟢 LOW | Kebutuhan Darah Biasa | Hijau |
- Pilih golongan darah yang dibutuhkan (A+/A−/B+/B−/AB+/AB−/O+/O−)
- Stepper jumlah kantong darah
- Siaran tampil real-time di feed semua pendonor yang cocok, diurutkan berdasarkan urgensi

### 🩸 Feed Permintaan Donor (Pendonor)
- Melihat semua permintaan darah aktif secara real-time
- Permintaan dikelompokkan: **Darurat** (HIGH & MID) dan **Kebutuhan Biasa** (LOW)
- Badge warna & label urgensi pada setiap kartu permintaan
- Timer elapsed sejak permintaan dibuat
- Detail lengkap permintaan: golongan darah, jumlah kantong, nama RS, catatan

### 🔄 Alur Donor End-to-End
```
Pendonor daftar → Tunggu persetujuan RS → Tiket QR diterbitkan
       → Scan QR tiba di RS → Checkup kesehatan
       → Layak: Proses donor → Scan QR selesai RS → Riwayat tercatat
       → Tidak Layak: Diberi tahu & dapat mendaftar ulang
```

**Status yang dilacak secara real-time:**
`PENDING` → `APPROVED` → `ARRIVED` → `DONATING` → `COMPLETED` / `NOT_ELIGIBLE`

### 🗺️ Peta Interaktif
- Peta berbasis **OpenStreetMap** (osmdroid) — tanpa biaya API
- Melihat lokasi rumah sakit terdekat dengan marker khusus
- Routing navigasi ke rumah sakit menggunakan **OSRM** (gratis, tanpa API key)
- Estimasi jarak dan waktu tempuh
- Peta donor aktif real-time untuk rumah sakit (layer pendonor tersedia)

### 💬 Chat Terenkripsi
- Chat real-time dua arah antara pendonor dan rumah sakit
- **Enkripsi end-to-end AES-128 CBC** — pesan & preview `meta.lastMessage` tersimpan sebagai ciphertext di Firebase
- **Edit pesan** — long-press bubble → Edit → update terenkripsi di Firebase
- **Hapus pesan** — long-press bubble → Hapus → dihapus untuk semua pihak
- Label `diedit` pada pesan yang sudah dimodifikasi
- Dukungan kirim: teks, foto, dokumen, voice note, video message
- Voice note dengan waveform visual dan pause/resume recording
- Video message langsung dari kamera (tap = foto, hold = video message)

### 👤 Kelayakan Donor Otomatis
Sistem evaluasi 7 kriteria medis secara otomatis:
1. Penangguhan 24 jam pasca-gagal pemeriksaan offline RS
2. Jeda minimal **2 bulan** sejak donor terakhir
3. Berat badan minimal **45 kg**
4. Tinggi badan minimal **145 cm** & IMT ≥ 17.0 kg/m²
5. Rentang usia **17–60 tahun**
6. Maksimal **5× donor** dalam 365 hari terakhir
7. Status verifikasi akun

### 📋 Manajemen Pendonor (Rumah Sakit)
- Daftar pendonor yang mendaftar ke suatu permintaan
- Detail profil pendonor: golongan darah, TB, BB, riwayat donor
- **Setujui / Tolak** pendonor
- Scan QR tiket pendonor untuk verifikasi kedatangan
- Input hasil checkup (tensi, hemoglobin, berat) → tentukan layak/tidak layak
- Tampilkan QR selesai donor untuk dipindai pendonor

### 📊 Manajemen Stok Darah (Rumah Sakit)
- Input stok darah per golongan
- Toggle penerimaan donor per golongan
- Peringatan otomatis: stok kritis (di bawah rata-rata harian) atau penuh (di atas batas maksimal)

### 📜 Riwayat Donor (Pendonor)
- Riwayat seluruh donasi: tanggal, RS, golongan darah, waktu tiba
- Detail per sesi donasi
- Counter total donasi di profil

### 🔐 Autentikasi & Profil
- **Dua jenis akun**: Pendonor dan Rumah Sakit
- Registrasi multi-langkah (3 tahap) dengan validasi input
- Profil lengkap: foto, golongan darah, TB, BB, usia, kota, verifikasi akun

---

## 🏗️ Arsitektur & Tech Stack

### Frontend
| Komponen | Teknologi |
|----------|-----------|
| Bahasa | Java (Android SDK) |
| Min SDK | 24 (Android 7.0 Nougat) |
| Target SDK | 37 |
| UI | Material Design 3 (Material Components) |
| Peta | osmdroid 6.1.18 + OpenStreetMap |
| Routing | OSRM (router.project-osrm.org) |
| QR Code | ZXing Android Embedded 4.3.0 |
| Kamera & Video | CameraX 1.4.1 |
| Lokasi | Google Play Services Location 21.0.1 |
| Country Picker | CCP 2.7.0 |

### Backend
| Komponen | Teknologi |
|----------|-----------|
| Database | Firebase Realtime Database |
| Auth | Firebase Authentication |
| Real-time Sync | Firebase ValueEventListener |

### Keamanan
| Fitur | Implementasi |
|-------|-------------|
| Enkripsi pesan | AES-128 CBC, key derivasi SHA-256(roomId + secret) |
| IV | 16 byte ke-2 dari hash yang sama |
| Fallback | Graceful — pesan lama yang belum terenkripsi tetap terbaca |

---

## 📂 Struktur Proyek

```
app/src/main/
├── java/com/example/emergency_blood_donation_app/
│   │
│   ├── 🔐 Auth & Registrasi
│   │   ├── LoginActivity.java
│   │   ├── RegisterChoiceActivity.java
│   │   ├── RegisterActivity.java           # Registrasi pendonor (step 1)
│   │   ├── RegisterStep2Activity.java      # Registrasi pendonor (step 2)
│   │   ├── RegisterStep3Activity.java      # Registrasi pendonor (step 3)
│   │   ├── RegisterHospitalActivity.java   # Registrasi RS (step 1)
│   │   ├── RegisterHospitalStep2Activity.java
│   │   └── RegisterHospitalStep3Activity.java
│   │
│   ├── 🩸 Alur Donor (Pendonor)
│   │   ├── MainActivity.java               # Beranda pendonor + feed permintaan
│   │   ├── RequestDetailActivity.java      # Detail permintaan + daftar donor
│   │   ├── WaitingApprovalActivity.java    # Menunggu persetujuan RS
│   │   ├── TicketActivity.java             # Tiket QR pendonor
│   │   ├── CheckupActivity.java            # Status checkup & scan QR selesai
│   │   ├── CheckinActivity.java            # Check-in pendonor
│   │   └── DonationResultActivity.java     # Halaman selesai donor
│   │
│   ├── 🏥 Alur RS (Rumah Sakit)
│   │   ├── HospitalHomeActivity.java       # Beranda RS + manajemen stok
│   │   ├── CreateRequestActivity.java      # Buat emergency broadcast
│   │   ├── DonorApplicantsActivity.java    # Daftar pendonor yang mendaftar
│   │   ├── ScanDonorActivity.java          # Scan QR pendonor
│   │   └── CheckupInputActivity.java       # Input hasil checkup
│   │
│   ├── 🗺️ Peta & Lokasi
│   │   ├── DonorMapActivity.java           # Peta pendonor
│   │   ├── HospitalActivity.java           # Peta rumah sakit
│   │   ├── LocationHelper.java             # GPS & permission helper
│   │   ├── LocationTrackingService.java    # Foreground service GPS real-time
│   │   ├── LocationSpotlightHelper.java    # Spotlight lokasi di peta
│   │   ├── FreeRoutingHelper.java          # Routing OSRM gratis
│   │   ├── EsriStreetTileSource.java       # Tile layer peta
│   │   ├── MapMarkerIconHelper.java        # Custom marker icons
│   │   └── AddressHelper.java             # Geocoding helper
│   │
│   ├── 💬 Chat
│   │   ├── ChatListActivity.java           # Daftar percakapan
│   │   ├── ChatRoomActivity.java           # Ruang chat real-time
│   │   └── ChatCrypto.java                 # AES-128 CBC enkripsi/dekripsi
│   │
│   ├── 📜 Riwayat & Profil
│   │   ├── HistoryActivity.java            # Daftar riwayat donor
│   │   ├── HistoryDetailActivity.java      # Detail riwayat
│   │   ├── ProfileActivity.java            # Profil pengguna
│   │   └── ProfileDetailsActivity.java     # Edit profil
│   │
│   ├── 🛠️ Helper & Model
│   │   ├── DonationFlowHelper.java         # Status & alur donasi terpusat
│   │   ├── BloodCompatibilityHelper.java   # Logika kompatibilitas darah ABO+Rh
│   │   ├── DonorEligibilityHelper.java     # Evaluasi kelayakan donor (7 kriteria)
│   │   ├── Donor.java                      # Model data pendonor
│   │   ├── DonorApplicant.java             # Model data pelamar donor
│   │   └── DemoSessionManager.java         # Session management demo
│   │
│   └── 🎨 Custom Views
│       ├── DottedWaveformView.java          # Visualisasi waveform voice note
│       └── CircularVideoProgressView.java   # Progress ring video message
│
└── res/
    ├── layout/                             # 40+ layout XML
    ├── drawable/                           # Shapes, backgrounds, icons
    ├── values/                             # Colors, strings, themes
    └── anim/                               # Slide transitions
```

---

## 🗄️ Struktur Firebase Realtime Database

```
/
├── Users/
│   └── {uid}/
│       ├── name, email, role (DONOR | HOSPITAL)
│       ├── bloodType, height, weight, age
│       ├── totalDonation, lastDonationDate
│       ├── isVerified, addressCity
│       ├── stock/          # (RS) stok darah per golongan
│       └── stock_status/   # (RS) toggle penerimaan per golongan
│
├── emergency_requests/
│   └── {requestId}/
│       ├── hospitalId, hospitalName
│       ├── bloodType, bagsNeeded, message
│       ├── urgency (HIGH|MID|LOW), urgencyLabel, urgencyLevel, isEmergency
│       ├── status (ACTIVE | FULFILLED)
│       ├── timestamp, donorOnWayCount
│       └── ...
│
├── applicants/
│   └── {requestId}/
│       └── {donorUid}/
│           ├── donorName, bloodType, height, weight, totalDonation
│           ├── status (PENDING→APPROVED→ARRIVED→DONATING→COMPLETED|NOT_ELIGIBLE)
│           ├── applyTime, arriveTime, completedAt
│           └── ...
│
├── checkins/
│   └── {donorUid}/
│       ├── hospitalId, hospitalName, requestId
│       ├── status, arriveTime, arrivedAt
│       └── ...
│
├── checkupResults/
│   └── {donorUid}/
│       └── {timestamp}/
│           ├── systolic, diastolic, hemoglobin, weight
│           ├── eligible (true | false), notes
│           └── checkedAt, checkedAtStr
│
├── donorHistory/
│   └── {donorUid}/
│       └── {pushId}/
│           ├── hospitalName, bloodType, date
│           ├── arriveTime, requestId, timestamp
│           └── ...
│
├── chats/
│   └── {uid1}_{uid2}/
│       ├── hospitalId, donorId, hospitalName, donorName, requestId
│       ├── meta/
│       │   ├── lastMessage  ← 🔒 AES-128 encrypted
│       │   └── lastTimestamp
│       └── messages/
│           └── {timestamp}/
│               ├── senderId, type (text|audio|video|image|document)
│               ├── text     ← 🔒 AES-128 encrypted
│               ├── mediaBase64, fileExt, durationSec
│               ├── timestamp, read, edited
│               └── ...
│
├── available_donors/
│   └── {donorUid}/
│       ├── name, bloodType, lat, lng, updatedAt
│       └── ...
│
└── normal_broadcasts/
    └── {hospitalId}/
        ├── hospitalId, timestamp, status
        └── needs/ {A+: true, B-: false, ...}
```

---

## 🚀 Cara Menjalankan

### Prasyarat
- Android Studio **Hedgehog** atau lebih baru
- JDK 11+
- Android device/emulator dengan **API 24+**
- Akun Firebase (Google)

### Langkah Setup

**1. Clone repositori**
```bash
git clone https://github.com/username/emergency-blood-donation-app.git
cd emergency-blood-donation-app
```

**2. Setup Firebase**
1. Buka [Firebase Console](https://console.firebase.google.com)
2. Buat project baru atau gunakan yang sudah ada
3. Tambahkan Android app dengan package name: `com.example.emergency_blood_donation_app`
4. Download `google-services.json` dan letakkan di folder `app/`
5. Aktifkan **Firebase Realtime Database** (mode test untuk development)
6. Aktifkan **Firebase Authentication** → Email/Password

**3. Konfigurasi Firebase Rules (opsional untuk development)**
```json
{
  "rules": {
    ".read": "auth != null",
    ".write": "auth != null"
  }
}
```

**4. Buka di Android Studio**
```
File → Open → pilih folder project
```

**5. Sync & Build**
```
File → Sync Project with Gradle Files
Build → Make Project
```

**6. Jalankan**
```
Run → Run 'app'  (atau Shift+F10)
```

---

## 📱 Screenshot Alur Aplikasi

### Pendonor
| Beranda & Feed | Detail Permintaan | Tiket QR | Checkup |
|:--------------:|:-----------------:|:--------:|:-------:|
| Feed darurat real-time dengan badge urgensi berwarna | Detail RS, golongan darah, jumlah kantong, timer | QR code unik pendonor untuk dipindai RS | Status checkup & tombol scan QR selesai |

### Rumah Sakit
| Buat Broadcast | Daftar Pendonor | Scan QR | Input Checkup |
|:--------------:|:---------------:|:-------:|:-------------:|
| Pilih urgensi, golongan darah, jumlah kantong | List pelamar dengan status real-time | Verifikasi kedatangan via QR scan | Form tekanan darah, Hb, berat badan |

---

## 🔒 Keamanan

### Enkripsi Pesan Chat
```
Key Derivation : SHA-256(roomId + APP_SECRET) → 32 bytes
Key            : byte[0..15]  (AES-128)
IV             : byte[16..31]
Algorithm      : AES/CBC/PKCS5Padding
Storage        : Base64(ciphertext) → Firebase
```
- Setiap room chat memiliki key enkripsi berbeda (derive dari `roomId`)
- Preview pesan di daftar chat (`meta.lastMessage`) juga terenkripsi
- Pesan lama yang belum terenkripsi tetap terbaca (*graceful fallback*)

### Firebase Security
- Semua operasi database memerlukan autentikasi Firebase
- Guard duplikat broadcast aktif per golongan darah
- Guard re-registration: hanya blok status APPROVED/ARRIVED/DONATING

---

## 📋 Permissions

| Permission | Keperluan |
|-----------|-----------|
| `ACCESS_FINE_LOCATION` | GPS presisi untuk peta & tracking |
| `ACCESS_COARSE_LOCATION` | GPS fallback |
| `INTERNET` | Firebase & tile peta |
| `CAMERA` | Foto, video message, scan QR |
| `RECORD_AUDIO` | Voice note |
| `FOREGROUND_SERVICE` | Tracking lokasi background |
| `FOREGROUND_SERVICE_LOCATION` | Layanan lokasi foreground |
| `POST_NOTIFICATIONS` | Notifikasi layanan background |

---

## 🩺 Kriteria Kelayakan Donor

| # | Kriteria | Nilai |
|---|---------|-------|
| 1 | Penangguhan pasca-gagal RS | 24 jam |
| 2 | Jeda antar donasi | Minimal 2 bulan |
| 3 | Berat badan | Minimal 45 kg |
| 4 | Tinggi badan | Minimal 145 cm |
| 5 | Indeks Massa Tubuh | Minimal 17.0 kg/m² |
| 6 | Rentang usia | 17–60 tahun |
| 7 | Frekuensi donasi | Maks 5× per 365 hari |

---

## 🩸 Tabel Kompatibilitas Darah

| Golongan Donor | Dapat Mendonor ke |
|:--------------:|:----------------:|
| O− | O−, O+, A−, A+, B−, B+, AB−, AB+ |
| O+ | O+, A+, B+, AB+ |
| A− | A−, A+, AB−, AB+ |
| A+ | A+, AB+ |
| B− | B−, B+, AB−, AB+ |
| B+ | B+, AB+ |
| AB− | AB−, AB+ |
| AB+ | AB+ |

---

## 👥 Tim Pengembang

Dikembangkan sebagai proyek mata kuliah **Mobile Application Development (MAD)** — Semester 4.

---

## 📄 Lisensi

```
MIT License

Copyright (c) 2024

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.
```

---

<div align="center">

**🩸 Setiap tetes darah yang Anda donorkan bisa menyelamatkan nyawa seseorang. 🩸**

</div>
