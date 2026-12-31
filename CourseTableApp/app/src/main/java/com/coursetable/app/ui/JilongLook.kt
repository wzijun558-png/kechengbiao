package com.coursetable.app.ui

import android.content.Context
import android.graphics.Color
import androidx.annotation.DrawableRes
import androidx.annotation.StyleRes
import androidx.core.graphics.ColorUtils
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.JilongOutfit

/** 每套衣服独立的全局主题，原有枚举键保持稳定。仅当前已解锁专属主题可加载。 */
enum class JilongLook(
    val outfit: JilongOutfit,
    @StyleRes val themeRes: Int,
    @DrawableRes val bannerRes: Int,
    @DrawableRes val sceneRes: Int,
    val sceneTitle: String,
    val primary: Int,
    val surface: Int,
    val frame: Int,
    val accent: Int,
    val motif: Motif,
    val hueOffset: Float,
    val wash: Float,
    @DrawableRes val chibiRes: Int = R.drawable.jilong_chibi,
    @DrawableRes val freeDayChibiRes: Int = R.drawable.jilong_chibi_sleep,
    @DrawableRes private val alternateAsset: Int = 0
) {
    SCHOLAR(JilongOutfit.SCHOLAR, R.style.Theme_CourseTable_Jilong, R.drawable.jilong_header, R.drawable.jilong_scene, "星辰图书馆", 0xFF382E4F.toInt(), 0xFFFCF9F3.toInt(), 0xFFB48C49.toInt(), 0xFFD0AB72.toInt(), Motif.STAR, 0.0f, 0.18f, alternateAsset = R.drawable.jilong_scholar_light),
    SWIMWEAR(JilongOutfit.SWIMWEAR, R.style.Theme_CourseTable_JilongSwim, R.drawable.jilong_swimwear, R.drawable.jilong_bg_swimwear, "碧海晴湾", 0xFF155F66.toInt(), 0xFFEDF9F5.toInt(), 0xFF3C9694.toInt(), 0xFFD2A975.toInt(), Motif.WAVE, 32.0f, 0.21f, chibiRes = R.drawable.jilong_chibi_swimwear, freeDayChibiRes = R.drawable.jilong_chibi_swimwear, alternateAsset = R.drawable.jilong_swimwear_light),
    PREPPY(JilongOutfit.PREPPY, R.style.Theme_CourseTable_JilongPreppy, R.drawable.jilong_preppy, R.drawable.jilong_bg_preppy, "春樱河畔", 0xFF333E65.toInt(), 0xFFFFF5F6.toInt(), 0xFFC1758D.toInt(), 0xFF66789E.toInt(), Motif.SAKURA, 68.0f, 0.19f, chibiRes = R.drawable.jilong_chibi_preppy, freeDayChibiRes = R.drawable.jilong_chibi_preppy, alternateAsset = R.drawable.jilong_preppy_light),
    GOWN(JilongOutfit.GOWN, R.style.Theme_CourseTable_JilongGown, R.drawable.jilong_gown, R.drawable.jilong_bg_gown, "玫瑰舞厅", 0xFF742D45.toInt(), 0xFFFFF5ED.toInt(), 0xFFB36A66.toInt(), 0xFFCCA46B.toInt(), Motif.ROSE, 107.0f, 0.19f, chibiRes = R.drawable.jilong_chibi_gown, freeDayChibiRes = R.drawable.jilong_chibi_gown, alternateAsset = R.drawable.jilong_gown_light),
    MAID(JilongOutfit.MAID, R.style.Theme_CourseTable_JilongMaid, R.drawable.jilong_maid, R.drawable.jilong_bg_maid, "午后茶室", 0xFF493E45.toInt(), 0xFFFFF8F0.toInt(), 0xFF977568.toInt(), 0xFFD9B69C.toInt(), Motif.LACE, 142.0f, 0.17f, chibiRes = R.drawable.jilong_chibi_maid, freeDayChibiRes = R.drawable.jilong_chibi_maid, alternateAsset = R.drawable.jilong_maid_light),
    QIPAO(JilongOutfit.QIPAO, R.style.Theme_CourseTable_JilongQipao, R.drawable.jilong_qipao, R.drawable.jilong_bg_qipao, "翡翠玉庭", 0xFF245C50.toInt(), 0xFFF4FAEE.toInt(), 0xFF6C946D.toInt(), 0xFFC6A36E.toInt(), Motif.BAMBOO, 188.0f, 0.22f, chibiRes = R.drawable.jilong_chibi_qipao, freeDayChibiRes = R.drawable.jilong_chibi_qipao, alternateAsset = R.drawable.jilong_qipao_light),
    KIMONO(JilongOutfit.KIMONO, R.style.Theme_CourseTable_JilongKimono, R.drawable.jilong_kimono, R.drawable.jilong_bg_kimono, "鹤灯花宵", 0xFF494A79.toInt(), 0xFFFAF3FC.toInt(), 0xFFA385BA.toInt(), 0xFFD3A0B1.toInt(), Motif.CRANE, 231.0f, 0.22f, chibiRes = R.drawable.jilong_chibi_kimono, freeDayChibiRes = R.drawable.jilong_chibi_kimono, alternateAsset = R.drawable.jilong_kimono_light),
    KNIGHT(JilongOutfit.KNIGHT, R.style.Theme_CourseTable_JilongKnight, R.drawable.jilong_knight, R.drawable.jilong_bg_knight, "银誓城堡", 0xFF314F70.toInt(), 0xFFF1F7FC.toInt(), 0xFF7897B2.toInt(), 0xFFB8CBDC.toInt(), Motif.SHIELD, 281.0f, 0.2f, chibiRes = R.drawable.jilong_chibi_knight, freeDayChibiRes = R.drawable.jilong_chibi_knight, alternateAsset = R.drawable.jilong_knight_light),
    WEDDING_WHITE(JilongOutfit.WEDDING_WHITE, R.style.Theme_CourseTable_JilongWeddingWhite, R.drawable.jilong_wedding_white, R.drawable.jilong_bg_wedding_white, "白玫誓约", 0xFF64566E.toInt(), 0xFFFBF9F3.toInt(), 0xFFB4A477.toInt(), 0xFFE5D9B8.toInt(), Motif.LILY, 15.0f, 0.2f, R.drawable.jilong_chibi_wedding_white, R.drawable.jilong_chibi_wedding_white, R.drawable.jilong_wedding_white_light),
    WEDDING_CHINESE(JilongOutfit.WEDDING_CHINESE, R.style.Theme_CourseTable_JilongWeddingChinese, R.drawable.jilong_wedding_chinese, R.drawable.jilong_bg_wedding_chinese, "凤栖红妆", 0xFF7B2929.toInt(), 0xFFFFF6EB.toInt(), 0xFFB54D40.toInt(), 0xFFD4AA64.toInt(), Motif.KNOT, 55.0f, 0.2f, R.drawable.jilong_chibi_wedding_chinese, R.drawable.jilong_chibi_wedding_chinese, R.drawable.jilong_wedding_chinese_light),
    WEDDING_STAR(JilongOutfit.WEDDING_STAR, R.style.Theme_CourseTable_JilongWeddingStar, R.drawable.jilong_wedding_star, R.drawable.jilong_bg_wedding_star, "星河誓庭", 0xFF44426D.toInt(), 0xFFF8F5FD.toInt(), 0xFF9B88C5.toInt(), 0xFFDBC0E6.toInt(), Motif.COMET, 103.0f, 0.2f, R.drawable.jilong_chibi_wedding_star, R.drawable.jilong_chibi_wedding_star, R.drawable.jilong_wedding_star_light),
    WEDDING_BLACK(JilongOutfit.WEDDING_BLACK, R.style.Theme_CourseTable_JilongWeddingBlack, R.drawable.jilong_wedding_black, R.drawable.jilong_bg_wedding_black, "墨夜玫园", 0xFF382E45.toInt(), 0xFFFAF3F7.toInt(), 0xFF796079.toInt(), 0xFFB68C9D.toInt(), Motif.GOTHIC, 153.0f, 0.2f, R.drawable.jilong_chibi_wedding_black, R.drawable.jilong_chibi_wedding_black, R.drawable.jilong_wedding_black_light),
    TIDE(JilongOutfit.TIDE, R.style.Theme_CourseTable_JilongTide, R.drawable.jilong_tide, R.drawable.jilong_bg_tide, "碧潮沙湾", 0xFF126863.toInt(), 0xFFEFFAF5.toInt(), 0xFF4C9B8E.toInt(), 0xFFD9BC87.toInt(), Motif.PEARL, 5.0f, .20f, R.drawable.jilong_chibi_tide, R.drawable.jilong_chibi_tide, alternateAsset = R.drawable.jilong_tide_light),
    MOON(JilongOutfit.MOON, R.style.Theme_CourseTable_JilongMoon, R.drawable.jilong_moon, R.drawable.jilong_bg_moon, "月色露台", 0xFF3C365F.toInt(), 0xFFF9F6FD.toInt(), 0xFF8577B1.toInt(), 0xFFD6C2E4.toInt(), Motif.MOON, 20.0f, .20f, R.drawable.jilong_chibi_moon, R.drawable.jilong_chibi_moon, alternateAsset = R.drawable.jilong_moon_light),
    SCARLET(JilongOutfit.SCARLET, R.style.Theme_CourseTable_JilongScarlet, R.drawable.jilong_scarlet, R.drawable.jilong_bg_scarlet, "流金舞厅", 0xFF822D38.toInt(), 0xFFFFF5EC.toInt(), 0xFFB25A57.toInt(), 0xFFD3AB6C.toInt(), Motif.FLAME, 44.0f, .20f, R.drawable.jilong_chibi_scarlet, R.drawable.jilong_chibi_scarlet, alternateAsset = R.drawable.jilong_scarlet_light),
    IVORY_QIPAO(JilongOutfit.IVORY_QIPAO, R.style.Theme_CourseTable_JilongIvoryQipao, R.drawable.jilong_ivory_qipao, R.drawable.jilong_bg_ivory_qipao, "江南水庭", 0xFF3F635A.toInt(), 0xFFF8FBF1.toInt(), 0xFF83A083.toInt(), 0xFFD1B985.toInt(), Motif.JADENODE, 60.0f, .20f, R.drawable.jilong_chibi_ivory_qipao, R.drawable.jilong_chibi_ivory_qipao, alternateAsset = R.drawable.jilong_ivory_qipao_light),
    INK_QIPAO(JilongOutfit.INK_QIPAO, R.style.Theme_CourseTable_JilongInkQipao, R.drawable.jilong_ink_qipao, R.drawable.jilong_bg_ink_qipao, "墨韵茶阁", 0xFF4D4438.toInt(), 0xFFFFF8EC.toInt(), 0xFF97754E.toInt(), 0xFFD3B77F.toInt(), Motif.TEA, 82.0f, .20f, R.drawable.jilong_chibi_ink_qipao, R.drawable.jilong_chibi_ink_qipao, alternateAsset = R.drawable.jilong_ink_qipao_light),
    MORNING(JilongOutfit.MORNING, R.style.Theme_CourseTable_JilongMorning, R.drawable.jilong_morning, R.drawable.jilong_bg_morning, "晨光卧室", 0xFF65535D.toInt(), 0xFFFFF8F2.toInt(), 0xFFBF9A93.toInt(), 0xFFE2C1A6.toInt(), Motif.RIBBON, 96.0f, .20f, R.drawable.jilong_chibi_morning, R.drawable.jilong_chibi_morning, alternateAsset = R.drawable.jilong_morning_light),
    WINTER(JilongOutfit.WINTER, R.style.Theme_CourseTable_JilongWinter, R.drawable.jilong_winter, R.drawable.jilong_bg_winter, "炉火暖居", 0xFF694E42.toInt(), 0xFFFFF8EF.toInt(), 0xFFB58D70.toInt(), 0xFFD7AD87.toInt(), Motif.LACE, 123.0f, .20f, R.drawable.jilong_chibi_winter, R.drawable.jilong_chibi_winter, alternateAsset = R.drawable.jilong_winter_light),
    OFFICE(JilongOutfit.OFFICE, R.style.Theme_CourseTable_JilongOffice, R.drawable.jilong_office, R.drawable.jilong_bg_office, "城市办公室", 0xFF3A5266.toInt(), 0xFFF2F8FC.toInt(), 0xFF7292A5.toInt(), 0xFFB8C6CA.toInt(), Motif.SHIELD, 136.0f, .20f, R.drawable.jilong_chibi_office, R.drawable.jilong_chibi_office, alternateAsset = R.drawable.jilong_office_light),
    VELVET(JilongOutfit.VELVET, R.style.Theme_CourseTable_JilongVelvet, R.drawable.jilong_velvet, R.drawable.jilong_bg_velvet, "星夜音乐厅", 0xFF43314C.toInt(), 0xFFFAF4FC.toInt(), 0xFF9C7AA6.toInt(), 0xFFD1B3D8.toInt(), Motif.MUSIC, 166.0f, .20f, R.drawable.jilong_chibi_velvet, R.drawable.jilong_chibi_velvet, alternateAsset = R.drawable.jilong_velvet_light),
    SAKURA(JilongOutfit.SAKURA, R.style.Theme_CourseTable_JilongSakura, R.drawable.jilong_sakura, R.drawable.jilong_bg_sakura, "樱雨灯会", 0xFF8C4B65.toInt(), 0xFFFFF4F8.toInt(), 0xFFCB8CA6.toInt(), 0xFFE1B8B1.toInt(), Motif.SAKURA, 175.0f, .20f, R.drawable.jilong_chibi_sakura, R.drawable.jilong_chibi_sakura, alternateAsset = R.drawable.jilong_sakura_light),
    GODDESS(JilongOutfit.GODDESS, R.style.Theme_CourseTable_JilongGoddess, R.drawable.jilong_goddess, R.drawable.jilong_bg_goddess, "玉云天宫", 0xFF3D6265.toInt(), 0xFFF1FAF6.toInt(), 0xFF8AAFA5.toInt(), 0xFFD6C693.toInt(), Motif.CLOUD, 199.0f, .20f, R.drawable.jilong_chibi_goddess, R.drawable.jilong_chibi_goddess, alternateAsset = R.drawable.jilong_goddess_light),
    WITCH(JilongOutfit.WITCH, R.style.Theme_CourseTable_JilongWitch, R.drawable.jilong_witch, R.drawable.jilong_bg_witch, "午夜工坊", 0xFF51386B.toInt(), 0xFFFAF5FE.toInt(), 0xFFA287C1.toInt(), 0xFFCFB7D8.toInt(), Motif.COMET, 214.0f, .20f, R.drawable.jilong_chibi_witch, R.drawable.jilong_chibi_witch, alternateAsset = R.drawable.jilong_witch_light),
    STEAMPUNK(JilongOutfit.STEAMPUNK, R.style.Theme_CourseTable_JilongSteampunk, R.drawable.jilong_steampunk, R.drawable.jilong_bg_steampunk, "蒸汽旧城", 0xFF624B35.toInt(), 0xFFFFF8E9.toInt(), 0xFFA2845C.toInt(), 0xFFD5B17E.toInt(), Motif.GEAR, 245.0f, .20f, R.drawable.jilong_chibi_steampunk, R.drawable.jilong_chibi_steampunk, alternateAsset = R.drawable.jilong_steampunk_light),
    WILD(JilongOutfit.WILD, R.style.Theme_CourseTable_JilongWild, R.drawable.jilong_wild, R.drawable.jilong_bg_wild, "落日公路", 0xFF765039.toInt(), 0xFFFFF7ED.toInt(), 0xFFBB8D67.toInt(), 0xFFDBB78E.toInt(), Motif.FLAME, 256.0f, .20f, R.drawable.jilong_chibi_wild, R.drawable.jilong_chibi_wild, alternateAsset = R.drawable.jilong_wild_light),
    STARSHIP(JilongOutfit.STARSHIP, R.style.Theme_CourseTable_JilongStarship, R.drawable.jilong_starship, R.drawable.jilong_bg_starship, "星舰观景舱", 0xFF294E6C.toInt(), 0xFFF2F9FD.toInt(), 0xFF729BB6.toInt(), 0xFFBCD2E5.toInt(), Motif.ORBIT, 265.0f, .20f, R.drawable.jilong_chibi_starship, R.drawable.jilong_chibi_starship, alternateAsset = R.drawable.jilong_starship_light),
    SNOW(JilongOutfit.SNOW, R.style.Theme_CourseTable_JilongSnow, R.drawable.jilong_snow, R.drawable.jilong_bg_snow, "雪原森林", 0xFF436A87.toInt(), 0xFFF4FAFE.toInt(), 0xFF94B9D1.toInt(), 0xFFD3E5F1.toInt(), Motif.SNOWFLAKE, 300.0f, .20f, R.drawable.jilong_chibi_snow, R.drawable.jilong_chibi_snow, alternateAsset = R.drawable.jilong_snow_light),
    MERMAID(JilongOutfit.MERMAID, R.style.Theme_CourseTable_JilongMermaid, R.drawable.jilong_mermaid, R.drawable.jilong_bg_mermaid, "珊瑚海宫", 0xFF215C75.toInt(), 0xFFEFFBFC.toInt(), 0xFF68AEBF.toInt(), 0xFFC5DCE6.toInt(), Motif.SHELL, 313.0f, .20f, R.drawable.jilong_chibi_mermaid, R.drawable.jilong_chibi_mermaid, alternateAsset = R.drawable.jilong_mermaid_light),
    JAZZ(JilongOutfit.JAZZ, R.style.Theme_CourseTable_JilongJazz, R.drawable.jilong_jazz, R.drawable.jilong_bg_jazz, "复古爵士吧", 0xFF514047.toInt(), 0xFFFFF8F2.toInt(), 0xFFA98878.toInt(), 0xFFD4B58B.toInt(), Motif.MUSIC, 330.0f, .20f, R.drawable.jilong_chibi_jazz, R.drawable.jilong_chibi_jazz, alternateAsset = R.drawable.jilong_jazz_light),
    GARDEN(JilongOutfit.GARDEN, R.style.Theme_CourseTable_JilongGarden, R.drawable.jilong_garden, R.drawable.jilong_bg_garden, "午后茶园", 0xFF587046.toInt(), 0xFFF7FBF1.toInt(), 0xFF94AA71.toInt(), 0xFFD7C29D.toInt(), Motif.LEAF, 345.0f, .20f, R.drawable.jilong_chibi_garden, R.drawable.jilong_chibi_garden, alternateAsset = R.drawable.jilong_garden_light),
    SCHOLAR_NEW(JilongOutfit.SCHOLAR_NEW, R.style.Theme_CourseTable_JilongScholarNew, R.drawable.jilong_scholar_new, R.drawable.jilong_bg_scholar_new, "白金星馆", 0xFF514462.toInt(), 0xFFFBF8F2.toInt(), 0xFFB39B73.toInt(), 0xFFD9C6A1.toInt(), Motif.STAR, 355.0f, .20f, R.drawable.jilong_chibi_scholar_new, R.drawable.jilong_chibi_scholar_new, alternateAsset = R.drawable.jilong_scholar_new_light);

    enum class Motif { STAR, WAVE, SAKURA, ROSE, LACE, BAMBOO, CRANE, SHIELD, LILY, KNOT, COMET, GOTHIC, PEARL, MOON, FLAME, JADENODE, TEA, RIBBON, MUSIC, CLOUD, GEAR, ORBIT, SNOWFLAKE, SHELL, LEAF }

    /** 可选画册资源；未提供相应资源则不显示额外查看器控件。 */
    @DrawableRes fun galleryAlternate(context: Context): Int = if(alternateAsset!=0) alternateAsset else
        context.resources.getIdentifier("jilong_"+outfit.name.lowercase(java.util.Locale.ROOT)+"_light","drawable",context.resources.getResourcePackageName(R.drawable.jilong_header))

    /**
     * Optional separately composed wide asset used only by the themed illustration frame.
     * The old _light resource remains the full-screen gallery's original vertical artwork.
     */
    @DrawableRes fun themeAlternateBanner(context: Context): Int {
        if (outfit !in JilongOutfit.selectable()) return 0
        return context.resources.getIdentifier(
            "jilong_"+outfit.name.lowercase(java.util.Locale.ROOT)+"_light_banner",
            "drawable", context.resources.getResourcePackageName(R.drawable.jilong_header))
    }

    /** 卡片底色保留原课程颜色区分，只混入少量当期主题色。 */
    fun cardWash(color: Int): Int = ColorUtils.blendARGB(color, surface, wash)
    fun gridLine(): Int = ColorUtils.setAlphaComponent(frame, 110)
    fun dimmedInk(): Int = ColorUtils.blendARGB(primary, Color.BLACK, .12f)

    companion object {
        fun of(outfit: JilongOutfit): JilongLook = values().first { it.outfit == outfit }
        fun active(store: Store): JilongLook? = if (JilongOutfit.canOpen(store.jilongUnlocked, store.theme))
            of(store.sessionOutfit ?: store.jilongOutfit) else null
        fun active(context: Context): JilongLook? = active(Store(context))
    }
}

