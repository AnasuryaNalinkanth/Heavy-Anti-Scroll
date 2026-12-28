package app.heavy

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.ScrollView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import kotlin.math.ceil

/** The only activity. Its pages: home (or setup, while Heavy is off), settings, privacy, numbers. */
class MainActivity : Activity() {
    private enum class Page { HOME, SETTINGS, PRIVACY, NUMBERS }

    private lateinit var store: Store
    private var page = Page.HOME
    private var shownOn = false
    private var refresh: () -> Unit = {}
    private var onBack: OnBackInvokedCallback? = null

    private val service get() = HeavyService.instance

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        page = Page.entries[savedInstanceState?.getInt("page") ?: 0]
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        state.putInt("page", page.ordinal)
    }

    override fun onResume() {
        super.onResume()
        open(page)
        checkSoon()
    }

    /** Turning the service on or off takes a moment to arrive. */
    private fun checkSoon() {
        window.decorView.postDelayed({ if (shownOn != (service != null)) open(page) else refresh() }, 500)
    }

    private fun open(next: Page) {
        page = next
        shownOn = service != null
        refresh = {}
        val column = Column(this).apply { setPadding(dp(20), dp(20), dp(20), dp(32)) }
        when {
            next == Page.SETTINGS -> column.settings()
            next == Page.PRIVACY -> column.privacy()
            next == Page.NUMBERS -> column.numbers()
            shownOn -> column.home()
            else -> column.setup()
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            isFillViewport = true
            addView(column)
        })
        refresh()
        listenForBack(next != Page.HOME)
    }

    // --- Pages ---

    private fun Column.home() {
        heading(R.string.on, top = 0)
        val picture = put(WeightView(context), top = 8, height = dp(260))
        val state = title("", top = 28)
        val detail = body()
        refresh = {
            val beyond = store.weight(inFeed = false) - store.freeSwipes
            picture.set((beyond / store.swipesToStop).coerceIn(0f, 1f))
            state.text = when {
                beyond < 0f -> ceil(-beyond).toInt().let { resources.getQuantityString(R.plurals.free_left, it, it) }
                beyond >= store.swipesToStop -> getString(R.string.stopped)
                else -> getString(R.string.percent_heavy, (beyond * 100 / store.swipesToStop).toInt())
            }
            val minutes = ceil(beyond / store.recoveryPerMinute).toInt()
            detail.text = listOf(
                if (minutes > 0) resources.getQuantityString(R.plurals.light_in, minutes, minutes) else getString(R.string.then_heavier),
                resources.getQuantityString(R.plurals.today, store.today(), store.today()),
            ).joinToString("\n")
        }
        appSwitches()
        panel { link(R.string.settings) { open(Page.SETTINGS) } }
    }

    private fun Column.setup() {
        put(WeightView(context), height = dp(200)).set(0.5f)
        title(getString(R.string.setup_title), top = 28)
        body(getString(R.string.setup_text))
        heading(R.string.privacy)
        body(getString(R.string.privacy_short))
        panel { link(R.string.privacy_more) { open(Page.PRIVACY) } }
        mainButton(R.string.turn_on) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        body(getString(R.string.restricted), top = 24)
        quietButton(R.string.app_info) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    private fun Column.settings() {
        title(getString(R.string.settings))
        panel(top = 20) {
            slider(R.string.free_swipes, 0, 30, store.freeSwipes, Int::toString) { store.freeSwipes = it }
            slider(R.string.to_stop, 2, 20, store.swipesToStop / 5, { "${it * 5}" }) { store.swipesToStop = it * 5 }
            slider(R.string.recovery, 1, 20, (store.recoveryPerMinute * 4).toInt(), { "${it / 4f}" }) {
                store.recoveryPerMinute = it / 4f
            }
        }
        panel {
            link(R.string.privacy) { open(Page.PRIVACY) }
            link(R.string.numbers) { open(Page.NUMBERS) }
        }
        panel {
            link(R.string.reset, opens = false) {
                confirm(R.string.reset, R.string.reset_text) {
                    store.resetWeight()
                    open(Page.HOME)
                }
            }
            if (service != null) link(R.string.turn_off, opens = false) {
                confirm(R.string.turn_off, R.string.turn_off_text) {
                    service?.disableSelf()
                    page = Page.HOME
                    checkSoon()
                }
            }
        }
    }

    private fun Column.privacy() {
        title(getString(R.string.privacy))
        body(getString(R.string.privacy_text), top = 16)
    }

    private fun Column.numbers() {
        title(getString(R.string.numbers))
        body(getString(R.string.numbers_text))
        val report = body(top = 20).apply { textSize = 14f }
        refresh = { report.text = "Heavy ${packageManager.getPackageInfo(packageName, 0).versionName}\n${Stats.report()}" }
        mainButton(R.string.copy) {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Heavy", report.text))
        }
    }

    private fun Column.appSwitches() {
        heading(R.string.apps)
        panel {
            for (feed in Feed.ALL) switch(feed.name, store.isOn(feed)) { on ->
                store.setOn(feed, on)
                service?.applySettings()
            }
        }
    }

    private fun confirm(title: Int, text: Int, onYes: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(text)
            .setPositiveButton(title) { _, _ -> onYes() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // --- Back ---

    private fun goBack() = open(if (page == Page.SETTINGS || !shownOn) Page.HOME else Page.SETTINGS)

    private fun listenForBack(listen: Boolean) {
        if (Build.VERSION.SDK_INT < 33) return
        onBack?.let(onBackInvokedDispatcher::unregisterOnBackInvokedCallback)
        onBack = if (listen) OnBackInvokedCallback { goBack() } else null
        onBack?.let { onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, it) }
    }

    @Deprecated("Only called before Android 13")
    @SuppressLint("GestureBackNavigation") // Newer versions use the callback above.
    override fun onBackPressed() {
        @Suppress("DEPRECATION")
        if (page == Page.HOME) super.onBackPressed() else goBack()
    }
}
