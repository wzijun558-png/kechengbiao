package com.coursetable.app.ui

import android.widget.ImageView
import androidx.annotation.DrawableRes
import com.coursetable.app.R
import kotlin.random.Random

/** An appearance, not each frame, picks a pose. Zoom reuses the resource bound to the view. */
internal object JilongPoses {
    private val second = mapOf(
        R.drawable.jilong_chibi to R.drawable.jilong_chibi_pose2,
        R.drawable.jilong_chibi_garden to R.drawable.jilong_chibi_garden_pose2,
        R.drawable.jilong_chibi_goddess to R.drawable.jilong_chibi_goddess_pose2,
        R.drawable.jilong_chibi_gown to R.drawable.jilong_chibi_gown_pose2,
        R.drawable.jilong_chibi_ink_qipao to R.drawable.jilong_chibi_ink_qipao_pose2,
        R.drawable.jilong_chibi_ivory_qipao to R.drawable.jilong_chibi_ivory_qipao_pose2,
        R.drawable.jilong_chibi_jazz to R.drawable.jilong_chibi_jazz_pose2,
        R.drawable.jilong_chibi_kimono to R.drawable.jilong_chibi_kimono_pose2,
        R.drawable.jilong_chibi_knight to R.drawable.jilong_chibi_knight_pose2,
        R.drawable.jilong_chibi_maid to R.drawable.jilong_chibi_maid_pose2,
        R.drawable.jilong_chibi_mermaid to R.drawable.jilong_chibi_mermaid_pose2,
        R.drawable.jilong_chibi_moon to R.drawable.jilong_chibi_moon_pose2,
        R.drawable.jilong_chibi_morning to R.drawable.jilong_chibi_morning_pose2,
        R.drawable.jilong_chibi_office to R.drawable.jilong_chibi_office_pose2,
        R.drawable.jilong_chibi_preppy to R.drawable.jilong_chibi_preppy_pose2,
        R.drawable.jilong_chibi_qipao to R.drawable.jilong_chibi_qipao_pose2,
        R.drawable.jilong_chibi_sakura to R.drawable.jilong_chibi_sakura_pose2,
        R.drawable.jilong_chibi_scarlet to R.drawable.jilong_chibi_scarlet_pose2,
        R.drawable.jilong_chibi_scholar_new to R.drawable.jilong_chibi_scholar_new_pose2,
        R.drawable.jilong_chibi_sleep to R.drawable.jilong_chibi_sleep_pose2,
        R.drawable.jilong_chibi_snow to R.drawable.jilong_chibi_snow_pose2,
        R.drawable.jilong_chibi_starship to R.drawable.jilong_chibi_starship_pose2,
        R.drawable.jilong_chibi_steampunk to R.drawable.jilong_chibi_steampunk_pose2,
        R.drawable.jilong_chibi_swimwear to R.drawable.jilong_chibi_swimwear_pose2,
        R.drawable.jilong_chibi_tide to R.drawable.jilong_chibi_tide_pose2,
        R.drawable.jilong_chibi_velvet to R.drawable.jilong_chibi_velvet_pose2,
        R.drawable.jilong_chibi_wedding_black to R.drawable.jilong_chibi_wedding_black_pose2,
        R.drawable.jilong_chibi_wedding_chinese to R.drawable.jilong_chibi_wedding_chinese_pose2,
        R.drawable.jilong_chibi_wedding_star to R.drawable.jilong_chibi_wedding_star_pose2,
        R.drawable.jilong_chibi_wedding_white to R.drawable.jilong_chibi_wedding_white_pose2,
        R.drawable.jilong_chibi_wild to R.drawable.jilong_chibi_wild_pose2,
        R.drawable.jilong_chibi_winter to R.drawable.jilong_chibi_winter_pose2,
        R.drawable.jilong_chibi_witch to R.drawable.jilong_chibi_witch_pose2,
    )

    @DrawableRes
    fun pick(@DrawableRes base: Int, random: Random = Random.Default): Int =
        if (random.nextBoolean()) second[base] ?: base else base

    private data class Binding(val base: Int, val image: Int)

    @DrawableRes
    fun bind(view: ImageView, @DrawableRes base: Int, newAppearance: Boolean = true): Int {
        val bound = view.getTag(R.id.jilongPose) as? Binding
        if (!newAppearance && bound?.base == base && view.drawable != null) return bound.image
        val image = pick(base)
        view.setImageResource(image)
        view.setTag(R.id.jilongPose, Binding(base, image))
        return image
    }
}
