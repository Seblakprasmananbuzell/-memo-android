# Memo Android

Memo adalah aplikasi catatan sederhana dengan ikon sticky-notes pastel kuning.

## Build awal 0.1.0
- Membuat, mengedit, dan menghapus catatan.
- Penyimpanan lokal dan pencarian catatan.
- Pengaturan PIN tahap awal.
- GitHub Actions untuk build APK debug.

## Batasan keamanan
Build ini belum mengimplementasikan Android Work Profile atau isolasi aplikasi lain. PIN tahap awal disimpan sebagai preferensi lokal biasa dan **tidak boleh dianggap sebagai penyimpanan rahasia yang aman**. Memo belum dapat menghentikan aplikasi lain, memblokir notifikasinya, atau menjamin proses latar belakangnya berhenti.

Fitur isolasi memerlukan rancangan Android Enterprise / Device Policy Controller dan pengujian pada perangkat sasaran. Jangan gunakan build ini untuk mengklaim aplikasi lain sudah tersembunyi atau terisolasi.
