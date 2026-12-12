package com.zhousys.mobtimekeeper.ui.common

import android.app.Activity
import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.zhousys.mobtimekeeper.R
import com.zhousys.mobtimekeeper.databinding.DialogAppPickerBinding
import com.zhousys.mobtimekeeper.databinding.DialogNumberBinding
import com.zhousys.mobtimekeeper.platform.Foreground

object CommonDialogs {

    fun confirm(
        ctx: Context,
        title: String,
        message: String,
        okText: String = "确定",
        danger: Boolean = false,
        onOk: () -> Unit,
    ) {
        val dialog = AlertDialog.Builder(ctx, R.style.Dialog_Keeper)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton("取消", null)
            .setPositiveButton(okText) { _, _ -> onOk() }
            .create()
        dialog.show()
        if (danger) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                ?.setTextColor(ctx.getColor(R.color.red))
        }
    }

    fun alert(ctx: Context, title: String, message: String) {
        AlertDialog.Builder(ctx, R.style.Dialog_Keeper)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("知道了", null)
            .show()
    }

    fun pickApp(ctx: Context, onPick: (String, String) -> Unit) {
        val apps = Foreground.installedApps()
        val b = DialogAppPickerBinding.inflate(LayoutInflater.from(ctx))
        var shown = apps

        val adapter = ArrayAdapter(
            ctx, R.layout.item_text, R.id.itemText,
            apps.map { it.second }.toMutableList()
        )
        b.list.adapter = adapter

        val dialog = AlertDialog.Builder(ctx, R.style.Dialog_Keeper)
            .setTitle("选择应用")
            .setView(b.root)
            .setNegativeButton("取消", null)
            .create()

        b.list.setOnItemClickListener { _, _, pos, _ ->
            val p = shown.getOrNull(pos) ?: return@setOnItemClickListener
            dialog.dismiss()
            onPick(p.second, p.first)
        }
        dialog.show()

        b.search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase() ?: ""
                shown = if (q.isEmpty()) apps else apps.filter {
                    it.second.lowercase().contains(q) || it.first.lowercase().contains(q)
                }
                adapter.clear()
                adapter.addAll(shown.map { it.second })
                adapter.notifyDataSetChanged()
            }
        })
    }

    fun pickApps(ctx: Context, existing: List<String>, onPick: (List<Pair<String, String>>) -> Unit) {
        val apps = Foreground.installedApps()
        val b = DialogAppPickerBinding.inflate(LayoutInflater.from(ctx))
        var shown = apps
        val checked = HashSet<String>()

        apps.forEach { (pkg, label) ->
            if (existing.contains(label) || existing.contains(pkg)) checked.add(pkg)
        }

        val adapter = ArrayAdapter(
            ctx, R.layout.item_text, R.id.itemText, mutableListOf<String>()
        )
        b.list.adapter = adapter

        fun refreshLabels() {
            val labels = shown.map { (pkg, label) ->
                (if (checked.contains(pkg)) "✓  " else "     ") + label
            }
            adapter.clear()
            adapter.addAll(labels)
            adapter.notifyDataSetChanged()
        }
        refreshLabels()

        b.list.setOnItemClickListener { _, _, pos, _ ->
            val p = shown.getOrNull(pos) ?: return@setOnItemClickListener
            if (checked.contains(p.first)) checked.remove(p.first) else checked.add(p.first)
            refreshLabels()
        }

        if (apps.isEmpty()) {
            b.list.visibility = android.view.View.GONE
        }

        val dialog = AlertDialog.Builder(ctx, R.style.Dialog_Keeper)
            .setTitle(if (apps.isEmpty()) "选取应用（没读到应用列表）" else "选取应用")
            .setView(b.root)
            .setNegativeButton("取消", null)
            .setPositiveButton("确定") { _, _ ->

                onPick(checked.mapNotNull { pkg ->
                    apps.firstOrNull { it.first == pkg }?.let { it.second to it.first }
                })
            }
            .create()
        dialog.show()

        b.search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase() ?: ""
                shown = if (q.isEmpty()) apps else apps.filter {
                    it.second.lowercase().contains(q) || it.first.lowercase().contains(q)
                }
                refreshLabels()
            }
        })
    }

    fun pickOne(ctx: Context, title: String, items: List<String>, onPick: (Int) -> Unit) {
        val b = DialogAppPickerBinding.inflate(LayoutInflater.from(ctx))
        b.search.visibility = android.view.View.GONE
        val adapter = ArrayAdapter(ctx, R.layout.item_text, R.id.itemText, items.toMutableList())
        b.list.adapter = adapter
        val dialog = AlertDialog.Builder(ctx, R.style.Dialog_Keeper)
            .setTitle(title)
            .setView(b.root)
            .setNegativeButton("取消", null)
            .create()
        b.list.setOnItemClickListener { _, _, pos, _ ->
            dialog.dismiss()
            onPick(pos)
        }
        dialog.show()
    }

    fun pickNumber(
        ctx: Context,
        title: String,
        min: Int,
        max: Int,
        value: Int,
        unit: String,
        onPick: (Int) -> Unit,
    ) {
        val b = DialogNumberBinding.inflate(LayoutInflater.from(ctx))
        b.picker.minValue = min
        b.picker.maxValue = max
        b.picker.value = value.coerceIn(min, max)
        b.picker.wrapSelectorWheel = false
        val dialog = AlertDialog.Builder(ctx, R.style.Dialog_Keeper)
            .setTitle(if (unit.isEmpty()) title else "$title（$unit）")
            .setView(b.root)
            .setNegativeButton("取消", null)
            .setPositiveButton("确定") { _, _ -> onPick(b.picker.value) }
            .create()
        dialog.show()
    }

    fun pickFromList(ctx: Context, title: String, values: List<Int>, unit: String, onPick: (Int) -> Unit) {
        val labels = values.map { "$it $unit" }.toTypedArray()
        AlertDialog.Builder(ctx, R.style.Dialog_Keeper)
            .setTitle(title)
            .setItems(labels) { _, which -> onPick(values[which]) }
            .setNegativeButton("取消", null)
            .show()
    }

    fun row(ctx: Context, label: String, value: String): LinearLayout {
        val ll = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (7 * ctx.resources.displayMetrics.density).toInt(),
                0, (7 * ctx.resources.displayMetrics.density).toInt())
        }
        val l = TextView(ctx).apply {
            text = label
            textSize = 13f
            setTextColor(ctx.getColor(R.color.muted))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val v = TextView(ctx).apply {
            text = value
            textSize = 13f
            setTextColor(ctx.getColor(R.color.ink))
        }
        ll.addView(l)
        ll.addView(v)
        return ll
    }
}
