package com.coursetable.app.engine

/** 衣橱只是专属外观偏好，不是身份验证或课程数据。稳定枚举名用于本地迁移。 */
enum class JilongOutfit(val title: String, val subtitle: String, val description: String) {
    SCHOLAR("星辰贤者 · 原装", "星辰贤者", "银发枝角，星辰图书馆的经典白金学者袍。"),
    SWIMWEAR("海风·踏浪 · 比基尼", "海风·踏浪", "晴日海湾，清爽的两件式比基尼与银白长发。"),
    PREPPY("春樱·JK制服", "春樱", "春日樱花河畔，白色水手服、深蓝水手领、红领巾与百褶裙。"),
    GOWN("星宴·华章 · 礼服", "星宴·华章", "红玫瑰金色舞厅，华贵礼裙与优雅旋舞。"),
    MAID("午后·甜点女仆", "午后·甜点", "黑白蕾丝女仆长裙、围裙与法式甜点茶室。"),
    QIPAO("玉庭·旗袍", "玉庭·雅韵", "翡翠白金旗袍与清幽中式庭院。"),
    KIMONO("鹤灯·和服", "鹤灯·花宵", "蓝粉鹤纹和服，灯笼与花园相映。"),
    KNIGHT("银誓·骑士", "银誓·守护", "银蓝幻想骑士铠甲，守护星辰与城堡。");

    companion object {
        fun restore(saved: String?): JilongOutfit = values().firstOrNull { it.name == saved } ?: SCHOLAR
        fun canOpen(unlocked: Boolean, theme: ThemeChoice): Boolean = unlocked && theme == ThemeChoice.JILONG
    }
}
