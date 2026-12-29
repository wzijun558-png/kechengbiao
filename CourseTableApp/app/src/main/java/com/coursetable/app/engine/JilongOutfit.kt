package com.coursetable.app.engine

/** 衣橱只是专属外观偏好，不是身份验证或课程数据。稳定枚举名用于本地迁移。 */
enum class JilongOutfit(val title: String, val subtitle: String, val description: String) {
    SCHOLAR("星辰贤者 · 原装", "星辰贤者", "银发枝角，星辰图书馆的经典白金学者袍。"),
    SWIMWEAR("海风·踏浪 · 泳装", "海风·踏浪", "碧蓝海湾的踏浪瞬间，清凉运动泳装与高马尾。"),
    PREPPY("星院·书香 · 学院制服", "星院·书香", "秋日银杏校园，奶白开衫、酒红格裙与书香日常。"),
    GOWN("星宴·华章 · 礼服", "星宴·华章", "红玫瑰金色舞厅，华贵礼裙与优雅旋舞。");

    companion object {
        fun restore(saved: String?): JilongOutfit = values().firstOrNull { it.name == saved } ?: SCHOLAR
        fun canOpen(unlocked: Boolean, theme: ThemeChoice): Boolean = unlocked && theme == ThemeChoice.JILONG
    }
}
