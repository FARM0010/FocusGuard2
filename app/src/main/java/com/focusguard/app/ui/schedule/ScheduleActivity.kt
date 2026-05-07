package com.focusguard.app.ui.schedule

import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.*
import com.focusguard.app.R
import com.focusguard.app.data.db.AppDatabase
import com.focusguard.app.data.model.LockMode
import com.focusguard.app.data.model.Schedule
import com.focusguard.app.ui.blocklist.AppBlocklistActivity
import com.focusguard.app.util.DateUtil
import com.focusguard.app.util.JsonUtil
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ScheduleActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase
    private lateinit var adapter: ScheduleAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_schedule)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = "ตารางเวลา"

        db = AppDatabase.get(this)

        adapter = ScheduleAdapter(
            onDelete = { deleteSchedule(it) },
            onToggle = { s, enabled -> toggleSchedule(s, enabled) },
            onEditApps = { schedule ->
                // ไปหน้าเลือกแอป
                startActivity(Intent(this, AppBlocklistActivity::class.java).apply {
                    putExtra(AppBlocklistActivity.EXTRA_SCHEDULE_ID, schedule.id)
                })
            }
        )

        findViewById<RecyclerView>(R.id.rvSchedules).apply {
            layoutManager = LinearLayoutManager(this@ScheduleActivity)
            adapter = this@ScheduleActivity.adapter
        }

        lifecycleScope.launch {
            db.scheduleDao().getAllFlow().collectLatest { adapter.submitList(it) }
        }

        findViewById<com.google.android.material.floatingactionbutton.FloatingActionButton>(
            R.id.fabAdd
        ).setOnClickListener { showAddDialog() }
    }

    private fun showAddDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_add_schedule, null)
        val etLabel = view.findViewById<EditText>(R.id.etLabel)
        val tvStart = view.findViewById<TextView>(R.id.tvStart)
        val tvEnd = view.findViewById<TextView>(R.id.tvEnd)

        var sH = 9; var sM = 0; var eH = 21; var eM = 0
        tvStart.text = DateUtil.formatHHMM(sH, sM)
        tvEnd.text = DateUtil.formatHHMM(eH, eM)

        view.findViewById<Button>(R.id.btnPickStart).setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                sH = h; sM = m; tvStart.text = DateUtil.formatHHMM(h, m)
            }, sH, sM, true).show()
        }
        view.findViewById<Button>(R.id.btnPickEnd).setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                eH = h; eM = m; tvEnd.text = DateUtil.formatHHMM(h, m)
            }, eH, eM, true).show()
        }

        AlertDialog.Builder(this)
            .setTitle("เพิ่มช่วงเวลาทำงาน")
            .setView(view)
            .setPositiveButton("บันทึก") { _, _ ->
                val label = etLabel.text.toString().ifBlank { "ช่วงทำงาน" }
                lifecycleScope.launch {
                    val id = db.scheduleDao().insert(Schedule(
                        label = label,
                        startHour = sH, startMinute = sM,
                        endHour = eH, endMinute = eM
                    ))
                    // พาไปเลือกแอปต่อเลย
                    startActivity(Intent(this@ScheduleActivity, AppBlocklistActivity::class.java).apply {
                        putExtra(AppBlocklistActivity.EXTRA_SCHEDULE_ID, id.toInt())
                    })
                }
            }
            .setNegativeButton("ยกเลิก", null)
            .show()
    }

    private fun deleteSchedule(s: Schedule) {
        AlertDialog.Builder(this)
            .setTitle("ลบ \"${s.label}\"?")
            .setPositiveButton("ลบ") { _, _ ->
                lifecycleScope.launch { db.scheduleDao().delete(s) }
            }
            .setNegativeButton("ยกเลิก", null)
            .show()
    }

    private fun toggleSchedule(s: Schedule, enabled: Boolean) {
        lifecycleScope.launch { db.scheduleDao().update(s.copy(isEnabled = enabled)) }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) finish()
        return super.onOptionsItemSelected(item)
    }
}

// ==================== Adapter ====================
class ScheduleAdapter(
    private val onDelete: (Schedule) -> Unit,
    private val onToggle: (Schedule, Boolean) -> Unit,
    private val onEditApps: (Schedule) -> Unit
) : RecyclerView.Adapter<ScheduleAdapter.VH>() {

    private var list = listOf<Schedule>()
    fun submitList(l: List<Schedule>) { list = l; notifyDataSetChanged() }

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val tvLabel: TextView = v.findViewById(R.id.tvLabel)
        val tvTime: TextView = v.findViewById(R.id.tvTime)
        val tvMode: TextView = v.findViewById(R.id.tvMode)
        val tvApps: TextView = v.findViewById(R.id.tvAppsCount)
        val sw: Switch = v.findViewById(R.id.swEnabled)
        val btnApps: Button = v.findViewById(R.id.btnEditApps)
        val btnDel: ImageButton = v.findViewById(R.id.btnDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_schedule, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val s = list[position]
        holder.tvLabel.text = s.label
        holder.tvTime.text = "${DateUtil.formatHHMM(s.startHour, s.startMinute)} – ${DateUtil.formatHHMM(s.endHour, s.endMinute)}"

        val selected = JsonUtil.fromJson(s.selectedApps)
        holder.tvMode.text = if (s.lockMode == LockMode.BLACKLIST) "โหมด: บล็อคเฉพาะ 🚫" else "โหมด: อนุญาตเฉพาะ ✅"
        holder.tvApps.text = "${selected.size} แอปที่เลือก"

        holder.sw.setOnCheckedChangeListener(null)
        holder.sw.isChecked = s.isEnabled
        holder.sw.setOnCheckedChangeListener { _, c -> onToggle(s, c) }

        holder.btnApps.setOnClickListener { onEditApps(s) }
        holder.btnDel.setOnClickListener { onDelete(s) }
    }

    override fun getItemCount() = list.size
}
