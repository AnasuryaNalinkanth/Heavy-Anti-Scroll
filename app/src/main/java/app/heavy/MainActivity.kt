package app.heavy

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Step 1 screen: what the service reads, on and off, and the proof's counters. */
class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var turnOff: Button
    private lateinit var report: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        status = TextView(this).apply { textSize = 24f }
        val disclosure = TextView(this).apply {
            setText(R.string.disclosure)
            textSize = 16f
            setPadding(0, pad, 0, pad)
        }
        val open = Button(this).apply {
            setText(R.string.open_settings)
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        turnOff = Button(this).apply {
            setText(R.string.turn_off)
            setOnClickListener {
                HeavyService.instance?.disableSelf()
                refresh()
            }
        }
        val light = Button(this).apply {
            setText(R.string.make_light)
            setOnClickListener {
                Proof.swipes = 0
                refresh()
            }
        }
        val heavier = Button(this).apply {
            setText(R.string.make_heavier)
            setOnClickListener {
                Proof.swipes += 10
                refresh()
            }
        }
        report = TextView(this).apply { setPadding(0, pad, 0, 0) }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(status)
            addView(disclosure)
            addView(open)
            addView(turnOff)
            addView(light)
            addView(heavier)
            addView(report)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
        status.postDelayed(::refresh, 500) // Turning off or on takes a moment to arrive.
    }

    private fun refresh() {
        val on = HeavyService.instance != null
        status.setText(if (on) R.string.status_on else R.string.status_off)
        turnOff.visibility = if (on) View.VISIBLE else View.GONE
        report.text = Proof.report()
    }
}
