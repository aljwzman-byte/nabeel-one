package com.inotify.island.ui

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.ListView
import android.widget.TextView
import com.inotify.island.INotifyApp
import com.inotify.island.R
import com.inotify.island.data.NotificationItem
import com.inotify.island.data.NotificationRepository
import com.inotify.island.data.PrefsManager
import com.inotify.island.ui.adapter.RecentNotificationAdapter

class RecentActivity : Activity() {

    private lateinit var adapter: RecentNotificationAdapter
    private lateinit var tvEmpty: TextView
    private lateinit var btnClearAll: TextView

    private val repoListener: (List<NotificationItem>) -> Unit = { list ->
        runOnUiThread {
            adapter.submitList(list)
            tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
            btnClearAll.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_recent)

        val prefs = PrefsManager.getInstance(this)
        val palette = UiStyle.Palette(INotifyApp.isDarkMode(this))
        UiStyle.applySystemBars(this, palette)

        findViewById<View>(R.id.rootContainer).setBackgroundColor(palette.bg)
        findViewById<TextView>(R.id.tvTitle).setTextColor(palette.textPrimary)
        findViewById<ImageButton>(R.id.btnBack).apply {
            setColorFilter(palette.textPrimary)
            setOnClickListener { finish() }
        }

        btnClearAll = findViewById<TextView>(R.id.btnClearAll).apply {
            setTextColor(palette.red)
            setOnClickListener { NotificationRepository.clear() }
        }
        tvEmpty = findViewById<TextView>(R.id.tvEmpty).apply {
            setTextColor(palette.textSecondary)
        }

        val listView = findViewById<ListView>(R.id.listRecent)
        adapter = RecentNotificationAdapter(this, palette, prefs.privacyMode, emptyList())
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            runCatching { adapter.getItem(position).contentIntent?.send() }
        }

        NotificationRepository.addListener(repoListener)
    }

    override fun onDestroy() {
        NotificationRepository.removeListener(repoListener)
        super.onDestroy()
    }
}
