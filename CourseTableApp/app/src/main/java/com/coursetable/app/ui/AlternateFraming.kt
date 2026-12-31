package com.coursetable.app.ui

import android.graphics.Rect
import com.coursetable.app.engine.JilongOutfit

/** Source windows measured on the 1440×480 expanded banners. Keep the horn tips
 * and foreground on the right, clear of the caption. Never touch gallery or local files. */
internal object AlternateFraming {
    fun windowFor(outfit: JilongOutfit, width: Int, height: Int): Rect? {
        if (width != 1440 || height != 480) return null
        fun window(left: Int, h: Int, top: Int = 0) = Rect(left, top, left + h * 3, top + h)
        return when (outfit) {
            JilongOutfit.GARDEN -> window(646, 234)
            JilongOutfit.GODDESS -> window(592, 253)
            JilongOutfit.GOWN -> window(680, 204)
            JilongOutfit.INK_QIPAO -> window(629, 223)
            JilongOutfit.IVORY_QIPAO -> window(694, 218)
            JilongOutfit.JAZZ -> window(673, 204)
            JilongOutfit.KIMONO -> window(599, 229)
            JilongOutfit.KNIGHT -> window(669, 213)
            JilongOutfit.MAID -> window(612, 240)
            JilongOutfit.MERMAID -> window(621, 246)
            JilongOutfit.MOON -> window(552, 253, 12)
            JilongOutfit.MORNING -> window(669, 213)
            JilongOutfit.OFFICE -> window(655, 223)
            JilongOutfit.PREPPY -> window(647, 211)
            JilongOutfit.QIPAO -> window(706, 204)
            JilongOutfit.SAKURA -> window(614, 229)
            JilongOutfit.SCARLET -> window(673, 209)
            JilongOutfit.SCHOLAR -> window(534, 264)
            JilongOutfit.SCHOLAR_NEW -> window(573, 253)
            JilongOutfit.SNOW -> window(716, 204)
            JilongOutfit.STARSHIP -> window(669, 223)
            JilongOutfit.STEAMPUNK -> window(673, 213)
            JilongOutfit.SWIMWEAR -> window(507, 270)
            JilongOutfit.VELVET -> window(587, 234)
            JilongOutfit.WEDDING_BLACK -> window(641, 220)
            JilongOutfit.WEDDING_CHINESE -> window(620, 223)
            JilongOutfit.WEDDING_STAR -> window(679, 202)
            JilongOutfit.WEDDING_WHITE -> window(666, 209)
            JilongOutfit.WILD -> window(696, 216)
            JilongOutfit.WINTER -> window(660, 215)
            JilongOutfit.WITCH -> window(665, 223)
            JilongOutfit.TIDE -> null
        }
    }
}
