package com.focusguard.app.ui.stats

import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.*
import com.focusguard.app.R
import com.focusguard.app.data.db.AppDatabase
import com.focusguard.app.data.model.DailyStat
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class StatsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_stats)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = "สถิติ 14 วัน 📊"

        val db = AppDatabase.get(this)
        val adapter = StatAdapter()

        findViewById<RecyclerView>(R.id.rvStats).apply {
            layoutManager = LinearLayoutManager(this@StatsActivity)
            this.adapter = adapter
        }

        lifecycleScope.launch {
            db.dailyStatDao().getLast14Days().collectLatest { stats ->
                adapter.submitList(stats)
                val totalFocus = stats.sumOf { it.focusMinutes }
                val totalLocks = stats.sumOf { it.lockCount }
                findViewById<TextView>(R.id.tvSummary).text =
                    "14 วัน: โฟกัส ${totalFocus/60}ชม.${totalFocus%60}นาที  |  ถูกล็อค $totalLocks ครั้ง"
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) finish()
        return super.onOptionsItemSelected(item)
    }
}

class StatAdapter : RecyclerView.Adapter<StatAdapter.VH>() {
    private var list = listOf<DailyStat>()
    fun submitList(l: List<DailyStat>) { list = l; notifyDataSetChanged() }

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val tvDate: TextView = v.findViewById(R.id.tvDate)
        val tvFocus: TextView = v.findViewById(R.id.tvFocus)
        val tvLocks: TextView = v.findViewById(R.id.tvLocks)
        val pb: ProgressBar = v.findViewById(R.id.pb)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_stat, parent, false))

    override fun onBindViewHolder(holder: VH, pos: Int) {
        val s = list[pos]
        holder.tvDate.text = s.date
        holder.tvFocus.text = "🎯 ${s.focusMinutes/60}ชม.${s.focusMinutes%60}นาที"
        holder.tvLocks.text = "🔒 ถูกล็อค ${s.lockCount} ครั้ง"
        holder.pb.progress = ((s.focusMinutes / 180f) * 100).toInt().coerceAtMost(100)
    }

    override fun getItemCount() = list.size
}
