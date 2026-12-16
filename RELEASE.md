# PSJ Community — Release & Update

## Prinsip pembaruan
- Application ID wajib tetap `com.psj.community`.
- Setiap rilis wajib memakai keystore dan key alias yang sama.
- `versionCode` wajib selalu lebih besar daripada versi yang sudah terpasang.
- Jangan pernah menghapus data aplikasi atau meminta anggota uninstall saat pembaruan normal.

## GitHub Actions secrets yang diperlukan
Buat empat repository secrets berikut di Settings → Secrets and variables → Actions:
- `PSJ_RELEASE_KEYSTORE_BASE64`: isi file keystore JKS dalam format Base64.
- `PSJ_RELEASE_STORE_PASSWORD`: password keystore.
- `PSJ_RELEASE_KEY_ALIAS`: alias key.
- `PSJ_RELEASE_KEY_PASSWORD`: password key.

Keystore adalah identitas permanen aplikasi. Simpan salinan cadangan secara aman. Jangan unggah ke repository dan jangan kirim password/keystore melalui chat.

## Membuat rilis
1. Pastikan empat secrets signing sudah tersedia dan keystore adalah kunci permanen yang akan terus dipakai.
2. Buka Actions → Release PSJ Community APK → Run workflow.
3. Isi versionCode yang lebih tinggi, versionName, dan catatan perubahan.
4. Workflow membangun APK release bertanda tangan dan membuat GitHub Release sebagai draft.
5. Uji APK pada perangkat yang sesuai. Setelah lolos, publikasikan draft release.

## Catatan migrasi
Build sebelumnya menggunakan APK debug dari GitHub Actions. Build debug yang ditandatangani otomatis pada runner GitHub tidak menjamin kunci yang sama antar-build. Karena itu, jangan menganggap APK release pertama dapat memperbarui semua APK debug yang pernah dibagikan. Uji pemasangan terlebih dahulu. Jika tanda tangan berbeda, perpindahan pertama ke kunci release permanen mungkin memerlukan instalasi ulang satu kali dan backup data terlebih dahulu. Setelah migrasi ke release permanen, semua pembaruan berikutnya harus memakai keystore yang sama.
