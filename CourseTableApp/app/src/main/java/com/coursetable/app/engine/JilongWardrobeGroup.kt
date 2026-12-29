package com.coursetable.app.engine

/** 衣橱筛选仅改变列表显示，不改变所选衣装或课表。 */
enum class JilongWardrobeGroup(val label: String) {
    ALL("全部"), CLASSIC("经典"), WEDDING("婚纱"), DAILY("日常"), EASTERN("东方"), EVENING("礼服"), FANTASY("幻想");

    fun includes(outfit: JilongOutfit): Boolean = this == ALL || of(outfit) == this

    companion object {
        fun of(outfit: JilongOutfit): JilongWardrobeGroup = when (outfit) {
            JilongOutfit.SCHOLAR,JilongOutfit.SWIMWEAR,JilongOutfit.PREPPY,JilongOutfit.GOWN,
            JilongOutfit.MAID,JilongOutfit.QIPAO,JilongOutfit.KIMONO,JilongOutfit.KNIGHT -> CLASSIC
            JilongOutfit.WEDDING_WHITE,JilongOutfit.WEDDING_CHINESE,JilongOutfit.WEDDING_STAR,
            JilongOutfit.WEDDING_BLACK -> WEDDING
            JilongOutfit.TIDE,JilongOutfit.MORNING,JilongOutfit.WINTER,JilongOutfit.OFFICE,
            JilongOutfit.WILD,JilongOutfit.GARDEN -> DAILY
            JilongOutfit.IVORY_QIPAO,JilongOutfit.INK_QIPAO,JilongOutfit.SAKURA,JilongOutfit.GODDESS -> EASTERN
            JilongOutfit.MOON,JilongOutfit.SCARLET,JilongOutfit.VELVET,JilongOutfit.SNOW,JilongOutfit.JAZZ -> EVENING
            JilongOutfit.WITCH,JilongOutfit.STEAMPUNK,JilongOutfit.STARSHIP,JilongOutfit.MERMAID,
            JilongOutfit.SCHOLAR_NEW -> FANTASY
        }
    }
}
