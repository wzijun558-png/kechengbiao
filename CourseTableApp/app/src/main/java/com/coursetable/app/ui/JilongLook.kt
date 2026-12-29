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
    @DrawableRes val freeDayChibiRes: Int = R.drawable.jilong_chibi_sleep
) {
    SCHOLAR(JilongOutfit.SCHOLAR, R.style.Theme_CourseTable_Jilong, R.drawable.jilong_header, R.drawable.jilong_scene, "星辰图书馆", 0xFF382E4F.toInt(), 0xFFFCF9F3.toInt(), 0xFFB48C49.toInt(), 0xFFD0AB72.toInt(), Motif.STAR, 0.0f, 0.18f),
    SWIMWEAR(JilongOutfit.SWIMWEAR, R.style.Theme_CourseTable_JilongSwim, R.drawable.jilong_swimwear, R.drawable.jilong_bg_swimwear, "碧海晴湾", 0xFF155F66.toInt(), 0xFFEDF9F5.toInt(), 0xFF3C9694.toInt(), 0xFFD2A975.toInt(), Motif.WAVE, 32.0f, 0.21f),
    PREPPY(JilongOutfit.PREPPY, R.style.Theme_CourseTable_JilongPreppy, R.drawable.jilong_preppy, R.drawable.jilong_bg_preppy, "春樱河畔", 0xFF333E65.toInt(), 0xFFFFF5F6.toInt(), 0xFFC1758D.toInt(), 0xFF66789E.toInt(), Motif.SAKURA, 68.0f, 0.19f),
    GOWN(JilongOutfit.GOWN, R.style.Theme_CourseTable_JilongGown, R.drawable.jilong_gown, R.drawable.jilong_bg_gown, "玫瑰舞厅", 0xFF742D45.toInt(), 0xFFFFF5ED.toInt(), 0xFFB36A66.toInt(), 0xFFCCA46B.toInt(), Motif.ROSE, 107.0f, 0.19f),
    MAID(JilongOutfit.MAID, R.style.Theme_CourseTable_JilongMaid, R.drawable.jilong_maid, R.drawable.jilong_bg_maid, "午后茶室", 0xFF493E45.toInt(), 0xFFFFF8F0.toInt(), 0xFF977568.toInt(), 0xFFD9B69C.toInt(), Motif.LACE, 142.0f, 0.17f),
    QIPAO(JilongOutfit.QIPAO, R.style.Theme_CourseTable_JilongQipao, R.drawable.jilong_qipao, R.drawable.jilong_bg_qipao, "翡翠玉庭", 0xFF245C50.toInt(), 0xFFF4FAEE.toInt(), 0xFF6C946D.toInt(), 0xFFC6A36E.toInt(), Motif.BAMBOO, 188.0f, 0.22f),
    KIMONO(JilongOutfit.KIMONO, R.style.Theme_CourseTable_JilongKimono, R.drawable.jilong_kimono, R.drawable.jilong_bg_kimono, "鹤灯花宵", 0xFF494A79.toInt(), 0xFFFAF3FC.toInt(), 0xFFA385BA.toInt(), 0xFFD3A0B1.toInt(), Motif.CRANE, 231.0f, 0.22f),
    KNIGHT(JilongOutfit.KNIGHT, R.style.Theme_CourseTable_JilongKnight, R.drawable.jilong_knight, R.drawable.jilong_bg_knight, "银誓城堡", 0xFF314F70.toInt(), 0xFFF1F7FC.toInt(), 0xFF7897B2.toInt(), 0xFFB8CBDC.toInt(), Motif.SHIELD, 281.0f, 0.2f),
    WEDDING_WHITE(JilongOutfit.WEDDING_WHITE, R.style.Theme_CourseTable_JilongWeddingWhite, R.drawable.jilong_wedding_white, R.drawable.jilong_bg_wedding_white, "白玫誓约", 0xFF64566E.toInt(), 0xFFFBF9F3.toInt(), 0xFFB4A477.toInt(), 0xFFE5D9B8.toInt(), Motif.LILY, 15.0f, 0.2f, R.drawable.jilong_chibi_wedding_white, R.drawable.jilong_chibi_wedding_white),
    WEDDING_CHINESE(JilongOutfit.WEDDING_CHINESE, R.style.Theme_CourseTable_JilongWeddingChinese, R.drawable.jilong_wedding_chinese, R.drawable.jilong_bg_wedding_chinese, "凤栖红妆", 0xFF7B2929.toInt(), 0xFFFFF6EB.toInt(), 0xFFB54D40.toInt(), 0xFFD4AA64.toInt(), Motif.KNOT, 55.0f, 0.2f, R.drawable.jilong_chibi_wedding_chinese, R.drawable.jilong_chibi_wedding_chinese),
    WEDDING_STAR(JilongOutfit.WEDDING_STAR, R.style.Theme_CourseTable_JilongWeddingStar, R.drawable.jilong_wedding_star, R.drawable.jilong_bg_wedding_star, "星河誓庭", 0xFF44426D.toInt(), 0xFFF8F5FD.toInt(), 0xFF9B88C5.toInt(), 0xFFDBC0E6.toInt(), Motif.COMET, 103.0f, 0.2f, R.drawable.jilong_chibi_wedding_star, R.drawable.jilong_chibi_wedding_star),
    WEDDING_BLACK(JilongOutfit.WEDDING_BLACK, R.style.Theme_CourseTable_JilongWeddingBlack, R.drawable.jilong_wedding_black, R.drawable.jilong_bg_wedding_black, "墨夜玫园", 0xFF382E45.toInt(), 0xFFFAF3F7.toInt(), 0xFF796079.toInt(), 0xFFB68C9D.toInt(), Motif.GOTHIC, 153.0f, 0.2f, R.drawable.jilong_chibi_wedding_black, R.drawable.jilong_chibi_wedding_black);

    enum class Motif { STAR, WAVE, SAKURA, ROSE, LACE, BAMBOO, CRANE, SHIELD, LILY, KNOT, COMET, GOTHIC }

    /** 卡片底色保留原课程颜色区分，只混入少量当期主题色。 */
    fun cardWash(color: Int): Int = ColorUtils.blendARGB(color, surface, wash)
    fun gridLine(): Int = ColorUtils.setAlphaComponent(frame, 110)
    fun dimmedInk(): Int = ColorUtils.blendARGB(primary, Color.BLACK, .12f)

    companion object {
        fun of(outfit: JilongOutfit): JilongLook = values().first { it.outfit == outfit }
        fun active(store: Store): JilongLook? = if (JilongOutfit.canOpen(store.jilongUnlocked, store.theme)) of(store.jilongOutfit) else null
        fun active(context: Context): JilongLook? = active(Store(context))
    }
}
