package com.example.notesapp.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * [QuietHours] 的单元测试。
 *
 * 固定使用 UTC 时区构造时间点，避免测试结果随运行机器时区变化。
 * 每个用例都构造一个真实时间戳，走完整的「时间戳 → 周几/时分 → 区间判定」链路，
 * 而不是直接测内部函数，以覆盖真实的调用路径。
 */
class QuietHoursTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    /** 构造 2025-06-02（周一）起算第 [dayOffset] 天、[hour]:[minute] 的 UTC 时间戳 */
    private fun tsMonday(dayOffset: Int, hour: Int, minute: Int = 0): Long {
        val cal = Calendar.getInstance(utc).apply {
            clear()
            set(2025, Calendar.JUNE, 2 + dayOffset, hour, minute, 0)
        }
        return cal.timeInMillis
    }

    // ===== 用户需求的场景：周一 05:00 → 周五 17:00 =====

    private fun weeklyRange() = QuietHours(
        enabled = true,
        mode = QuietHours.Mode.RANGE,
        startDay = 1, startHour = 5, startMinute = 0,
        endDay = 5, endHour = 17, endMinute = 0
    )

    @Test
    fun `跨天区间_起点开始静默`() {
        assertTrue(weeklyRange().isQuietAt(tsMonday(0, 5, 0), utc))
    }

    @Test
    fun `跨天区间_起点前一分钟正常提醒`() {
        assertFalse(weeklyRange().isQuietAt(tsMonday(0, 4, 59), utc))
    }

    @Test
    fun `跨天区间_区间中间静默`() {
        assertTrue(weeklyRange().isQuietAt(tsMonday(1, 12), utc))
        assertTrue(weeklyRange().isQuietAt(tsMonday(2, 12), utc))
    }

    @Test
    fun `跨天区间_终点前一分钟仍静默`() {
        assertTrue(weeklyRange().isQuietAt(tsMonday(4, 16, 59), utc))
    }

    @Test
    fun `跨天区间_终点当刻恢复正常提醒_左闭右开`() {
        assertFalse(weeklyRange().isQuietAt(tsMonday(4, 17, 0), utc))
    }

    @Test
    fun `跨天区间_周末正常提醒`() {
        assertFalse(weeklyRange().isQuietAt(tsMonday(5, 12), utc))
        assertFalse(weeklyRange().isQuietAt(tsMonday(6, 12), utc))
    }

    // ===== 每天固定时段，跨零点 =====

    private fun dailyOvernight() = QuietHours(
        enabled = true,
        mode = QuietHours.Mode.DAILY,
        startHour = 22, startMinute = 0,
        endHour = 8, endMinute = 0
    )

    @Test
    fun `每天时段_跨零点前后都静默`() {
        assertTrue(dailyOvernight().isQuietAt(tsMonday(0, 22, 0), utc))
        assertTrue(dailyOvernight().isQuietAt(tsMonday(0, 23, 30), utc))
        assertTrue(dailyOvernight().isQuietAt(tsMonday(1, 0, 0), utc))
        assertTrue(dailyOvernight().isQuietAt(tsMonday(1, 7, 59), utc))
    }

    @Test
    fun `每天时段_白天正常提醒`() {
        assertFalse(dailyOvernight().isQuietAt(tsMonday(0, 21, 59), utc))
        assertFalse(dailyOvernight().isQuietAt(tsMonday(1, 8, 0), utc))
        assertFalse(dailyOvernight().isQuietAt(tsMonday(1, 12, 0), utc))
    }

    @Test
    fun `每天时段_每天都生效`() {
        // 周日 23:00 也应当静默，说明不限于某一星期几
        assertTrue(dailyOvernight().isQuietAt(tsMonday(6, 23, 0), utc))
    }

    // ===== 跨周边界 =====

    @Test
    fun `跨周区间_周六晚到周一早`() {
        val q = QuietHours(
            enabled = true,
            mode = QuietHours.Mode.RANGE,
            startDay = 6, startHour = 20, startMinute = 0,
            endDay = 1, endHour = 6, endMinute = 0
        )
        assertFalse(q.isQuietAt(tsMonday(5, 19, 59), utc)) // 周六 19:59
        assertTrue(q.isQuietAt(tsMonday(5, 20, 0), utc))   // 周六 20:00
        assertTrue(q.isQuietAt(tsMonday(6, 12, 0), utc))   // 周日 12:00
        assertTrue(q.isQuietAt(tsMonday(7, 5, 59), utc))   // 下周一 05:59（dayOffset=7）
        assertFalse(q.isQuietAt(tsMonday(7, 6, 0), utc))   // 下周一 06:00
    }

    // ===== 边界与关闭 =====

    @Test
    fun `未启用时任何时刻都不静默`() {
        val q = weeklyRange().copy(enabled = false)
        assertFalse(q.isQuietAt(tsMonday(2, 12), utc))
    }

    @Test
    fun `起止时刻相同视为空区间_避免误设成全天静默`() {
        val q = QuietHours(
            enabled = true,
            mode = QuietHours.Mode.DAILY,
            startHour = 10, endHour = 10
        )
        for (hour in listOf(0, 10, 12, 23)) {
            assertFalse("hour=$hour 不应静默", q.isQuietAt(tsMonday(0, hour), utc))
        }
    }

    @Test
    fun `时长计算_跨天区间`() {
        // 周一 05:00 → 周五 17:00 = 4 天 + 12 小时 = 4*1440 + 720 = 6480 分钟
        assertEquals(4 * 1440 + 720, weeklyRange().durationMinutes())
    }

    @Test
    fun `时长计算_每天跨零点时段`() {
        // 22:00 → 次日 08:00 = 10 小时
        assertEquals(600, dailyOvernight().durationMinutes())
    }

    @Test
    fun `时长计算_起止相同为零`() {
        assertEquals(0, QuietHours(startHour = 10, endHour = 10).durationMinutes())
    }

    @Test
    fun `模式解析_未知值回退为每天`() {
        assertEquals(QuietHours.Mode.DAILY, QuietHours.Mode.fromId("unknown"))
        assertEquals(QuietHours.Mode.DAILY, QuietHours.Mode.fromId(null))
        assertEquals(QuietHours.Mode.RANGE, QuietHours.Mode.fromId("range"))
    }
}
