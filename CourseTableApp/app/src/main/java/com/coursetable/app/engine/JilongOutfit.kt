package com.coursetable.app.engine

/** 衣橱只是专属外观偏好，不是身份验证或课程数据。稳定枚举名用于本地迁移。 */
enum class JilongOutfit(val title: String, val subtitle: String, val description: String) {
    SCHOLAR("星辰贤者 · 原装", "星辰贤者", "银发枝角，星辰图书馆的经典白金学者袍。"),
    SWIMWEAR("海风·踏浪 · 比基尼", "海风·踏浪", "晴日海湾，清爽的两件式比基尼与银白长发。"),
    PREPPY("春樱·JK制服", "春樱", "春日樱花河畔，白色水手服、深蓝水手领、红领巾与百褶裙。"),
    GOWN("星宴·华章 · 礼服", "星宴·华章", "红玫瑰金色舞厅，华贵礼裙与优雅旋舞。");

    companion object {
        fun restore(saved: String?): JilongOutfit = values().firstOrNull { it.name == saved } ?: SCHOLAR
        fun canOpen(unlocked: Boolean, theme: ThemeChoice): Boolean = unlocked && theme == ThemeChoice.JILONG
    }
}
