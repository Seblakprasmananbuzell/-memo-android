package id.memo.notes

import android.app.Activity
import android.app.AlertDialog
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
    data class Note(val title: String, val body: String, val updated: Long)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadNotes()
        showHome()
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
            .setItems(arrayOf("Atur PIN akses", "Tentang Memo")) { _, which ->
                if (which == 0) setPinDialog() else AlertDialog.Builder(this).setTitle("Tentang Memo")
                    .setMessage("Memo adalah aplikasi catatan sederhana. Fitur profil aplikasi terkelola masih dalam tahap pengembangan.")
                    .setPositiveButton("Tutup", null).show()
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
                    prefs.edit().putString("access_pin", pin).apply()
                    Toast.makeText(this, "PIN tersimpan", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this, "PIN harus 6 digit", Toast.LENGTH_LONG).show()
            }.setNegativeButton("Batal", null).show()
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
