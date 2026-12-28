package app.heavy

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import java.time.LocalDate
import kotlin.math.max

/** Everything that is saved: the weight, its time, today's count and the settings. */
class Store(private val context: Context) {
    private val prefs = context.getSharedPreferences("heavy", Context.MODE_PRIVATE)

    // --- Settings ---

    var freeSwipes: Int
        get() = prefs.getInt("free", Weight.DEFAULT_FREE_SWIPES)
        set(value) = prefs.edit().putInt("free", value).apply()

    var swipesToStop: Int
        get() = prefs.getInt("toStop", Weight.DEFAULT_SWIPES_TO_STOP)
        set(value) = prefs.edit().putInt("toStop", value).apply()

    var recoveryPerMinute: Float
        get() = prefs.getFloat("recovery", 1f)
        set(value) = prefs.edit().putFloat("recovery", value).apply()

    fun isOn(feed: Feed) = prefs.getBoolean("on.${feed.key}", true)

    fun setOn(feed: Feed, on: Boolean) = prefs.edit().putBoolean("on.${feed.key}", on).apply()

    // --- Weight, shared by all feeds, in swipes ---

    /** The weight at the last time in a feed. */
    private val saved get() = prefs.getFloat("weight", 0f)

    /** The weight now, with the time away taken off if no feed is open. */
    fun weight(inFeed: Boolean): Float =
        if (inFeed) saved else Recovery.recover(saved, Recovery.awayMs(lastMoment(), now()), recoveryPerMinute)

    /** Zero or less while swipes are still free. */
    fun beyondFree(): Float = saved - freeSwipes

    fun required(): Float =
        if (beyondFree() < 0f) Weight.FREE else Weight.required(beyondFree(), swipesToStop)

    /** So heavy that the way around, a drag on the button column, has to be closed too. */
    fun nearlyStopped() = required() > Weight.COVER_ALL_ABOVE

    fun enterFeed() = save(weight(inFeed = false))

    /** Also called now and then inside a feed, so that a killed service loses no time. */
    fun stillInFeed() = save(saved)

    fun countSwipe() = add(1)

    fun uncountSwipe() = add(-1)

    private fun add(swipes: Int) {
        val count = max(today() + swipes, 0)
        save((saved + swipes).coerceIn(0f, (freeSwipes + swipesToStop).toFloat()))
        prefs.edit().putLong("day", LocalDate.now().toEpochDay()).putInt("today", count).apply()
    }

    fun today(): Int = if (prefs.getLong("day", 0) == LocalDate.now().toEpochDay()) prefs.getInt("today", 0) else 0

    fun resetWeight() = save(0f)

    private fun save(weight: Float) {
        val now = now()
        prefs.edit()
            .putFloat("weight", weight)
            .putLong("wall", now.wallMs)
            .putLong("sinceBoot", now.sinceBootMs)
            .putInt("boot", now.boot)
            .apply()
    }

    private fun lastMoment() =
        Moment(prefs.getLong("wall", 0), prefs.getLong("sinceBoot", 0), prefs.getInt("boot", -1))

    private fun now() = Moment(
        System.currentTimeMillis(),
        SystemClock.elapsedRealtime(),
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0),
    )
}
