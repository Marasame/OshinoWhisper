package com.kaoyan.bell.core.domain

/**
 * One-click bell-schedule templates. Selecting one replaces the group's time slots with
 * a complete labelled schedule; the user then assigns ringtones per slot (or edits freely).
 *
 * All templates share the frame: 8:30 第一节课开始 / 12:00 午休 / 12:00-14:00 午休 /
 * 18:00-19:00 晚餐 / 19:30-23:00 晚自习. Times are "HH:mm".
 */
enum class BellTemplate(
    val title: String,
    val description: String,
    private val entries: List<Pair<String, String>>,
) {
    HIGH_SCHOOL(
        title = "高中课程模式",
        description = "45分钟一节课 · 课间10分钟 · 大课间 · 眼保健操 · 晚自习1.5h一节",
        entries = listOf(
            "08:30" to "第1节上课铃",
            "09:15" to "第1节下课铃",
            "09:25" to "第2节上课铃",
            "10:10" to "第2节下课铃·大课间",
            "10:15" to "眼保健操",
            "10:25" to "第3节上课铃",
            "11:10" to "第3节下课铃",
            "11:20" to "第4节上课铃",
            "12:00" to "第4节下课铃·午休",
            "14:00" to "下午第1节上课铃",
            "14:45" to "下午第1节下课铃",
            "14:55" to "下午第2节上课铃",
            "15:40" to "下午第2节下课铃·大课间",
            "15:45" to "眼保健操",
            "15:55" to "下午第3节上课铃",
            "16:40" to "下午第3节下课铃",
            "16:50" to "下午第4节上课铃",
            "17:35" to "下午第4节下课铃",
            "18:00" to "晚餐铃",
            "19:30" to "晚自习上课铃",
            "21:00" to "晚自习下课铃",
            "21:10" to "晚自习上课铃",
            "22:40" to "晚自习下课铃",
            "22:45" to "眼保健操",
        ),
    ),
    RESEARCH(
        title = "研究工作模式",
        description = "工作60分钟 · 休息20分钟 · 午休/晚餐/晚自习时间固定",
        entries = listOf(
            "08:30" to "开始工作",
            "09:30" to "休息",
            "09:50" to "继续工作",
            "10:50" to "休息",
            "11:10" to "继续工作",
            "12:00" to "午休",
            "14:00" to "开始工作",
            "15:00" to "休息",
            "15:20" to "继续工作",
            "16:20" to "休息",
            "16:40" to "继续工作",
            "17:40" to "休息",
            "18:00" to "晚餐",
            "19:30" to "开始工作",
            "20:30" to "休息",
            "20:50" to "继续工作",
            "21:50" to "休息",
            "22:10" to "继续工作",
            "23:00" to "结束",
        ),
    ),
    POMODORO(
        title = "番茄钟模式",
        description = "工作25分钟 · 休息5分钟 · 三个番茄后长休20分钟",
        entries = listOf(
            "08:30" to "第1番茄开始",
            "08:55" to "休息5分钟",
            "09:00" to "第2番茄开始",
            "09:25" to "休息5分钟",
            "09:30" to "第3番茄开始",
            "09:55" to "长休息20分钟",
            "10:15" to "第4番茄开始",
            "10:40" to "休息5分钟",
            "10:45" to "第5番茄开始",
            "11:10" to "休息5分钟",
            "11:15" to "第6番茄开始",
            "11:40" to "长休息20分钟",
            "12:00" to "午休",
            "14:00" to "第1番茄开始",
            "14:25" to "休息5分钟",
            "14:30" to "第2番茄开始",
            "14:55" to "休息5分钟",
            "15:00" to "第3番茄开始",
            "15:25" to "长休息20分钟",
            "15:45" to "第4番茄开始",
            "16:10" to "休息5分钟",
            "16:15" to "第5番茄开始",
            "16:40" to "休息5分钟",
            "16:45" to "第6番茄开始",
            "17:10" to "长休息20分钟",
            "17:30" to "第7番茄开始",
            "17:55" to "休息",
            "18:00" to "晚餐",
            "19:30" to "第1番茄开始",
            "19:55" to "休息5分钟",
            "20:00" to "第2番茄开始",
            "20:25" to "休息5分钟",
            "20:30" to "第3番茄开始",
            "20:55" to "长休息20分钟",
            "21:15" to "第4番茄开始",
            "21:40" to "休息5分钟",
            "21:45" to "第5番茄开始",
            "22:10" to "休息5分钟",
            "22:15" to "第6番茄开始",
            "22:40" to "长休息20分钟",
            "23:00" to "结束",
        ),
    ),
    ;

    /** Builds (label, timeMinutes) pairs for this template. */
    fun buildSlots(): List<Pair<String, Int>> = entries.map { (hhmm, label) ->
        val parts = hhmm.split(":")
        label to (parts[0].toInt() * 60 + parts[1].toInt())
    }
}
