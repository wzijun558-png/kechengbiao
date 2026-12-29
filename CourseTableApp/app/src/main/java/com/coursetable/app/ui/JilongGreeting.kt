package com.coursetable.app.ui

/** 本机时钟问候，不访问网络或个人日历。 */
object JilongGreeting {
    fun forHour(hour: Int): String = when (hour.coerceIn(0,23)) {
        in 5..10 -> "早安"
        in 11..13 -> "午安"
        in 14..17 -> "下午好"
        in 18..22 -> "晚安"
        else -> "夜深了"
    }
}
