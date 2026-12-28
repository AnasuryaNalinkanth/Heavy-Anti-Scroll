package app.heavy

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import kotlin.math.ceil

/** The only screen: status, settings, what the service reads, and test numbers. */
class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var column: LinearLayout
    private lateinit var status: TextView
    private lateinit var turnOn: Button
    private lateinit var turnOff: Button
    private lateinit var weight: TextView
    private lateinit var numbers: TextView

    private val service get() = HeavyService.instance

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        val pad = dp(20)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        status = text(size = 26f)
        // Before it is on, what Heavy reads comes above the button that turns it on.
        if (service == null) disclosure()
        turnOn = button(R.string.open_settings) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        turnOff = button(R.string.turn_off) {
            service?.disableSelf()
            refreshSoon()
        }

        weight = text(top = 16)
        button(R.string.reset) {
            store.resetWeight()
            refresh()
        }

        heading(R.string.apps)
        for (feed in Feed.ALL) {
            add(Switch(this).apply {
                text = feed.name
                textSize = 16f
                minHeight = dp(48)
                isChecked = store.isOn(feed)
                setOnCheckedChangeListener { _, on ->
                    store.setOn(feed, on)
                    service?.applySettings()
                }
            })
        }

        slider(0, 30, store.freeSwipes, { getString(R.string.free_swipes, it) }) { store.freeSwipes = it }
        slider(2, 20, store.swipesToStop / 5, { getString(R.string.to_stop, it * 5) }) { store.swipesToStop = it * 5 }
        slider(1, 20, (store.recoveryPerMinute * 4).toInt(), { getString(R.string.recovery, (it / 4f).toString()) }) {
            store.recoveryPerMinute = it / 4f
        }

        if (service != null) disclosure()
        heading(R.string.numbers)
        numbers = text(size = 13f)

        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
        refreshSoon()
    }

    /** Turning on or off takes a moment to arrive. */
    private fun refreshSoon() {
        status.postDelayed(::refresh, 500)
    }

    private fun refresh() {
        val on = service != null
        status.setText(if (on) R.string.status_on else R.string.status_off)
        turnOn.visibility = if (on) View.GONE else View.VISIBLE
        turnOff.visibility = if (on) View.VISIBLE else View.GONE

        val now = store.weight(inFeed = false)
        val beyond = now - store.freeSwipes
        weight.text = listOfNotNull(
            when {
                beyond < 0f -> getString(R.string.weight_free, ceil(-beyond).toInt())
                beyond >= store.swipesToStop -> getString(R.string.weight_stopped)
                else -> getString(R.string.weight_heavy, (beyond * 100 / store.swipesToStop).toInt())
            },
            if (beyond > 0f) getString(R.string.light_in, ceil(beyond / store.recoveryPerMinute).toInt()) else null,
            getString(R.string.today, store.today()),
        ).joinToString("\n")
        numbers.text = Stats.report()
    }

    // --- Small helpers to build the screen ---

    private fun disclosure() {
        heading(R.string.what_title)
        text(size = 15f).setText(R.string.what)
    }

    private fun heading(title: Int) {
        text(size = 20f, top = 28).setText(title)
    }

    private fun text(size: Float = 16f, top: Int = 0) = add(TextView(this).apply {
        textSize = size
        setPadding(0, dp(top), 0, dp(8))
    })

    private fun button(label: Int, onClick: () -> Unit) = add(Button(this).apply {
        setText(label)
        setOnClickListener { onClick() }
    })

    private fun slider(from: Int, to: Int, value: Int, label: (Int) -> String, onChange: (Int) -> Unit) {
        val title = text(top = 16)
        title.text = label(value)
        add(SeekBar(this).apply {
            min = from
            max = to
            progress = value
            minimumHeight = dp(40)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    title.text = label(progress)
                    if (fromUser) onChange(progress)
                }

                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = refresh()
            })
        })
    }

    private fun <T : View> add(view: T): T = view.also(column::addView)

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
