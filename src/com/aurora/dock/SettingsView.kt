package com.aurora.dock

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/**
 * 设置页（纯原生 View 版本）。
 *
 * 之前两版用的是 ComposeView + 手搓的生命周期宿主，用户那边点开必崩，
 * 加了崩溃兜底之后仍然是「一开就没」。这条路已经试过两次，不再往下修了 ——
 * 现在整个设置页只用 android.widget 里的东西画，不引 Compose、不引 Miuix、
 * 也不做任何 composable 组合，崩溃的可能性从根上去掉。
 *
 * 功能一个不少：宿主开关（按 Hosts 清单生成）、全部开 / 全部关、外观五项、
 * 主题、桌面图标、运行日志（查看 / 导出 / 清空）、检测更新、恢复默认。
 */
internal class SettingsView(private val activity: Activity) {

    private val ctx: Context = activity

    private val dark: Boolean = when (DockPrefs.themeMode(ctx)) {
        1 -> false
        2 -> true
        else -> (ctx.resources.configuration.uiMode
                and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    private val bg = if (dark) Color.parseColor("#000000") else Color.parseColor("#F2F2F5")
    private val cardBg = if (dark) Color.parseColor("#1C1C1E") else Color.WHITE
    private val fg = if (dark) Color.parseColor("#F2F2F7") else Color.parseColor("#111114")
    private val sub = if (dark) Color.parseColor("#9A9AA2") else Color.parseColor("#6E6E76")
    private val accent = Color.parseColor("#0A84FF")
    private val divider = if (dark) Color.parseColor("#2A2A2E") else Color.parseColor("#EDEDF0")

    private val root = FrameLayout(activity)
    private lateinit var pageHost: LinearLayout
    private lateinit var tabs: LinearLayout
    private var tabIndex = 0

    fun show() {
        edgeToEdge()
        root.setBackgroundColor(bg)

        val scroll = ScrollView(activity).apply {
            isFillViewport = true
            clipToPadding = false
        }
        val page = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), statusBarHeight() + dp(16), dp(14), dp(96) + navBarHeight())
        }
        page.addView(titleBlock())
        pageHost = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        page.addView(pageHost, LinearLayout.LayoutParams(-1, -2))

        scroll.addView(page, FrameLayout.LayoutParams(-1, -2))
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        root.addView(bottomTabs(), bottomParams())
        render()

