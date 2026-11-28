# Split Bill – aplikasi Android (APK)

Versi Android dari [Split Bill Struk](https://iiddon.github.io/split-bill-apps/).
Tampilan dan fitur diambil langsung dari GitHub Pages, jadi ikut update otomatis.
Yang ditambahkan aplikasi Android:

- **Kontak WhatsApp**: saran nama dan nomor saat menambah orang, dan impor banyak kontak sekaligus di Daftar teman.
- **Kirim langsung ke WhatsApp**: gambar tagihan dikirim tanpa daftar pilihan aplikasi; tombol **Tagih** langsung membuka chat teman.
- **Simpan gambar** ke Galeri (Pictures/Split Bill) dan **cadangan** ke folder Download/Split Bill.

## Memasang

1. Buka halaman **Releases** repo ini di HP Android.
2. Unduh file `split-bill-x.y.z.apk`.
3. Buka file itu. Kalau diminta, izinkan "Instal aplikasi tidak dikenal" untuk browser yang dipakai.

Data tagihan di aplikasi Android terpisah dari versi web. Pindahkan lewat **Pengaturan → Unduh cadangan** di web, lalu **Pulihkan dari file** di aplikasi.

## Cara kerja build

Setiap ada perubahan di branch `main`, GitHub Actions (`.github/workflows/build-apk.yml`):

1. membuat proyek Android dengan Capacitor,
2. memasang plugin `SplitBill` dari `android-src/` (lewat `scripts/patch_android.py`),
3. membangun APK yang ditandatangani dengan `signing/splitbill.p12`,
4. menerbitkannya di Releases dengan tag `apk-<versi>`.

Naikkan `version` di `package.json` setiap kali bagian Android berubah, supaya aplikasi memberi tahu ada APK baru.

**Secret yang dibutuhkan:** `KEYSTORE_PASSWORD` (Settings → Secrets and variables → Actions).
File keystore di repo dikunci dengan password ini; jangan pernah menulis password-nya di repo.
Kalau keystore atau password-nya hilang, APK berikutnya tidak bisa memperbarui aplikasi yang sudah terpasang (harus hapus dan pasang ulang).
