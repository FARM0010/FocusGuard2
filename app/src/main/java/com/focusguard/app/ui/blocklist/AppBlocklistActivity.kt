package com.focusguard.app.ui.blocklist

import android.content.Context
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.*
import com.focusguard.app.R
import com.focusguard.app.data.db.AppDatabase
import com.focusguard.app.data.model.AppInfo
import com.focusguard.app.data.model.LockMode
import com.focusguard.app.util.AppListHelper
import com.focusguard.app.util.JsonUtil
import kotlinx.coroutines.*

class AppBlocklistActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase
    private lateinit var adapter: AppAdapter
    private var scheduleId: Int = -1
    private var lockMode: LockMode = LockMode.BLACKLIST
    private var allApps = listOf<AppInfo>()

    companion object {
        const val EXTRA_SCHEDULE_ID = "schedule_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_blocklist)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        db = AppDatabase.get(this)
        scheduleId = intent.getIntExtra(EXTRA_SCHEDULE_ID, -1)

        setupModeToggle()
        setupRecyclerView()
        setupSearch()
        loadApps()
    }

    private fun setupModeToggle() {
        val rgMode = findViewById<RadioGroup>(R.id.rgLockMode)
        val tvModeDesc = findViewById<TextView>(R.id.tvModeDescription)

        rgMode.setOnCheckedChangeListener { _, checkedId ->
            lockMode = when (checkedId) {
                R.id.rbBlacklist -> {
                    tvModeDesc.text = "🚫 โหมดบล็อคเฉพาะ: บล็อคเฉพาะแอปที่ติ๊กเลือก"
                    LockMode.BLACKLIST
                }
                R.id.rbWhitelist -> {
                    tvModeDesc.text = "✅ โหมดอนุญาต: บล็อคทุกแอปยกเว้นที่ติ๊กเลือก"
                    LockMode.WHITELIST
                }
                else -> lockMode
            }
        }
        // Default = BLACKLIST
        rgMode.check(R.id.rbBlacklist)
    }

    private fun setupRecyclerView() {
        adapter = AppAdapter { pkg, isChecked ->
            allApps.find { it.packageName == pkg }?.isSelected = isChecked
            updateSaveButton()
        }
        findViewById<RecyclerView>(R.id.rvApps).apply {
            layoutManager = LinearLayoutManager(this@AppBlocklistActivity)
            adapter = this@AppBlocklistActivity.adapter
            setHasFixedSize(true)
        }
    }

    private fun setupSearch() {
        val searchView = findViewById<SearchView>(R.id.searchView)
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?) = false
            override fun onQueryTextChange(newText: String?): Boolean {
                val filtered = if (newText.isNullOrBlank()) allApps
                else allApps.filter {
                    it.appName.contains(newText, ignoreCase = true) ||
                    it.packageName.contains(newText, ignoreCase = true)
                }
                adapter.submitList(filtered)
                return true
            }
        })
    }

    private fun loadApps() {
        val tvLoading = findViewById<TextView>(R.id.tvLoading)
        tvLoading.visibility = View.VISIBLE

        lifecycleScope.launch {
            // โหลดรายชื่อแอปที่ selected ไว้แล้ว
            val schedule = if (scheduleId != -1) db.scheduleDao().getById(scheduleId) else null
            val selectedPkgs = JsonUtil.fromJson(schedule?.selectedApps ?: "[]").toSet()
            if (schedule != null) lockMode = schedule.lockMode

            // โหลดรายชื่อแอปทั้งหมดบนเครื่อง (ทำบน IO thread)
            val apps = withContext(Dispatchers.IO) {
                AppListHelper.getInstalledApps(this@AppBlocklistActivity).map { app ->
                    app.copy(isSelected = selectedPkgs.contains(app.packageName))
                }
            }

            allApps = apps
            tvLoading.visibility = View.GONE
            adapter.submitList(apps)
            updateSaveButton()

            // ตั้งค่า mode toggle ให้ตรงกับ schedule ที่มีอยู่
            val rgMode = findViewById<RadioGroup>(R.id.rgLockMode)
            rgMode.check(if (lockMode == LockMode.BLACKLIST) R.id.rbBlacklist else R.id.rbWhitelist)
        }
    }

    private fun updateSaveButton() {
        val count = allApps.count { it.isSelected }
        findViewById<Button>(R.id.btnSave).text = "บันทึก ($count แอปที่เลือก)"
    }

    fun onSaveClick(view: View) {
        val selectedPkgs = allApps.filter { it.isSelected }.map { it.packageName }
        val json = JsonUtil.toJson(selectedPkgs)

        lifecycleScope.launch {
            val schedule = db.scheduleDao().getById(scheduleId) ?: return@launch
            db.scheduleDao().update(schedule.copy(
                selectedApps = json,
                lockMode = lockMode
            ))
            withContext(Dispatchers.Main) {
                Toast.makeText(this@AppBlocklistActivity,
                    "บันทึกแล้ว! บล็อค ${selectedPkgs.size} แอป", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) finish()
        return super.onOptionsItemSelected(item)
    }
}

// ==================== Adapter ====================
class AppAdapter(
    private val onCheck: (String, Boolean) -> Unit
) : RecyclerView.Adapter<AppAdapter.VH>() {

    private var list = listOf<AppInfo>()

    fun submitList(newList: List<AppInfo>) {
        list = newList
        notifyDataSetChanged()
    }

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.ivAppIcon)
        val name: TextView = v.findViewById(R.id.tvAppName)
        val pkg: TextView = v.findViewById(R.id.tvPackageName)
        val check: CheckBox = v.findViewById(R.id.cbSelected)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val app = list[position]
        holder.icon.setImageDrawable(app.icon)
        holder.name.text = app.appName
        holder.pkg.text = app.packageName

        // ป้องกัน listener ยิงซ้ำตอน rebind
        holder.check.setOnCheckedChangeListener(null)
        holder.check.isChecked = app.isSelected
        holder.check.setOnCheckedChangeListener { _, isChecked ->
            app.isSelected = isChecked
            onCheck(app.packageName, isChecked)
        }

        holder.itemView.setOnClickListener {
            holder.check.isChecked = !holder.check.isChecked
        }
    }

    override fun getItemCount() = list.size
}
