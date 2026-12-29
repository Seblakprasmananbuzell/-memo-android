package id.memo.notes

import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import android.util.Base64
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("memo_local", MODE_PRIVATE) }
    private lateinit var notesContainer: LinearLayout
    private val notes = mutableListOf<Note>()
    private val dpm by lazy { getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager }
    private val admin by lazy { ComponentName(this, MemoAdminReceiver::class.java) }
    data class Note(val title: String, val body: String, val updated: Long)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (dpm.isProfileOwnerApp(packageName)) showManagedProfileHome() else { loadNotes(); showHome() }
    }

    private fun showHome() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(16))
            setBackgroundColor(0xFFFFFBF1.toInt())
        }
        page.addView(TextView(this).apply {
            text = "Memo"; textSize = 28f; setTextColor(0xFF25231D.toInt())
        })
        page.addView(TextView(this).apply {
            text = "Catatan sederhana untuk kegiatan sehari-hari"
            textSize = 13f; setTextColor(0xFF77736A.toInt())
        })
        val search = EditText(this).apply {
            hint = "Cari catatan"; setSingleLine(true)
            setPadding(dp(14), 0, dp(14), 0)
            setBackgroundColor(0xFFFFF1C9.toInt())
        }
        page.addView(search, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(18); bottomMargin = dp(10) })
        search.addTextChangedListener(SimpleWatcher { renderNotes(it) })
        page.addView(Button(this).apply {
            text = "+ Catatan baru"; setOnClickListener { editNote(null) }
        }, LinearLayout.LayoutParams(-1, dp(48)))
        notesContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(ScrollView(this).apply { addView(notesContainer) }, LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(TextView(this).apply {
            text = "Pengaturan"; gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(8))
            setTextColor(0xFF5C5545.toInt()); setOnClickListener { showSettings() }
        })
        renderNotes()
        setContentView(page)
    }

    private fun renderNotes(filter: String = "") {
        notesContainer.removeAllViews()
        val shown = notes.filter { (it.title + " " + it.body).contains(filter, true) }.sortedByDescending { it.updated }
        if (shown.isEmpty()) notesContainer.addView(TextView(this).apply {
            text = if (filter.isBlank()) "Belum ada catatan. Tekan Catatan baru untuk mulai." else "Catatan tidak ditemukan."
            textSize = 14f; setTextColor(0xFF827D72.toInt()); setPadding(0, dp(28), 0, dp(12))
        })
        shown.forEach { note ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12))
                setBackgroundColor(0xFFFFF3C9.toInt())
            }
            card.addView(TextView(this).apply { text = note.title.ifBlank { "Tanpa judul" }; textSize = 17f; setTextColor(0xFF29271F.toInt()) })
            card.addView(TextView(this).apply {
                text = note.body; textSize = 13f; maxLines = 3; setTextColor(0xFF696456.toInt()); setPadding(0, dp(5), 0, 0)
            })
            card.setOnClickListener { editNote(note) }
            notesContainer.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }
    }

    private fun editNote(existing: Note?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), 0) }
        val title = EditText(this).apply { hint = "Judul"; setText(existing?.title ?: "") }
        val body = EditText(this).apply {
            hint = "Tulis catatan..."; minLines = 5; gravity = Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(existing?.body ?: "")
        }
        box.addView(title); box.addView(body)
        val dialog = AlertDialog.Builder(this).setTitle(if (existing == null) "Catatan baru" else "Edit catatan")
            .setView(box).setPositiveButton("Simpan") { _, _ ->
                if (existing != null) notes.remove(existing)
                notes.add(Note(title.text.toString(), body.text.toString(), System.currentTimeMillis()))
                saveNotes(); renderNotes()
            }.setNegativeButton("Batal", null)
        if (existing != null) dialog.setNeutralButton("Hapus") { _, _ -> notes.remove(existing); saveNotes(); renderNotes() }
        dialog.show()
    }

    private fun showSettings() {
        AlertDialog.Builder(this).setTitle("Pengaturan")
            .setItems(arrayOf("Siapkan ruang privat", "Atur PIN akses", "Tentang Memo")) { _, which ->
                when (which) {
                    0 -> provisionWorkProfile()
                    1 -> setPinDialog()
                    else -> AlertDialog.Builder(this).setTitle("Tentang Memo")
                        .setMessage("Aplikasi yang dikunci harus dipasang di Work Profile. Salinan aplikasi di profil pribadi tidak terpengaruh.")
                        .setPositiveButton("Tutup", null).show()
                }
            }.show()
    }

    private fun setPinDialog() {
        val input = EditText(this).apply {
            hint = "PIN 6 digit"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this).setTitle("Atur PIN akses")
            .setMessage("PIN ini merupakan persiapan fitur privat tahap berikutnya.")
            .setView(input).setPositiveButton("Simpan") { _, _ ->
                val pin = input.text.toString()
                if (pin.length == 6 && pin.all { it.isDigit() }) {
                    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                    prefs.edit().putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                        .putString("pin_hash", hashPin(pin, salt)).remove("access_pin").apply()
                    Toast.makeText(this, "PIN tersimpan.", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this, "PIN harus 6 digit", Toast.LENGTH_LONG).show()
            }.setNegativeButton("Batal", null).show()
    }


    private fun provisionWorkProfile() {
        val intent = Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE).apply {
            putExtra(DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, admin)
        }
        try { startActivityForResult(intent, 401) }
        catch (_: Exception) { Toast.makeText(this, "Perangkat tidak mendukung atau tidak mengizinkan Work Profile.", Toast.LENGTH_LONG).show() }
    }

    @Deprecated("Managed profile provisioning result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 401 && resultCode != RESULT_OK) {
            Toast.makeText(this, "Penyiapan Work Profile dibatalkan atau tidak tersedia.", Toast.LENGTH_LONG).show()
        }
    }

    private fun showManagedProfileHome() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(16))
            setBackgroundColor(0xFFFFFBF1.toInt())
        }
        page.addView(TextView(this).apply {
            text = "Ruang privat"; textSize = 26f; setTextColor(0xFF25231D.toInt())
        })
        page.addView(TextView(this).apply {
            text = "Hanya aplikasi yang dipasang di Work Profile yang dapat ditangguhkan. Salinan di profil pribadi tetap berjalan."
            textSize = 14f; setTextColor(0xFF6B665C.toInt())
        })
        page.addView(Button(this).apply { text = "Atur PIN ruang privat"; setOnClickListener { setPinDialog() } },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(14) })
        page.addView(Button(this).apply { text = "Kunci aplikasi terpilih"; setOnClickListener { suspendSelectedApps() } },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        page.addView(Button(this).apply { text = "Buka aplikasi (perlu PIN)"; setOnClickListener { unlockAppsDialog() } },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        page.addView(TextView(this).apply {
            text = "Aplikasi di Work Profile"; textSize = 18f; setTextColor(0xFF25231D.toInt())
            setPadding(0, dp(18), 0, dp(8))
        })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val selected = prefs.getStringSet("selected_packages", emptySet())?.toMutableSet() ?: mutableSetOf()
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
            .mapNotNull { it.activityInfo?.applicationInfo }
            .filter { it.packageName != packageName }
            .distinctBy { it.packageName }
            .sortedBy { packageManager.getApplicationLabel(it).toString().lowercase() }
        if (apps.isEmpty()) list.addView(TextView(this).apply {
            text = "Belum ada aplikasi lain. Pasang aplikasi melalui Play Store di profil kerja."
        })
        apps.forEach { app ->
            list.addView(CheckBox(this).apply {
                text = packageManager.getApplicationLabel(app).toString()
                isChecked = selected.contains(app.packageName)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selected.add(app.packageName) else selected.remove(app.packageName)
                    prefs.edit().putStringSet("selected_packages", selected.toSet()).apply()
                }
            })
        }
        setContentView(page)
    }

    private fun suspendSelectedApps() {
        val selected = prefs.getStringSet("selected_packages", emptySet())?.toTypedArray() ?: emptyArray()
        if (selected.isEmpty()) { Toast.makeText(this, "Pilih minimal satu aplikasi.", Toast.LENGTH_SHORT).show(); return }
        try {
            val failed = dpm.setPackagesSuspended(admin, selected, true)
            prefs.edit().putStringSet("suspended_packages", selected.filterNot { failed.contains(it) }.toSet()).apply()
            Toast.makeText(this, "Berhasil menangguhkan ${selected.size - failed.size} aplikasi. Gagal: ${failed.size}.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal menangguhkan aplikasi: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun unlockAppsDialog() {
        val input = EditText(this).apply {
            hint = "PIN 6 digit"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this).setTitle("Buka ruang privat").setView(input)
            .setPositiveButton("Buka") { _, _ ->
                if (!verifyPin(input.text.toString())) {
                    Toast.makeText(this, "PIN salah atau belum diatur.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val locked = prefs.getStringSet("suspended_packages", emptySet())?.toTypedArray() ?: emptyArray()
                try {
                    val failed = dpm.setPackagesSuspended(admin, locked, false)
                    prefs.edit().remove("suspended_packages").apply()
                    Toast.makeText(this, "Perintah buka dikirim. Gagal: ${failed.size}.", Toast.LENGTH_LONG).show()
                    showManagedProfileHome()
                } catch (e: Exception) {
                    Toast.makeText(this, "Gagal membuka aplikasi: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }.setNegativeButton("Batal", null).show()
    }

    private fun hashPin(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120000, 256)
        return try {
            Base64.encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded, Base64.NO_WRAP)
        } finally { spec.clearPassword() }
    }

    private fun verifyPin(pin: String): Boolean {
        if (pin.length != 6 || !pin.all { it.isDigit() }) return false
        val saltText = prefs.getString("pin_salt", null) ?: return false
        val expected = prefs.getString("pin_hash", null) ?: return false
        return hashPin(pin, Base64.decode(saltText, Base64.NO_WRAP)) == expected
    }

    private fun loadNotes() {
        try {
            val arr = JSONArray(prefs.getString("notes", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                notes.add(Note(o.optString("title"), o.optString("body"), o.optLong("updated")))
            }
        } catch (_: Exception) { }
    }

    private fun saveNotes() {
        val arr = JSONArray()
        notes.forEach { arr.put(JSONObject().put("title", it.title).put("body", it.body).put("updated", it.updated)) }
        prefs.edit().putString("notes", arr.toString()).apply()
    }
}

private class SimpleWatcher(val changed: (String) -> Unit) : android.text.TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { changed(s?.toString() ?: "") }
    override fun afterTextChanged(s: android.text.Editable?) {}
}