        activity.setContentView(root)
    }

    // ---------------------------------------------------------------- 顶部

    private fun titleBlock(): View {
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), 0, dp(6), dp(14))
        }
        box.addView(TextView(activity).apply {
            text = "Aurora Dock"
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        })
        val status = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
        }
        val dot = View(activity).apply {
            setBackgroundDrawable(circle(if (injected()) Color.parseColor("#30D158")
            else Color.parseColor("#FF453A"), dp(4)))
        }
        status.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)).apply { rightMargin = dp(7) })
        status.addView(TextView(activity).apply {
            text = if (injected()) "已注入 · LSPosed 已加载模块" else "未注入 · 作用域没勾 / 宿主没重开"
            setTextColor(sub)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        })
        box.addView(status)
        box.addView(TextView(activity).apply {
            text = "版本 " + Glass.ver(activity)
            setTextColor(sub)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(3), 0, 0)
        })
        return box
    }

    private fun injected(): Boolean {
        return try {
            ctx.getSharedPreferences(DockPrefs.NAME, Context.MODE_PRIVATE)
                .getBoolean("lsp_injected", false)
        } catch (_: Throwable) {
            false
        }
    }

    // ---------------------------------------------------------------- 底部三格

    private fun bottomTabs(): View {
        val wrap = FrameLayout(activity)
        // 全面屏要躲开系统导航条，否则最下面那颗按钮会被手势条压住。
        wrap.setPadding(dp(12), dp(8), dp(12), dp(14) + navBarHeight())
        tabs = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(cardBg, dp(24))
            setPadding(dp(6), dp(6), dp(6), dp(6))
            elevation = dp(8).toFloat()
        }
        val names = arrayOf("宿主", "外观", "其它")
        names.forEachIndexed { index, name ->
            val item = TextView(activity).apply {
                text = name
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setPadding(0, dp(11), 0, dp(11))
                setOnClickListener {
                    if (tabIndex != index) {
                        tabIndex = index
                        paintTabs()
                        render()
                    }
                }
            }
            tabs.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        wrap.addView(tabs, FrameLayout.LayoutParams(-1, -2))
        paintTabs()
        return wrap
    }

    private fun paintTabs() {
        for (i in 0 until tabs.childCount) {
            val tv = tabs.getChildAt(i) as TextView
            val on = i == tabIndex
            tv.setTextColor(if (on) Color.WHITE else (if (dark) fg else Color.parseColor("#3C3C43")))
            tv.background = if (on) rounded(if (dark) Color.parseColor("#2C2C2E") else accent, dp(19))
            else null
            tv.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun bottomParams(): FrameLayout.LayoutParams {
        return FrameLayout.LayoutParams(-1, -2).apply { gravity = Gravity.BOTTOM }
    }

    // ---------------------------------------------------------------- 页面

    private fun render() {
        pageHost.removeAllViews()
        when (tabIndex) {
            0 -> hostPage()
            1 -> lookPage()
            else -> generalPage()
        }
    }

    private fun hostPage() {
        val card = card()
        val set = DockPrefs.enabledHosts(ctx)
        for (pkg in Hosts.all()) {
            card.addView(hostRow(pkg, set.contains(pkg)))
            card.addView(divider())
        }
        card.addView(actionRow("全部启用", Hosts.count().toString() + " 个宿主一起开") {
            DockPrefs.setEnabledHosts(ctx, Hosts.all().toSet())
            pushAll()
            render()
        })
        card.addView(divider())
        card.addView(actionRow("全部关闭", "只留原生底栏") {
            DockPrefs.setEnabledHosts(ctx, emptySet())
            pushAll()
            render()
        })
        pageHost.addView(card)
        pageHost.addView(note("宿主改了要把它从最近任务划掉再打开：进程里跑的还是旧代码。"))
    }

    private fun hostRow(pkg: String, checked: Boolean): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(14), dp(12))
        }
        val icon = ImageView(activity)
        try {
            icon.setImageDrawable(ctx.packageManager.getApplicationIcon(pkg))
        } catch (_: Throwable) {
            icon.setImageDrawable(circle(accent, dp(12)))
        }
        row.addView(icon, LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(12) })

        val texts = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(activity).apply {
            text = Hosts.label(pkg)
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        })
        texts.addView(TextView(activity).apply {
            text = Hosts.desc(pkg)
            setTextColor(sub)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(2), 0, 0)
        })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))

        val sw = Switch(activity).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, value ->
                DockPrefs.setHostEnabled(ctx, pkg, value)
                pushAll()
            }
        }
        row.addView(sw)
        return row
    }

    private fun lookPage() {
        val card = card()
        card.addView(switchRow("显示文字标签", "关掉只留图标",
            DockPrefs.showLabels(ctx)) { value ->
            DockPrefs.setShowLabels(ctx, value)
            pushAll()
        })
        card.addView(divider())
        card.addView(sliderRow("Dock 高度", DockPrefs.heightDp(ctx),
            DockPrefs.MIN_HEIGHT, DockPrefs.MAX_HEIGHT) { value ->
            DockPrefs.setHeightDp(ctx, value)
            pushAll()
        })
        card.addView(divider())
        card.addView(sliderRow("图标宽度", DockPrefs.tabWidthDp(ctx),
            DockPrefs.MIN_TAB_WIDTH, DockPrefs.MAX_TAB_WIDTH) { value ->
            DockPrefs.setTabWidthDp(ctx, value)
            pushAll()
        })
        card.addView(divider())
        card.addView(sliderRow("左右留白", DockPrefs.sideMarginDp(ctx),
            DockPrefs.MIN_SIDE_MARGIN, DockPrefs.MAX_SIDE_MARGIN) { value ->
            DockPrefs.setSideMarginDp(ctx, value)
            pushAll()
        })
        card.addView(divider())
        card.addView(sliderRow("离底部距离", DockPrefs.bottomGapDp(ctx),
            DockPrefs.MIN_BOTTOM_GAP, DockPrefs.MAX_BOTTOM_GAP) { value ->
            DockPrefs.setBottomGapDp(ctx, value)
            pushAll()
        })
        card.addView(divider())
        card.addView(sliderRow("玻璃透明度", DockPrefs.glassAlpha(ctx), 40, 100) { value ->
            DockPrefs.setGlassAlpha(ctx, value)
            pushAll()
        })
        pageHost.addView(card)
        pageHost.addView(note("默认左右留白 40dp、高度跟原生底栏对齐。改完回到宿主一秒内到位。"))
    }

    private fun generalPage() {
        val card = card()
        val modes = arrayOf("跟随系统", "浅色", "深色")
        card.addView(actionRow("主题", modes[DockPrefs.themeMode(ctx).coerceIn(0, 2)]) {
            AlertDialog.Builder(activity)
                .setTitle("主题")
                .setItems(modes) { _, which ->
                    DockPrefs.setThemeMode(ctx, which)
                    pushAll()
                    activity.recreate()
                }
                .setNegativeButton("取消", null)
                .show()
        })
        card.addView(divider())
        card.addView(switchRow("隐藏桌面图标", "仍可从 LSPosed 里进入",
            DockPrefs.hideDesktopIcon(ctx)) { value ->
            DockPrefs.setHideDesktopIcon(ctx, value)
            DesktopIcon.apply(ctx, value)
            pushAll()
        })
        card.addView(divider())
        card.addView(switchRow("运行日志", "记录打开、关闭和关键步骤",
            DockPrefs.logEnabled(ctx)) { value ->
            DockPrefs.setLogEnabled(ctx, value)
            pushAll()
        })
        card.addView(divider())
        card.addView(actionRow("查看日志", "排障用，可直接复制") { showLog() })
        card.addView(divider())
        card.addView(actionRow("检测更新", "打开 GitHub 发行页") {
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://github.com/x59420/aurora-dock/releases")))
            } catch (_: Throwable) {
            }
        })
        card.addView(divider())
        card.addView(actionRow("恢复默认", "所有设置回默认值，包括左右留白 40dp") {
            AlertDialog.Builder(activity)
                .setTitle("恢复默认？")
                .setMessage("所有设置会恢复为默认值。")
                .setPositiveButton("恢复") { _, _ ->
                    resetAll()
                    render()
                }
                .setNegativeButton("取消", null)
                .show()
        })
        pageHost.addView(card)
    }

    // ---------------------------------------------------------------- 小部件

    private fun card(): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(cardBg, dp(22))
        clipToOutline = true
        setPadding(0, dp(4), 0, dp(4))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
    }

    private fun divider(): View = View(activity).apply {
        setBackgroundColor(divider)
        layoutParams = LinearLayout.LayoutParams(-1, 1).apply { leftMargin = dp(16) }
    }

    private fun note(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(sub)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(8), dp(12), dp(8), 0)
        layoutParams = LinearLayout.LayoutParams(-1, -2)
    }

    private fun actionRow(titleText: String, summary: String, onClick: () -> Unit): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(13), dp(16), dp(13))
            isClickable = true
            setOnClickListener { onClick() }
        }
        row.addView(TextView(activity).apply {
            text = titleText
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        })
        if (summary.isNotEmpty()) {
            row.addView(TextView(activity).apply {
                text = summary
                setTextColor(sub)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dp(2), 0, 0)
            })
        }
        return row
    }

    private fun switchRow(titleText: String, summary: String, checked: Boolean,
                          onChange: (Boolean) -> Unit): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(14), dp(12))
        }
        val texts = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(activity).apply {
            text = titleText
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        })
        if (summary.isNotEmpty()) {
            texts.addView(TextView(activity).apply {
                text = summary
                setTextColor(sub)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dp(2), 0, 0)
            })
        }
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Switch(activity).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, value -> onChange(value) }
        })
        return row
    }

    private fun sliderRow(titleText: String, value: Int, min: Int, max: Int,
                          onChange: (Int) -> Unit): View {
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(6))
        }
        val head = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(activity).apply {
            text = titleText
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        }
        val num = TextView(activity).apply {
            text = value.toString() + " dp"
            setTextColor(sub)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        head.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(num)
        box.addView(head)
        val bar = SeekBar(activity).apply {
            this.max = max - min
            progress = (value - min).coerceIn(0, this.max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = (min + p).coerceIn(min, max)
                    num.text = v.toString() + " dp"
                    if (fromUser) onChange(v)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        box.addView(bar, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        return box
    }

    // ---------------------------------------------------------------- 日志 / 重置

    private fun showLog() {
        val text = try {
            LogStore.read(ctx)
        } catch (_: Throwable) {
            ""
        }
        val body = TextView(activity).apply {
            this.text = if (text.isBlank()) "暂无日志" else text
            setTextColor(if (dark) Color.parseColor("#E5E5EA") else Color.parseColor("#1C1C1E"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val scroll = ScrollView(activity).apply { addView(body) }
        AlertDialog.Builder(activity)
            .setTitle("运行日志")
            .setView(scroll)
            .setPositiveButton("导出") { _, _ ->
                try {
                    LogStore.export(ctx)
                } catch (_: Throwable) {
                }
            }
            .setNeutralButton("清空") { _, _ ->
                try {
                    LogStore.clear(ctx)
                } catch (_: Throwable) {
                }
            }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun resetAll() {
        DockPrefs.setEnabled(ctx, true)
        DockPrefs.setEnabledHosts(ctx, Hosts.all().toSet())
        DockPrefs.setShowPlusButton(ctx, true)
        DockPrefs.setShowLabels(ctx, true)
        DockPrefs.setLogEnabled(ctx, true)
        DockPrefs.setHideDesktopIcon(ctx, false)
        DesktopIcon.apply(ctx, false)
        DockPrefs.setThemeMode(ctx, 0)
        DockPrefs.setGlassAlpha(ctx, 100)
        DockPrefs.setHideGlassBackground(ctx, false)
        DockPrefs.setBottomTransparent(ctx, true)
        DockPrefs.setVideoTintFallback(ctx, true)
        DockPrefs.setHeightDp(ctx, DockPrefs.DEF_HEIGHT)
        DockPrefs.setTabWidthDp(ctx, DockPrefs.DEF_TAB_WIDTH)
        DockPrefs.setSideMarginDp(ctx, DockPrefs.DEF_SIDE_MARGIN)
        DockPrefs.setBottomGapDp(ctx, DockPrefs.DEF_BOTTOM_GAP)
        pushAll()
    }

    private fun pushAll() {
        try {
            SettingsSync.push(
                ctx,
                DockPrefs.enabled(ctx),
                DockPrefs.showPlusButton(ctx),
                DockPrefs.showLabels(ctx),
                DockPrefs.logEnabled(ctx),
                DockPrefs.heightDp(ctx),
                DockPrefs.tabWidthDp(ctx),
                DockPrefs.sideMarginDp(ctx),
                DockPrefs.bottomGapDp(ctx),
                DockPrefs.bottomTransparent(ctx),
                DockPrefs.videoTintFallback(ctx),
                DockPrefs.themeMode(ctx),
                DockPrefs.glassAlpha(ctx),
                DockPrefs.hideGlassBackground(ctx),
                DockPrefs.enabledHosts(ctx),
            )
        } catch (_: Throwable) {
        }
    }

    // ---------------------------------------------------------------- 杂项

    private fun edgeToEdge() {
        try {
            val window = activity.window
            window.setStatusBarColor(Color.TRANSPARENT)
            window.setNavigationBarColor(Color.TRANSPARENT)
            if (Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false)
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility =
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            }
            if (Build.VERSION.SDK_INT >= 28) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            val controller = window.insetsController
            if (controller != null) {
                val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                controller.setSystemBarsAppearance(if (!dark) mask else 0, mask)
            }
        } catch (_: Throwable) {
        }
    }

    private fun statusBarHeight(): Int {
        return try {
            val id = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) ctx.resources.getDimensionPixelSize(id) else dp(24)
        } catch (_: Throwable) {
            dp(24)
        }
    }

    private fun navBarHeight(): Int {
        return try {
            val id = ctx.resources.getIdentifier("navigation_bar_height", "dimen", "android")
            if (id > 0) ctx.resources.getDimensionPixelSize(id) else 0
        } catch (_: Throwable) {
            0
        }
    }

    private fun dp(v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius.toFloat()
            setColor(color)
        }

    private fun circle(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            setSize(radius * 2, radius * 2)
        }
}
