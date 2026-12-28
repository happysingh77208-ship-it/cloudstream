package com.lagradost.cloudstream3.ui

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import androidx.constraintlayout.widget.ConstraintLayout
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.ColorUtils
import androidx.preference.PreferenceManager
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.navigation.NavigationBarView
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.utils.UIHelper.getResourceColor
import com.lagradost.cloudstream3.utils.UIHelper.toPx

object DevOptions {
    private class Item(val key: String, val name: String, val min: Int, val max: Int, val def: Int)

    private val items = listOf(
        Item("dev_hero", "Home: banner height", 300, 720, 560),
        Item("dev_radius", "Home: card corner", 0, 40, 18),
        Item("dev_gap", "Home: card gap", 0, 16, 6),
        Item("dev_titles", "Home: card titles (0/1)", 0, 1, 1),
        Item("dev_nav_radius", "Bar: corner", 0, 40, 30),
        Item("dev_nav_margin", "Bar: floating margin", 0, 32, 14),
        Item("dev_nav_tint", "Bar: tint %", 0, 100, 25),
        Item("dev_nav_depth", "Bar: shadow", 1, 30, 6),
        Item("dev_refraction", "Glass: Refraction", 0, 60, 24),
        Item("dev_depth", "Glass: Depth", 1, 60, 29),
        Item("dev_dispersion", "Glass: Dispersion", 0, 100, 45),
        Item("dev_frost", "Glass: Frost", 1, 40, 3),
        Item("dev_nav_labels", "Bar: labels (0/1)", 0, 1, 0),
    )

    private fun prefs(c: Context) = PreferenceManager.getDefaultSharedPreferences(c)

    fun get(c: Context, key: String) = prefs(c).getInt(key, items.first { it.key == key }.def)

    private var taps = 0
    private var lastTap = 0L

    fun onSettingsTap(activity: Activity) {
        val now = System.currentTimeMillis()
        taps = if (now - lastTap < 800) taps + 1 else 1
        lastTap = now
        if (taps == 5) {
            taps = 0
            show(activity)
        }
    }

    fun styleNav(nav: BottomNavigationView) {
        val c = nav.context
        nav.background = GradientDrawable().apply {
            cornerRadius = get(c, "dev_nav_radius").toPx.toFloat()
            setColor(ColorUtils.setAlphaComponent(
                c.getResourceColor(R.attr.primaryGrayBackground),
                get(c, "dev_nav_tint") * 255 / 100))
            setStroke(1.toPx, 0x33FFFFFF)
        }
        nav.elevation = get(c, "dev_nav_depth").coerceAtLeast(1).toPx.toFloat()
        nav.outlineProvider = null
        nav.labelVisibilityMode =
            if (get(c, "dev_nav_labels") == 1) NavigationBarView.LABEL_VISIBILITY_LABELED
            else NavigationBarView.LABEL_VISIBILITY_UNLABELED
        (nav.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            val m = get(c, "dev_nav_margin").toPx
            it.setMargins(m, 0, m, m / 2)
            nav.layoutParams = it
        }
    }

    fun setupGlass(glass: GlassView, source: GlassSource, nav: View, home: Boolean) {
        glass.source = source
        glass.visibility = if (nav.visibility == View.VISIBLE) View.VISIBLE else View.GONE
        // Only Home scrolls behind the bar, so other screens never hide their last rows
        (source.layoutParams as ConstraintLayout.LayoutParams).let {
            val none = ConstraintLayout.LayoutParams.UNSET
            val behind = home && nav.visibility == View.VISIBLE
            it.bottomToTop = if (behind) none else R.id.cast_mini_controller_holder
            it.bottomToBottom = if (behind) ConstraintLayout.LayoutParams.PARENT_ID else none
            source.layoutParams = it
        }
        glass.update()
    }

    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = 14.toPx.toFloat()
    }

    private fun show(activity: Activity) {
        val posterKey = activity.getString(R.string.poster_size_key)
        val all = items + Item(posterKey, "Home: poster size", 0, 10, 1)
        val values = all.associate { it.key to prefs(activity).getInt(it.key, it.def) }.toMutableMap()
        val blue = ColorStateList.valueOf(Color.parseColor("#3B82F6"))
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14.toPx, 8.toPx, 14.toPx, 8.toPx)
        }
        for (item in all) {
            val label = TextView(activity).apply { setTextColor(Color.WHITE) }
            fun update() { label.text = "${item.name}    ${values[item.key]}" }
            update()
            val bar = SeekBar(activity).apply {
                max = item.max - item.min
                progress = (values.getValue(item.key) - item.min).coerceIn(0, max)
                progressTintList = blue
                thumbTintList = ColorStateList.valueOf(Color.WHITE)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        values[item.key] = item.min + p
                        update()
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) = Unit
                    override fun onStopTrackingTouch(s: SeekBar?) = Unit
                })
            }
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(Color.parseColor("#3A3A3C"))
                setPadding(12.toPx, 10.toPx, 12.toPx, 10.toPx)
                addView(label)
                addView(bar)
            }
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8.toPx })
        }
        val dialog = AlertDialog.Builder(activity)
            .setTitle("Developer options")
            .setView(ScrollView(activity).apply { addView(list) })
            .setPositiveButton("Save") { _, _ ->
                prefs(activity).edit().apply { values.forEach { putInt(it.key, it.value) } }.apply()
                activity.recreate()
            }
            .setNeutralButton("Reset") { _, _ ->
                prefs(activity).edit().apply { all.forEach { remove(it.key) } }.apply()
                activity.recreate()
            }
            .setNegativeButton("Cancel", null)
            .show()
        dialog.window?.setBackgroundDrawable(rounded(Color.parseColor("#F22C2C2E")))
    }
}
