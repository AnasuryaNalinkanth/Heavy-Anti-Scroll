package app.heavy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeightTest {
    private fun required(n: Int) = Weight.required(n.toFloat(), 40)

    @Test fun `it starts light and gets heavier with every swipe`() {
        assertEquals(0.15f, required(0), 1e-4f)
        for (n in 1..40) assertTrue(required(n) > required(n - 1))
    }

    @Test fun `it stays close to the original curve at first`() {
        assertEquals(0.55f, required(10), 0.02f)
        assertEquals(1.09f, required(20), 0.02f)
    }

    @Test fun `the last swipes are very hard and then it stops completely`() {
        assertTrue(required(39) > 20f)
        assertEquals(Float.POSITIVE_INFINITY, required(40), 0f)
        assertEquals(Float.POSITIVE_INFINITY, required(1000), 0f)
    }

    @Test fun `free swipes are never heavier than the start`() = assertEquals(0.15f, required(-10), 1e-4f)

    @Test fun `a shorter way to the stop is steeper but ends the same`() {
        assertEquals(Weight.required(20f, 40), Weight.required(10f, 20), 1e-4f)
        assertEquals(Float.POSITIVE_INFINITY, Weight.required(20f, 20), 0f)
    }

    @Test fun `at first the picture follows the finger exactly`() {
        assertEquals(0.1f, Weight.pictureShift(0.1f, required(0)), 1e-4f)
    }

    @Test fun `it never breaks loose, however far you drag`() {
        assertEquals(Weight.PICTURE_TRAVEL, Weight.pictureShift(required(20), required(20)), 1e-4f)
        assertEquals(2 * Weight.PICTURE_TRAVEL, Weight.pictureShift(2 * required(20), required(20)), 1e-4f)
    }

    @Test fun `at the full stop it only gives a little, however long you drag`() {
        val short = Weight.pictureShift(0.3f, Float.POSITIVE_INFINITY)
        val long = Weight.pictureShift(50f, Float.POSITIVE_INFINITY)
        assertTrue(short > 0f && long > short && long <= 0.02f)
        assertEquals(0f, Weight.pictureShift(0f, Float.POSITIVE_INFINITY), 0f)
    }
}
