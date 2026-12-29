package com.coursetable.app.engine

/** 衣橱只是专属外观偏好，不是身份验证或课程数据。稳定枚举名用于本地迁移。 */
enum class JilongOutfit(val title: String, val subtitle: String, val description: String) {
    SCHOLAR("星辰贤者 · 原装", "星辰贤者", "银发枝角，星辰图书馆的经典白金学者袍。"),
    SWIMWEAR("月海·踏浪 · 泳装", "月海·踏浪", "海风与清澈翡翠的夏日装扮。"),
    PREPPY("星院·书香 · 学院制服", "星院·书香", "白龙贤者的学院风日常搭配。"),
    GOWN("星宴·华章 · 礼服", "星宴·华章", "深夜星辉与珠宝点缀的典礼长裙。");

    companion object {
        fun restore(saved: String?): JilongOutfit = values().firstOrNull { it.name == saved } ?: SCHOLAR
        fun canOpen(unlocked: Boolean, theme: ThemeChoice): Boolean = unlocked && theme == ThemeChoice.JILONG
    }
}
