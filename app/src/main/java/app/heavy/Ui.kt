package app.heavy

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/** The few building blocks that every page is made of. */
class Column(context: Context) : LinearLayout(context) {
    init {
        orientation = VERTICAL
    }

    fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    fun <T : View> put(view: T, top: Int = 0, height: Int = WRAP_CONTENT): T {
        addView(view, LayoutParams(MATCH_PARENT, height).apply { topMargin = dp(top) })
        return view
    }

    fun title(text: CharSequence, top: Int = 0) = put(label(text, 32f, R.color.ink, bold = true), top).apply {
        letterSpacing = -0.02f
        isAccessibilityHeading = true
    }

    fun heading(text: Int, top: Int = 28) = put(label(context.getString(text), 15f, R.color.ink_soft, bold = true), top).apply {
        isAccessibilityHeading = true
    }

    fun body(text: CharSequence = "", top: Int = 8) = put(label(text, 16f, R.color.ink_soft), top).apply {
        setLineSpacing(0f, 1.2f)
    }

    /** A rounded panel whose rows are divided by thin lines. */
    fun panel(top: Int = 12, fill: Column.() -> Unit): Column = put(Column(context), top).apply {
        background = shape(R.color.panel, 16)
        clipToOutline = true
        showDividers = SHOW_DIVIDER_MIDDLE
        dividerDrawable = GradientDrawable().apply {
            setColor(context.getColor(R.color.line))
            setSize(0, dp(1))
        }
        fill()
    }

    fun switch(text: String, on: Boolean, onChange: (Boolean) -> Unit) = put(Switch(context).apply {
        this.text = text
        textSize = 17f
        setTextColor(context.getColor(R.color.ink))
        minHeight = dp(60)
        setPadding(dp(18), 0, dp(14), 0)
        isChecked = on
        setOnCheckedChangeListener { _, checked -> onChange(checked) }
    })

    /** A row to tap. One that [opens] a page has an arrow. */
    fun link(text: Int, opens: Boolean = true, onClick: () -> Unit) = put(label(context.getString(text), 17f, R.color.ink).apply {
        minHeight = dp(60)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), 0, dp(18), 0)
        background = RippleDrawable(ColorStateList.valueOf(context.getColor(R.color.line)), null, shape(R.color.ink, 0))
        if (opens) setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_next, 0)
        setOnClickListener { onClick() }
    })

    fun slider(text: Int, from: Int, to: Int, value: Int, show: (Int) -> String, onChange: (Int) -> Unit) {
        val number = label(show(value), 17f, R.color.ink, bold = true)
        val row = LinearLayout(context).apply {
            setPadding(dp(18), dp(16), dp(18), 0)
            addView(label(context.getString(text), 17f, R.color.ink), LayoutParams(0, WRAP_CONTENT, 1f))
            addView(number)
        }
        val bar = SeekBar(context).apply {
            min = from
            max = to
            progress = value
            setPadding(dp(18), dp(14), dp(18), dp(14))
            contentDescription = context.getString(text)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    number.text = show(progress)
                    if (fromUser) onChange(progress)
                }

                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }
        panelRow(row, bar)
    }

    private fun panelRow(vararg views: View) = put(Column(context).also { row ->
        views.forEach { row.put(it) }
        row.setPadding(0, 0, 0, dp(10))
    })

    fun mainButton(text: Int, top: Int = 24, onClick: () -> Unit) = button(text, top, R.color.ground, R.color.ink, onClick)

    fun quietButton(text: Int, top: Int = 12, onClick: () -> Unit) = button(text, top, R.color.ink, R.color.panel, onClick)

    private fun button(text: Int, top: Int, front: Int, back: Int, onClick: () -> Unit) = put(Button(context).apply {
        setText(text)
        isAllCaps = false
        textSize = 17f
        setTextColor(context.getColor(front))
        stateListAnimator = null
        minHeight = dp(56)
        background = RippleDrawable(ColorStateList.valueOf(context.getColor(R.color.ink_soft)), shape(back, 28), null)
        setOnClickListener { onClick() }
    }, top)

    fun label(text: CharSequence, size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        this.text = text
        textSize = size
        setTextColor(context.getColor(color))
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun shape(color: Int, corner: Int) = GradientDrawable().apply {
        setColor(context.getColor(color))
        cornerRadius = dp(corner).toFloat()
    }
}
