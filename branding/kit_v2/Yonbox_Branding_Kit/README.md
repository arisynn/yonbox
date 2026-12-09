# Yonbox — Branding Kit

Nama resmi pada semua aset: **Yonbox**.

- 01_Logo: monogram dan wordmark terpisah, lockup horizontal dan vertikal, versi terang/gelap.
- 02_App_Header: wordmark atau lockup untuk toolbar.
- 03_App_Icon: PNG berbagai ukuran, SVG sumber, adaptive foreground dan background terpisah. Foreground memakai koordinat 108×108 dan ikon di area tengah aman. Gunakan asset ini pada konfigurasi adaptive icon Android; bukan APK siap pasang.
- 04_Splash: portrait dan landscape; gunakan versi gelap/terang sesuai tema.
- 05_Loading: SVG statis dan CSS animation, dengan PNG frame statis. Animasi CSS SVG perlu browser/WebView yang mendukung; untuk native Android/Flutter animasikan path atau progress fill di runtime.
- 06_Banners: Google Play feature graphic 1024×500, GitHub social preview 1280×640, wide 1920×1080, README 1500×500.
- 07_Components: gamepad dan speed lines.
- 08_Guidelines: warna dan token.
- 09_Reference: raster monogram yang disetujui.

## SVG editing
Semua logo terdiri dari path vektor sungguhan, bukan PNG tertanam. ID utama: letter-y, letter-x, speed-swoosh, speed-line-*, gamepad-body, gamepad-dpad, gamepad-button-*, glyph-Y, glyph-o, glyph-n, glyph-b, glyph-o2, glyph-x, word-speed-*. Gunakan ID untuk animasi dan recoloring. Pada file loading, progress-fill dan loading-bar dapat ditargetkan.

## Identitas
Navy #080F32; electric blue #0554F7; putih sebagai warna netral. Gunakan wordmark sebagai artwork SVG, bukan font biasa. Wordmark diperoleh dengan tracing huruf kustom dari desain sebelumnya dan menghapus satu huruf o yang berlebih. Tidak ada file font atau lisensi font yang disertakan. Bentuk vektor adalah pendekatan tracing kontur dari raster; bukan sumber kurva asli dan mungkin memiliki perbedaan sangat kecil.

Pertahankan rasio logo, jangan stretch. Beri ruang kosong di sekeliling logo. Untuk ikon kecil, periksa keterbacaan detail gamepad. Pastikan hak penggunaan merek dan kemiripan desain dengan referensi pihak ketiga diperiksa sebelum rilis komersial.
