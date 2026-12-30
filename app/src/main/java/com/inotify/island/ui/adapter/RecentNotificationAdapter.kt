package com.inotify.island.ui.adapter

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.TextView
import com.inotify.island.R
import com.inotify.island.data.NotificationItem
import com.inotify.island.ui.UiStyle
import com.inotify.island.util.TimeFormatter

class RecentNotificationAdapter(
    private val context: Context,
    private val palette: UiStyle.Palette,
    private val privacyMode: Boolean,
    private var items: List<NotificationItem>
) : BaseAdapter() {

    fun submitList(newItems: List<NotificationItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getCount(): Int = items.size
    override fun getItem(position: Int): NotificationItem = items[position]
    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val view = convertView ?: LayoutInflater.from(context)
            .inflate(R.layout.item_recent_notification, parent, false)
        val item = items[position]

        val card = view.findViewById<View>(R.id.rowCard)
        val icon = view.findViewById<ImageView>(R.id.ivIcon)
        val appName = view.findViewById<TextView>(R.id.tvAppName)
        val time = view.findViewById<TextView>(R.id.tvTime)
        val title = view.findViewById<TextView>(R.id.tvTitle)
        val body = view.findViewById<TextView>(R.id.tvBody)

        card.background = UiStyle.roundRect(context, palette.card, 18, palette.divider, 1)

        if (item.avatar != null) {
            icon.setImageBitmap(item.avatar)
        } else if (item.appIcon != null) {
            icon.setImageDrawable(item.appIcon)
        } else {
            icon.setImageResource(R.drawable.ic_stat_island)
        }
        appName.text = item.appName
        appName.setTextColor(palette.textTertiary)
        time.text = TimeFormatter.formatRelativeArabic(item.timestamp)
        time.setTextColor(palette.textTertiary)
        title.text = item.title
        title.setTextColor(palette.textPrimary)
        body.text = if (privacyMode) {
            context.getString(R.string.privacy_hidden_message)
        } else {
            item.body.ifBlank { item.appName }
        }
        body.setTextColor(palette.textSecondary)

        return view
    }
}
