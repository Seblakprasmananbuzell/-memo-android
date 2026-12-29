# Memo Android

Memo adalah aplikasi catatan sederhana dengan fondasi Android Managed Work Profile.

## Fitur dasar
- Membuat, mengedit, menghapus, mencari, dan menyimpan catatan lokal.
- Pengaturan PIN awal (versi lama menyimpan PIN secara lokal dan tidak boleh dianggap aman).

## Batasan keamanan
Memo belum dapat menghentikan aplikasi yang terpasang di profil pribadi. Implementasi Work Profile membutuhkan DPC yang diprovisikan sebagai Profile Owner, dan hanya dapat menangguhkan salinan aplikasi di dalam profil kerja. Pengguna perlu memasang aplikasi target di Work Profile. Build debug bukan rilis produksi.
