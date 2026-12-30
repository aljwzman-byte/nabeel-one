package com.inotify.island.ui.adapter

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.Switch
import android.widget.TextView
import com.inotify.island.R
import com.inotify.island.ui.UiStyle

data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val icon: Drawable,
    var enabled: Boolean
)

class AppFilterAdapter(
    private val context: Context,
    private val palette: UiStyle.Palette,
    private var items: List<InstalledAppItem>,
    private val onToggle: (InstalledAppItem, Boolean) -> Unit
) : BaseAdapter() {

    fun submitList(newItems: List<InstalledAppItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getCount(): Int = items.size
    override fun getItem(position: Int): InstalledAppItem = items[position]
    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val view = convertView ?: LayoutInflater.from(context)
            .inflate(R.layout.item_app_filter, parent, false)
        val item = items[position]

        val card = view.findViewById<View>(R.id.rowCard)
        val icon = view.findViewById<ImageView>(R.id.ivAppIcon)
        val name = view.findViewById<TextView>(R.id.tvAppName)
        val pkg = view.findViewById<TextView>(R.id.tvPackageName)
        val sw = view.findViewById<Switch>(R.id.switchAllowed)

        card.background = UiStyle.roundRect(context, palette.card, 16, palette.divider, 1)
        icon.setImageDrawable(item.icon)
        name.text = item.label
        name.setTextColor(palette.textPrimary)
        pkg.text = item.packageName
        pkg.setTextColor(palette.textTertiary)

        sw.setOnCheckedChangeListener(null)
        sw.isChecked = item.enabled
        sw.setOnCheckedChangeListener { _, isChecked ->
            item.enabled = isChecked
            onToggle(item, isChecked)
        }
        view.setOnClickListener { sw.isChecked = !sw.isChecked }
        return view
    }
}
