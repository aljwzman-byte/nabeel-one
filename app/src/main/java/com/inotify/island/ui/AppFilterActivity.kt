package com.inotify.island.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import com.inotify.island.INotifyApp
import com.inotify.island.R
import com.inotify.island.data.PrefsManager
import com.inotify.island.ui.adapter.AppFilterAdapter
import com.inotify.island.ui.adapter.InstalledAppItem
import java.util.concurrent.Executors

class AppFilterActivity : Activity() {

    private lateinit var prefs: PrefsManager
    private lateinit var adapter: AppFilterAdapter
    private lateinit var progressBar: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var etSearch: EditText
    private var allApps: List<InstalledAppItem> = emptyList()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_filter)

        prefs = PrefsManager.getInstance(this)
        val palette = UiStyle.Palette(INotifyApp.isDarkMode(this))
        UiStyle.applySystemBars(this, palette)

        findViewById<View>(R.id.rootContainer).setBackgroundColor(palette.bg)
        findViewById<TextView>(R.id.tvTitle).setTextColor(palette.textPrimary)
        findViewById<ImageButton>(R.id.btnBack).apply {
            setColorFilter(palette.textPrimary)
            setOnClickListener { finish() }
        }

        etSearch = findViewById<EditText>(R.id.etSearch).apply {
            background = UiStyle.roundRect(this@AppFilterActivity, palette.card, 14, palette.divider, 1)
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textTertiary)
        }
        progressBar = findViewById(R.id.progressBar)
        tvEmpty = findViewById<TextView>(R.id.tvEmpty).apply {
            setTextColor(palette.textSecondary)
        }

        val listView = findViewById<ListView>(R.id.listApps)
        adapter = AppFilterAdapter(this, palette, emptyList()) { app, enabled ->
            prefs.setAppAllowed(app.packageName, enabled)
        }
        listView.adapter = adapter

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filter(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        loadInstalledApps()
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun loadInstalledApps() {
        progressBar.visibility = View.VISIBLE
        executor.execute {
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolveInfos = packageManager.queryIntentActivities(mainIntent, 0)
            val loaded = resolveInfos
                .map { it.activityInfo.packageName }
                .distinct()
                .filter { it != packageName }
                .mapNotNull { pkg ->
                    runCatching {
                        val appInfo = packageManager.getApplicationInfo(pkg, 0)
                        InstalledAppItem(
                            packageName = pkg,
                            label = packageManager.getApplicationLabel(appInfo).toString(),
                            icon = packageManager.getApplicationIcon(appInfo),
                            enabled = prefs.isAppAllowed(pkg)
                        )
                    }.getOrNull()
                }
                .sortedBy { it.label.lowercase() }

            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                allApps = loaded
                progressBar.visibility = View.GONE
                filter(etSearch.text?.toString().orEmpty())
            }
        }
    }

    private fun filter(query: String) {
        val trimmed = query.trim().lowercase()
        val filtered = if (trimmed.isEmpty()) {
            allApps
        } else {
            allApps.filter {
                it.label.lowercase().contains(trimmed) ||
                    it.packageName.lowercase().contains(trimmed)
            }
        }
        adapter.submitList(filtered)
        tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }
}
