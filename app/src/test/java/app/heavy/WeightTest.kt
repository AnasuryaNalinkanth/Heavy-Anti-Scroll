package app.heavy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeightTest {
    @Test fun `the curve starts light, rises evenly and stops at the limit`() {
        assertEquals(0.15f, Weight.required(0), 1e-4f)
        assertEquals(0.55f, Weight.required(10), 1e-4f)
        assertEquals(Weight.MAX, Weight.required(1000), 0f)
    }

    @Test fun `at first the picture follows the finger exactly`() {
        assertEquals(0.1f, Weight.pictureShift(0.1f, Weight.required(0)), 1e-4f)
    }

    @Test fun `every swipe makes the same drag move the picture less, but never not at all`() {
        var last = Float.MAX_VALUE
        for (n in 0..71) {
            val shift = Weight.pictureShift(0.1f, Weight.required(n))
            assertTrue(shift < last && shift > 0f)
            last = shift
        }
    }

    @Test fun `there is no jump when it breaks loose`() {
        val required = Weight.required(20)
        assertEquals(Weight.PICTURE_TRAVEL, Weight.pictureShift(required, required), 1e-4f)
        assertEquals(Weight.PICTURE_TRAVEL + 0.1f, Weight.pictureShift(required + 0.1f, required), 1e-4f)
    }
}
