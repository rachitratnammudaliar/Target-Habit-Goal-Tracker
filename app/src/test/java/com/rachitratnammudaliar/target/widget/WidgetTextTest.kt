package com.rachitratnammudaliar.target.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetTextTest {
    @Test fun clockShowsHoursAndMinutes() = assertEquals("07:05", WidgetText.clock(7 * 60 + 5))

    @Test fun clockWrapsPastMidnight() = assertEquals("00:30", WidgetText.clock(24 * 60 + 30))

    @Test fun wholeNumbersHaveNoDecimals() {
        assertEquals("3", WidgetText.number(3.0))
        assertEquals("2.5", WidgetText.number(2.5))
    }

    @Test fun amountWithAndWithoutUnit() {
        assertEquals("3 / 10 km", WidgetText.amount(3.0, 10.0, "km"))
        assertEquals("3 / 10", WidgetText.amount(3.0, 10.0, ""))
    }

    @Test fun agoStaysTodayOrGoesToYesterday() {
        assertEquals(6 * 60 + 45 to false, WidgetText.ago(7 * 60, 15))
        assertEquals(23 * 60 + 50 to true, WidgetText.ago(10, 20))
    }
}
