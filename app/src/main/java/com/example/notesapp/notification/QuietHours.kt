package com.example.notesapp.notification

import java.util.Calendar
import java.util.TimeZone

/**
 * 提醒免打扰区间。
 *
 * 支持两种模式：
 *
 * 1. [Mode.DAILY] 每天固定时段，例如「每天 22:00 → 次日 08:00」不提醒。
 *    只看一天内的时分，可跨零点。
 * 2. [Mode.RANGE] 一周内的连续区间，例如「周一 05:00 → 周五 17:00」不提醒，
 *    周末正常提醒。指定起止星期几。
 *
 * ## 判定规则
 * 区间为**左闭右开** `[start, end)`：恰好在结束时刻的提醒会正常发出，
 * 因为用户期待「17:00 开始恢复提醒」而不是「17:00 还静默」。
 *
 * ## 为什么压平到一维
 * 跨零点、跨周都可以统一成「一周内的分钟数」这条数轴上的线段：
 * `(周几-1) * 1440 + 时 * 60 + 分`，取值 0..10079。
 * 起点 >= 终点表示跨过周期边界，拆成 `[start, 周期末)` 与 `[0, end)` 两段。
 *
 * 本类型是纯数据 + 纯函数，不依赖 Android，可直接单元测试。
 */
data class QuietHours(
    val enabled: Boolean = false,
    val mode: Mode = Mode.DAILY,
    /** 起始星期（1=周一 .. 7=周日）。DAILY 模式忽略 */
    val startDay: Int = 1,
    val startHour: Int = 22,
    val startMinute: Int = 0,
    /** 结束星期（1=周一 .. 7=周日）。DAILY 模式忽略 */
    val endDay: Int = 1,
    val endHour: Int = 8,
    val endMinute: Int = 0
) {

    init {
        // 构造函数里兜住越界值：这些字段来自持久化与 UI，任一处出错都不该让判定崩溃
        require(startDay in 1..7) { "startDay 必须在 1..7" }
        require(endDay in 1..7) { "endDay 必须在 1..7" }
        require(startHour in 0..23) { "startHour 必须在 0..23" }
        require(endHour in 0..23) { "endHour 必须在 0..23" }
        require(startMinute in 0..59) { "startMinute 必须在 0..59" }
        require(endMinute in 0..59) { "endMinute 必须在 0..59" }
    }

    enum class Mode(val id: String) {
        DAILY("daily"),
        RANGE("range");

        companion object {
            fun fromId(id: String?): Mode = entries.firstOrNull { it.id == id } ?: DAILY
        }
    }

    /**
     * 判断 [nowMillis] 时刻是否需要静默（不发出提醒）。
     *
     * @param timeZone 用于把时间戳换算成「本地周几/时分」。测试可传入固定时区，
     *        避免结果随运行环境变化。
     */
    fun isQuietAt(nowMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Boolean {
        if (!enabled) return false

        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        // Calendar.DAY_OF_WEEK：1=周日 .. 7=周六，转成 ISO 的 1=周一 .. 7=周日
        val calendarDay = cal.get(Calendar.DAY_OF_WEEK)
        val isoDay = if (calendarDay == Calendar.SUNDAY) 7 else calendarDay - 1
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        return when (mode) {
            Mode.DAILY -> {
                val start = startHour * 60 + startMinute
                val end = endHour * 60 + endMinute
                isInWindow(start, end, minuteOfDay, MINUTES_PER_DAY)
            }

            Mode.RANGE -> {
                val point = (isoDay - 1) * MINUTES_PER_DAY + minuteOfDay
                val start = (startDay - 1) * MINUTES_PER_DAY + startHour * 60 + startMinute
                val end = (endDay - 1) * MINUTES_PER_DAY + endHour * 60 + endMinute
                isInWindow(start, end, point, MINUTES_PER_WEEK)
            }
        }
    }

    /**
     * 左闭右开区间判定，[wrap] 是该模式下一圈的分钟数（一天或一周）。
     *
     * - start == end：视为**空区间**，不静默任何时刻。
     *   用户误把起止设成同一时刻时，宁可照常提醒也不要彻底收不到通知。
     * - start < end：`[start, end)`
     * - start > end：跨过周期边界，即 `[start, wrap)` 或 `[0, end)`
     */
    private fun isInWindow(start: Int, end: Int, point: Int, wrap: Int): Boolean {
        if (start == end) return false
        return if (start < end) {
            point in start until end
        } else {
            point >= start || point < end
        }
    }

    /** 区间在一天内跨越的分钟数，UI 可用来显示「共 N 小时」 */
    fun durationMinutes(): Int {
        val startMin = startHour * 60 + startMinute
        val endMin = endHour * 60 + endMinute
        return when (mode) {
            Mode.DAILY -> if (startMin == endMin) 0
            else if (startMin < endMin) endMin - startMin
            else MINUTES_PER_DAY - startMin + endMin

            Mode.RANGE -> {
                val start = (startDay - 1) * MINUTES_PER_DAY + startMin
                val end = (endDay - 1) * MINUTES_PER_DAY + endMin
                if (start == end) 0
                else if (start < end) end - start
                else MINUTES_PER_WEEK - start + end
            }
        }
    }

    companion object {
        const val MINUTES_PER_DAY = 24 * 60
        const val MINUTES_PER_WEEK = 7 * MINUTES_PER_DAY
    }
}
