package com.inotify.island.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.inotify.island.INotifyApp
import com.inotify.island.R
import com.inotify.island.audio.SoundEngine
import com.inotify.island.data.NotificationItem
import com.inotify.island.data.NotificationRepository
import com.inotify.island.data.PrefsManager
import com.inotify.island.service.IosOverlayService
import com.inotify.island.util.PermissionHelper

/**
 * Pure native Android SDK iOS-style dashboard for نبيل ون (Nabeel One).
 * Zero AppCompat/Material dependencies — tiny APK, instant startup, live Dark/Light switching.
 */
class MainActivity : Activity() {

    private lateinit var prefs: PrefsManager
    private lateinit var palette: UiStyle.Palette
    private var rootScroll: ScrollView? = null

    private var tvHeroStatus: TextView? = null
    private var previewIslandPill: View? = null
    private var previewGlassBanner: View? = null
    private var tvPreviewBody: TextView? = null
    private var badgePermListener: TextView? = null
    private var badgePermOverlay: TextView? = null
    private var badgePermPost: TextView? = null
    private var badgePermBattery: TextView? = null
    private var tvRecentSubtitle: TextView? = null

    private val repoListener: (List<NotificationItem>) -> Unit = { list ->
        runOnUiThread { updateRecentSubtitle(list.size) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PrefsManager.getInstance(this)
        buildUi()
        NotificationRepository.addListener(repoListener)
    }

    override fun onResume() {
        super.onResume()
        updatePermissionStates()
        if (prefs.serviceEnabled && PermissionHelper.canDrawOverlays(this)) {
            IosOverlayService.start(this)
        }
    }

    override fun onDestroy() {
        NotificationRepository.removeListener(repoListener)
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_POST_NOTIF) {
            updatePermissionStates()
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, R.string.perm_granted, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun buildUi() {
        palette = UiStyle.Palette(INotifyApp.isDarkMode(this))
        UiStyle.applySystemBars(this, palette)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(palette.bg)
            isFillViewport = true
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padH = dp(16)
            setPadding(padH, dp(20), padH, dp(36))
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), 0)
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(label(getString(R.string.app_name), 30f, palette.textPrimary, bold = true))
        titleCol.addView(label(getString(R.string.app_subtitle), 13f, palette.textSecondary).apply {
            setPadding(0, dp(2), 0, 0)
        })
        val masterSwitch = Switch(this).apply {
            isChecked = prefs.serviceEnabled
            setOnCheckedChangeListener { _, checked ->
                prefs.serviceEnabled = checked
                if (checked) {
                    if (PermissionHelper.canDrawOverlays(this@MainActivity)) {
                        IosOverlayService.start(this@MainActivity)
                    } else {
                        Toast.makeText(this@MainActivity, R.string.toast_grant_overlay_first, Toast.LENGTH_SHORT).show()
                    }
                } else {
                    IosOverlayService.stop(this@MainActivity)
                }
                updatePreviewCard()
            }
        }
        header.addView(titleCol)
        header.addView(masterSwitch)
        container.addView(header)

        // Hero Preview Card
        container.addView(buildHeroPreviewCard(), topMargin(16))

        // Instant Test Section
        container.addView(sectionHeader(getString(R.string.section_test)))
        val testRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        testRow1.addView(actionPill(getString(R.string.test_banner), filled = true) {
            launchPreview(IosOverlayService.ACTION_PREVIEW_BANNER)
        }, weightLp(endDp = 6))
        testRow1.addView(actionPill(getString(R.string.test_island), filled = true) {
            launchPreview(IosOverlayService.ACTION_PREVIEW_ISLAND)
        }, weightLp(startDp = 6))
        container.addView(testRow1)

        val testRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        testRow2.addView(actionPill(getString(R.string.test_call), filled = false) {
            launchPreview(IosOverlayService.ACTION_PREVIEW_CALL)
        }, weightLp(endDp = 6))
        testRow2.addView(actionPill(getString(R.string.test_media), filled = false) {
            launchPreview(IosOverlayService.ACTION_PREVIEW_MEDIA)
        }, weightLp(startDp = 6))
        container.addView(testRow2, topMargin(8))

        // Permissions Section
        container.addView(sectionHeader(getString(R.string.section_permissions)))
        val permCard = iosCard()
        val (listenerRow, listenerBadge) = permissionRow(
            getString(R.string.perm_listener_title),
            getString(R.string.perm_listener_desc)
        ) { runCatching { startActivity(PermissionHelper.notificationListenerIntent()) } }
        badgePermListener = listenerBadge
        permCard.addView(listenerRow)
        permCard.addView(divider())

        val (overlayRow, overlayBadge) = permissionRow(
            getString(R.string.perm_overlay_title),
            getString(R.string.perm_overlay_desc)
        ) { runCatching { startActivity(PermissionHelper.overlayPermissionIntent(this)) } }
        badgePermOverlay = overlayBadge
        permCard.addView(overlayRow)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permCard.addView(divider())
            val (postRow, postBadge) = permissionRow(
                getString(R.string.perm_post_title),
                getString(R.string.perm_post_desc)
            ) { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_POST_NOTIF) }
            badgePermPost = postBadge
            permCard.addView(postRow)
        }

        permCard.addView(divider())
        val (batRow, batBadge) = permissionRow(
            getString(R.string.perm_battery_title),
            getString(R.string.perm_battery_desc)
        ) { runCatching { startActivity(PermissionHelper.batteryOptimizationIntent(this)) } }
        badgePermBattery = batBadge
        permCard.addView(batRow)
        container.addView(permCard)

        // Appearance Section
        container.addView(sectionHeader(getString(R.string.section_appearance)))
        val styleCard = iosCard().apply { setPadding(dp(14), dp(14), dp(14), dp(14)) }
        styleCard.addView(
            segmentedControl(
                options = listOf(
                    PrefsManager.STYLE_BANNER to getString(R.string.style_banner),
                    PrefsManager.STYLE_ISLAND to getString(R.string.style_island),
                    PrefsManager.STYLE_BOTH to getString(R.string.style_both)
                ),
                selected = prefs.displayStyle
            ) { chosen ->
                prefs.displayStyle = chosen
                updatePreviewCard()
                IosOverlayService.refreshSettings(this)
            }
        )
        styleCard.addView(
            segmentedControl(
                options = listOf(
                    PrefsManager.THEME_SYSTEM to getString(R.string.theme_system),
                    PrefsManager.THEME_LIGHT to getString(R.string.theme_light),
                    PrefsManager.THEME_DARK to getString(R.string.theme_dark)
                ),
                selected = prefs.themeMode
            ) { chosen ->
                if (prefs.themeMode != chosen) {
                    prefs.themeMode = chosen
                    buildUi() // Live instant theme switch!
                }
            },
            topMargin(12)
        )
        container.addView(styleCard)

        // Sound Section
        container.addView(sectionHeader(getString(R.string.section_sound)))
        val soundCard = iosCard().apply { setPadding(dp(14), dp(14), dp(14), dp(14)) }
        val sounds = listOf(
            PrefsManager.SOUND_TRI_TONE to getString(R.string.sound_tri_tone),
            PrefsManager.SOUND_NOTE to getString(R.string.sound_note),
            PrefsManager.SOUND_AURORA to getString(R.string.sound_aurora),
            PrefsManager.SOUND_BOUNCE to getString(R.string.sound_bounce),
            PrefsManager.SOUND_SILENT to getString(R.string.sound_silent)
        )
        soundCard.addView(buildSoundSelector(sounds))
        soundCard.addView(divider(), topMargin(12))
        soundCard.addView(
            toggleRow(getString(R.string.label_vibration), null, prefs.vibrationEnabled) { checked ->
                prefs.vibrationEnabled = checked
                if (checked) SoundEngine.triggerHaptic(this)
            },
            topMargin(4)
        )
        container.addView(soundCard)

        // Behavior Section
        container.addView(sectionHeader(getString(R.string.section_behavior)))
        val behaviorCard = iosCard().apply { setPadding(dp(14), dp(14), dp(14), dp(14)) }
        behaviorCard.addView(
            sliderRow(
                title = getString(R.string.label_duration),
                min = 2,
                max = 10,
                current = (prefs.displayDurationMs / 1000L).toInt().coerceIn(2, 10),
                formatter = { getString(R.string.value_seconds, it) }
            ) { prefs.displayDurationMs = it * 1000L }
        )
        behaviorCard.addView(
            sliderRow(
                title = getString(R.string.label_top_offset),
                min = 0,
                max = 48,
                current = prefs.topOffsetDp.coerceIn(0, 48),
                formatter = { getString(R.string.value_dp, it) }
            ) {
                prefs.topOffsetDp = it
                IosOverlayService.refreshSettings(this)
            },
            topMargin(10)
        )
        behaviorCard.addView(
            sliderRow(
                title = getString(R.string.label_opacity),
                min = 55,
                max = 98,
                current = prefs.glassOpacity.coerceIn(55, 98),
                formatter = { getString(R.string.value_percent, it) }
            ) { prefs.glassOpacity = it },
            topMargin(10)
        )
        behaviorCard.addView(divider(), topMargin(10))
        behaviorCard.addView(
            toggleRow(
                getString(R.string.label_island_always),
                getString(R.string.desc_island_always),
                prefs.islandAlwaysVisible
            ) {
                prefs.islandAlwaysVisible = it
                IosOverlayService.refreshSettings(this)
            }
        )
        behaviorCard.addView(divider())
        behaviorCard.addView(
            toggleRow(
                getString(R.string.label_privacy),
                getString(R.string.desc_privacy),
                prefs.privacyMode
            ) {
                prefs.privacyMode = it
                updatePreviewCard()
            }
        )
        behaviorCard.addView(divider())
        behaviorCard.addView(
            toggleRow(
                getString(R.string.label_sync_dismiss),
                getString(R.string.desc_sync_dismiss),
                prefs.syncDismiss
            ) { prefs.syncDismiss = it }
        )
        container.addView(behaviorCard)

        // Tools Section
        container.addView(sectionHeader(getString(R.string.section_tools)))
        val toolsCard = iosCard()
        toolsCard.addView(navRow(
            getString(R.string.title_app_filter),
            getString(R.string.desc_app_filter)
        ) { startActivity(Intent(this, AppFilterActivity::class.java)) }.first)
        toolsCard.addView(divider())
        val (recentRow, recentSub) = navRow(
            getString(R.string.title_recent_notifications),
            getString(R.string.recent_empty_subtitle)
        ) { startActivity(Intent(this, RecentActivity::class.java)) }
        tvRecentSubtitle = recentSub
        toolsCard.addView(recentRow)
        container.addView(toolsCard)

        // Footer
        container.addView(label(getString(R.string.footer_note), 11.5f, palette.textTertiary).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(20), dp(12), 0)
        })

        scroll.addView(container)
        rootScroll = scroll
        setContentView(scroll)

        updatePermissionStates()
        updateRecentSubtitle(NotificationRepository.count())
    }

    private fun buildHeroPreviewCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#0A84FF"), Color.parseColor("#5E5CE6"), Color.parseColor("#FF375F"))
            ).apply { cornerRadius = dp(28).toFloat() }
            elevation = dp(6).toFloat()
            setPadding(dp(16), dp(14), dp(16), dp(18))
        }

        // Dynamic Island preview pill
        val island = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiStyle.roundRect(this@MainActivity, Color.parseColor("#050507"), 22, Color.parseColor("#38FFFFFF"), 1)
            setPadding(dp(12), 0, dp(12), 0)
            layoutParams = LinearLayout.LayoutParams(dp(170), dp(34)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }
        island.addView(View(this).apply {
            background = UiStyle.roundRect(this@MainActivity, Color.parseColor("#0A84FF"), 6)
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8))
        })
        island.addView(label(getString(R.string.preview_island_label), 11.5f, Color.WHITE, bold = true).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        island.addView(View(this).apply {
            background = UiStyle.roundRect(this@MainActivity, Color.parseColor("#30D158"), 6)
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8))
        })
        previewIslandPill = island
        card.addView(island)

        // Glass banner preview
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiStyle.roundRect(this@MainActivity, palette.previewGlassBg, 22, palette.previewGlassStroke, 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        banner.addView(ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
        })
        val bCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10)
            }
        }
        val bMeta = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bMeta.addView(label(getString(R.string.preview_banner_app), 11f, palette.textTertiary, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        bMeta.addView(label(getString(R.string.preview_banner_time), 11f, palette.textTertiary))
        bCol.addView(bMeta)
        bCol.addView(label(getString(R.string.preview_banner_title), 14f, palette.textPrimary, bold = true))
        val bBody = label(getString(R.string.preview_banner_body), 12f, palette.textSecondary).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        tvPreviewBody = bBody
        bCol.addView(bBody)
        banner.addView(bCol)
        previewGlassBanner = banner
        card.addView(banner, topMargin(14))

        val status = label(getString(R.string.status_needs_setup), 12f, Color.parseColor("#EEFFFFFF"), bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        }
        tvHeroStatus = status
        card.addView(status)
        return card
    }

    private fun buildSoundSelector(sounds: List<Pair<String, String>>): View {
        val wrapper = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val buttons = mutableListOf<Pair<String, TextView>>()

        fun refresh() {
            for ((preset, tv) in buttons) {
                val active = prefs.soundPreset == preset
                tv.background = UiStyle.roundRect(
                    this,
                    if (active) palette.blue else palette.pillTrack,
                    18
                )
                tv.setTextColor(if (active) Color.WHITE else palette.textPrimary)
            }
        }

        val rows = sounds.chunked(3)
        for ((rIdx, rowItems) in rows.withIndex()) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for ((i, pair) in rowItems.withIndex()) {
                val tv = label(pair.second, 12.5f, palette.textPrimary, bold = true).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(10), dp(9), dp(10), dp(9))
                    setOnClickListener {
                        prefs.soundPreset = pair.first
                        refresh()
                        if (pair.first != PrefsManager.SOUND_SILENT) {
                            SoundEngine.playAlert(this@MainActivity, pair.first, forcePlay = true)
                        }
                    }
                }
                buttons.add(pair.first to tv)
                row.addView(tv, weightLp(endDp = if (i < rowItems.lastIndex) 8 else 0))
            }
            wrapper.addView(row, if (rIdx > 0) topMargin(8) else LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        refresh()
        return wrapper
    }

    private fun segmentedControl(
        options: List<Pair<Int, String>>,
        selected: Int,
        onSelect: (Int) -> Unit
    ): View {
        val track = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiStyle.roundRect(this@MainActivity, palette.pillTrack, 14)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        val views = mutableListOf<Pair<Int, TextView>>()
        fun refresh(activeVal: Int) {
            for ((v, tv) in views) {
                val isSelected = v == activeVal
                tv.background = if (isSelected) UiStyle.roundRect(this, palette.card, 11) else null
                tv.setTextColor(if (isSelected) palette.textPrimary else palette.textSecondary)
                tv.setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
            }
        }
        for ((value, title) in options) {
            val tv = label(title, 12.5f, palette.textPrimary).apply {
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(9), dp(6), dp(9))
                setOnClickListener {
                    refresh(value)
                    onSelect(value)
                }
            }
            views.add(value to tv)
            track.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        refresh(selected)
        return track
    }

    private fun sliderRow(
        title: String,
        min: Int,
        max: Int,
        current: Int,
        formatter: (Int) -> String,
        onChange: (Int) -> Unit
    ): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        top.addView(label(title, 14f, palette.textPrimary).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val valueLabel = label(formatter(current), 13f, palette.blue, bold = true)
        top.addView(valueLabel)
        col.addView(top)

        val seek = SeekBar(this).apply {
            this.max = max - min
            progress = (current - min).coerceIn(0, max - min)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = min + p
                    valueLabel.text = formatter(v)
                    if (fromUser) onChange(v)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) = Unit
            })
        }
        col.addView(seek, topMargin(2))
        return col
    }

    private fun toggleRow(
        title: String,
        subtitle: String?,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
        }
        textCol.addView(label(title, 14.5f, palette.textPrimary))
        if (!subtitle.isNullOrBlank()) {
            textCol.addView(label(subtitle, 12f, palette.textSecondary))
        }
        val sw = Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }
        row.addView(textCol)
        row.addView(sw)
        return row
    }

    private fun permissionRow(
        title: String,
        subtitle: String,
        onClick: () -> Unit
    ): Pair<View, TextView> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(14), dp(15), dp(14))
            setOnClickListener { onClick() }
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
        }
        textCol.addView(label(title, 15f, palette.textPrimary, bold = true))
        textCol.addView(label(subtitle, 12f, palette.textSecondary))
        val badge = label(getString(R.string.perm_enable), 12f, palette.orangeText, bold = true).apply {
            background = UiStyle.roundRect(this@MainActivity, palette.orangeSoft, 14)
            setPadding(dp(12), dp(5), dp(12), dp(5))
        }
        row.addView(textCol)
        row.addView(badge)
        return row to badge
    }

    private fun navRow(
        title: String,
        subtitle: String,
        onClick: () -> Unit
    ): Pair<View, TextView> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(14), dp(15), dp(14))
            setOnClickListener { onClick() }
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(label(title, 15f, palette.textPrimary, bold = true))
        val sub = label(subtitle, 12f, palette.textSecondary)
        textCol.addView(sub)
        val chevron = ImageView(this).apply {
            setImageResource(R.drawable.ic_chevron)
            setColorFilter(palette.textTertiary)
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
        }
        row.addView(textCol)
        row.addView(chevron)
        return row to sub
    }

    private fun actionPill(text: String, filled: Boolean, onClick: () -> Unit): View {
        return label(text, 13f, if (filled) palette.blue else palette.textPrimary, bold = true).apply {
            gravity = Gravity.CENTER
            background = if (filled) {
                UiStyle.roundRect(this@MainActivity, palette.blueSoft, 16)
            } else {
                UiStyle.roundRect(this@MainActivity, palette.card, 16, palette.divider, 1)
            }
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { onClick() }
        }
    }

    private fun iosCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = UiStyle.roundRect(this@MainActivity, palette.card, 22, palette.divider, 1)
    }

    private fun sectionHeader(text: String): TextView = label(text, 12.5f, palette.textSecondary, bold = true).apply {
        setPadding(dp(6), dp(20), dp(6), dp(8))
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(palette.divider)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
            marginStart = dp(14)
            marginEnd = dp(14)
        }
    }

    private fun label(text: String, sp: Float, color: Int, bold: Boolean = false): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = sp
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }
    }

    private fun launchPreview(action: String) {
        if (!PermissionHelper.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.toast_grant_overlay_preview, Toast.LENGTH_LONG).show()
            runCatching { startActivity(PermissionHelper.overlayPermissionIntent(this)) }
            return
        }
        IosOverlayService.triggerPreview(this, action)
    }

    private fun updatePreviewCard() {
        val style = prefs.displayStyle
        previewIslandPill?.visibility =
            if (style == PrefsManager.STYLE_ISLAND || style == PrefsManager.STYLE_BOTH) View.VISIBLE else View.GONE
        previewGlassBanner?.visibility =
            if (style == PrefsManager.STYLE_BANNER || style == PrefsManager.STYLE_BOTH) View.VISIBLE else View.GONE
        tvPreviewBody?.text = if (prefs.privacyMode) {
            getString(R.string.privacy_hidden_message)
        } else {
            getString(R.string.preview_banner_body)
        }
        tvHeroStatus?.text = if (prefs.serviceEnabled &&
            PermissionHelper.isNotificationListenerEnabled(this) &&
            PermissionHelper.canDrawOverlays(this)
        ) {
            getString(R.string.status_active)
        } else {
            getString(R.string.status_needs_setup)
        }
    }

    private fun updatePermissionStates() {
        badgePermListener?.let { setBadge(it, PermissionHelper.isNotificationListenerEnabled(this)) }
        badgePermOverlay?.let { setBadge(it, PermissionHelper.canDrawOverlays(this)) }
        badgePermPost?.let { setBadge(it, PermissionHelper.hasPostNotificationsPermission(this)) }
        badgePermBattery?.let { setBadge(it, PermissionHelper.isIgnoringBatteryOptimizations(this)) }
        updatePreviewCard()
    }

    private fun setBadge(tv: TextView, granted: Boolean) {
        tv.text = getString(if (granted) R.string.perm_granted else R.string.perm_enable)
        tv.background = UiStyle.roundRect(
            this,
            if (granted) palette.greenSoft else palette.orangeSoft,
            14
        )
        tv.setTextColor(if (granted) palette.greenText else palette.orangeText)
    }

    private fun updateRecentSubtitle(count: Int) {
        tvRecentSubtitle?.text = if (count == 0) {
            getString(R.string.recent_empty_subtitle)
        } else {
            getString(R.string.recent_count_subtitle, count)
        }
    }

    private fun topMargin(dpVal: Int) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(dpVal) }

    private fun weightLp(startDp: Int = 0, endDp: Int = 0) = LinearLayout.LayoutParams(
        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
    ).apply {
        marginStart = dp(startDp)
        marginEnd = dp(endDp)
    }

    private fun dp(value: Int): Int = UiStyle.dp(this, value)

    companion object {
        private const val REQ_POST_NOTIF = 1001
    }
}
