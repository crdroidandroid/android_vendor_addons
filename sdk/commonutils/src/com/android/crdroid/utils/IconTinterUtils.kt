/*
 * SPDX-FileCopyrightText: crDroid Android Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.crdroid.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Handler
import android.os.UserHandle
import android.provider.Settings
import android.util.TypedValue

import androidx.annotation.ColorInt
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceScreen

import com.google.android.material.R

import kotlin.random.Random

object IconTinterUtils {

    private const val ICON_STYLE = "settings_icon_style"
    private const val ICON_RANDOM_COLORS = "settings_icon_random_colors"
    private const val ICON_CORNER_STYLE = "settings_icon_corner_style"

    private const val ICON_STYLE_MATERIAL_EXPRESSIVE_ICON = 0
    private const val ICON_STYLE_SOLID_BG_WHITE_ICON = 1
    private const val ICON_STYLE_GRADIENT_BG_WHITE_ICON = 2
    private const val ICON_STYLE_ACCENT_OUTLINE_ACCENT_ICON = 3
    private const val ICON_STYLE_SOLID_OUTLINE_SOLID_ICON = 4
    private const val ICON_STYLE_COLOR_ICON_NO_BG = 5
    private const val ICON_STYLE_ACCENT_ICON = 6

    private const val CORNER_STYLE_ROUND = 0
    private const val CORNER_STYLE_SQUARISH = 1

    private val MATERIAL_COLOR_BG_RES_IDS = intArrayOf(
        R.color.m3_ref_palette_blue90,
        R.color.m3_ref_palette_pink90,
        R.color.m3_ref_palette_orange90,
        R.color.m3_ref_palette_yellow90,
        R.color.m3_ref_palette_blue_variant90,
        R.color.m3_ref_palette_green90,
        R.color.m3_ref_palette_grey90,
        R.color.m3_ref_palette_cyan90,
        R.color.m3_ref_palette_red90,
        R.color.m3_ref_palette_purple90
    )

    private val MATERIAL_COLOR_FG_RES_IDS = intArrayOf(
        R.color.m3_ref_palette_blue30,
        R.color.m3_ref_palette_pink30,
        R.color.m3_ref_palette_orange30,
        R.color.m3_ref_palette_yellow30,
        R.color.m3_ref_palette_blue_variant30,
        R.color.m3_ref_palette_green30,
        R.color.m3_ref_palette_grey30,
        R.color.m3_ref_palette_cyan30,
        R.color.m3_ref_palette_red30,
        R.color.m3_ref_palette_purple30
    )

    private const val ROUND_CORNER_RADIUS_DP = 99
    private const val SQUARISH_CORNER_RADIUS_DP = 15
    private const val BG_PADDING_DP = 8
    private const val ICON_SIZE_DP = 24
    private const val OUTLINE_WIDTH_DP = 2
    private const val BG_ALPHA = 0.4f
    private const val ICON_SATURATION_BOOST = 0.3f
    private const val SOLID_BG_SATURATION_BOOST = 0.5f
    private const val GRADIENT_COLOR_FACTOR = 0.5f
    private const val GRADIENT_SATURATION_FACTOR = 0.5f

    private const val ICON_LAYER_ID = 0x7F1C0001

    private data class IconColors(@ColorInt val bg: Int, @ColorInt val fg: Int)

    private data class IconConfig(val style: Int, val randomColors: Boolean, val cornerStyle: Int)

    private val colorCache = HashMap<String, IconColors>()
    private var cacheRandomColors = false

    // Apps without cross-user access can only read their own user's settings
    private fun settingsUser(context: Context): Int =
        if (context.checkSelfPermission(Manifest.permission.INTERACT_ACROSS_USERS_FULL) ==
            PackageManager.PERMISSION_GRANTED
        ) UserHandle.USER_CURRENT else UserHandle.myUserId()

    private fun readConfig(context: Context): IconConfig {
        val cr = context.contentResolver
        val user = settingsUser(context)
        return IconConfig(
            Settings.System.getIntForUser(
                cr, ICON_STYLE, ICON_STYLE_MATERIAL_EXPRESSIVE_ICON, user
            ),
            Settings.System.getIntForUser(
                cr, ICON_RANDOM_COLORS, 0, user
            ) == 1,
            Settings.System.getIntForUser(
                cr, ICON_CORNER_STYLE, CORNER_STYLE_ROUND, user
            )
        )
    }

    @JvmStatic
    fun tintIcons(screen: PreferenceScreen?, context: Context?) {
        if (screen == null || context == null) return
        tintGroup(screen, context, readConfig(context))
    }

    private fun tintGroup(group: PreferenceGroup, context: Context, config: IconConfig) {
        for (i in 0 until group.preferenceCount) {
            val preference = group.getPreference(i)
            tintPreferenceIcon(preference, context, config)
            if (preference is PreferenceGroup) {
                tintGroup(preference, context, config)
            }
        }
    }

    @JvmStatic
    fun tintSinglePreferenceIcon(preference: Preference?, context: Context?) {
        if (preference == null || context == null) return
        tintPreferenceIcon(preference, context, readConfig(context))
    }

    @JvmStatic
    fun tintDrawable(source: Drawable?, key: String?, context: Context?): Drawable? {
        if (source == null || context == null) return null
        val icon = extractTintableGlyph(unwrapToOriginalIcon(source)).mutate()
        return buildTintedIcon(icon, key, context, readConfig(context))
    }

    private fun unwrapToOriginalIcon(drawable: Drawable): Drawable {
        if (drawable is LayerDrawable) {
            val inner = drawable.findDrawableByLayerId(ICON_LAYER_ID)
            if (inner != null) {
                return unwrapToOriginalIcon(inner)
            }
        }
        return drawable
    }

    private fun extractTintableGlyph(drawable: Drawable): Drawable {
        if (drawable is AdaptiveIconDrawable) {
            drawable.foreground?.let { return it }
        }
        if (drawable is LayerDrawable && drawable.numberOfLayers >= 2) {
            drawable.getDrawable(drawable.numberOfLayers - 1)?.let { return it }
        }
        return drawable
    }

    private fun tintPreferenceIcon(preference: Preference, context: Context, config: IconConfig) {
        val rawIcon: Drawable = preference.icon ?: return
        val icon: Drawable = extractTintableGlyph(unwrapToOriginalIcon(rawIcon)).mutate()
        preference.icon = buildTintedIcon(icon, preference.key, context, config)
    }

    private fun buildTintedIcon(
        icon: Drawable,
        key: String?,
        context: Context,
        config: IconConfig
    ): Drawable {
        val colors = getColorsForPreference(key, context.resources, config.randomColors)

        val cornerRadiusDp = if (config.cornerStyle == CORNER_STYLE_ROUND) {
            ROUND_CORNER_RADIUS_DP
        } else {
            SQUARISH_CORNER_RADIUS_DP
        }

        return when (config.style) {
            ICON_STYLE_MATERIAL_EXPRESSIVE_ICON -> {
                buildIconWithBackground(
                    icon, colors.bg,
                    iconColor = colors.fg,
                    cornerRadiusDp = cornerRadiusDp,
                    context = context
                )
            }

            ICON_STYLE_SOLID_BG_WHITE_ICON -> {
                val saturatedBgColor = increaseSaturation(colors.bg, SOLID_BG_SATURATION_BOOST)
                buildIconWithBackground(
                    icon, saturatedBgColor,
                    iconColor = Color.WHITE,
                    cornerRadiusDp = cornerRadiusDp,
                    context = context
                )
            }

            ICON_STYLE_GRADIENT_BG_WHITE_ICON -> {
                buildIconWithGradientBackground(
                    icon, colors.bg,
                    cornerRadiusDp, context
                )
            }

            ICON_STYLE_COLOR_ICON_NO_BG -> {
                icon.setTint(colors.bg)
                icon.setTintMode(PorterDuff.Mode.SRC_ATOP)
                icon
            }

            ICON_STYLE_ACCENT_OUTLINE_ACCENT_ICON -> {
                buildIconWithOutline(
                    icon,
                    outlineColor = resolveThemeColorAccent(context),
                    fillColor = Color.TRANSPARENT,
                    cornerRadiusDp = cornerRadiusDp,
                    context = context,
                    useAccentForIcon = true
                )
            }

            ICON_STYLE_SOLID_OUTLINE_SOLID_ICON -> {
                buildIconWithOutline(
                    icon,
                    outlineColor = colors.bg,
                    fillColor = Color.TRANSPARENT,
                    cornerRadiusDp = cornerRadiusDp,
                    context = context,
                    useAccentForIcon = false
                )
            }

            ICON_STYLE_ACCENT_ICON -> {
                val accentColor = resolveThemeColorAccent(context)
                icon.setTint(accentColor)
                icon.setTintMode(PorterDuff.Mode.SRC_ATOP)
                icon
            }

            else -> {
                val accentColor = resolveThemeColorAccent(context)
                icon.setTint(accentColor)
                icon.setTintMode(PorterDuff.Mode.SRC_ATOP)
                icon
            }
        }
    }

    private fun buildIconLayers(
        background: Drawable,
        icon: Drawable,
        context: Context
    ): LayerDrawable {
        val density = context.resources.displayMetrics.density
        val padding = (BG_PADDING_DP * density).toInt()
        val width = icon.intrinsicWidth
        val height = icon.intrinsicHeight
        return LayerDrawable(arrayOf(background, icon)).apply {
            setId(1, ICON_LAYER_ID)
            if (width <= 0 || height <= 0) {
                setLayerInset(1, padding, padding, padding, padding)
            } else {
                val size = maxOf(width, height, (ICON_SIZE_DP * density).toInt())
                val left = (size - width) / 2
                val top = (size - height) / 2
                setLayerInset(
                    1,
                    padding + left,
                    padding + top,
                    padding + size - width - left,
                    padding + size - height - top
                )
            }
        }
    }

    private fun buildIconWithBackground(
        icon: Drawable,
        bgColor: Int,
        iconColor: Int,
        cornerRadiusDp: Int,
        context: Context
    ): Drawable {
        val density = context.resources.displayMetrics.density
        val cornerRadius = (cornerRadiusDp * density).toInt()

        val bgDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            this.cornerRadius = cornerRadius.toFloat()
            setColor(bgColor)
        }

        val layerDrawable = buildIconLayers(bgDrawable, icon, context)

        icon.setTint(iconColor)
        icon.setTintMode(PorterDuff.Mode.SRC_ATOP)

        return layerDrawable
    }

    private fun buildIconWithGradientBackground(
        icon: Drawable,
        baseColor: Int,
        cornerRadiusDp: Int,
        context: Context
    ): Drawable {
        val density = context.resources.displayMetrics.density
        val cornerRadius = (cornerRadiusDp * density).toInt()

        val startColor = adjustSaturation(
            lightenColor(baseColor, GRADIENT_COLOR_FACTOR),
            -GRADIENT_SATURATION_FACTOR
        )
        val endColor = adjustSaturation(
            darkenColor(baseColor, GRADIENT_SATURATION_FACTOR),
            GRADIENT_COLOR_FACTOR
        )
        val gradientColors = intArrayOf(startColor, baseColor, endColor)

        val bgDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            this.cornerRadius = cornerRadius.toFloat()
            colors = gradientColors
            orientation = GradientDrawable.Orientation.TL_BR
            gradientType = GradientDrawable.LINEAR_GRADIENT
            setGradientCenter(0.5f, 0.5f)
        }

        val layerDrawable = buildIconLayers(bgDrawable, icon, context)

        icon.setTint(Color.WHITE)
        icon.setTintMode(PorterDuff.Mode.SRC_ATOP)

        return layerDrawable
    }

    private fun buildIconWithOutline(
        icon: Drawable,
        outlineColor: Int,
        fillColor: Int,
        cornerRadiusDp: Int,
        context: Context,
        useAccentForIcon: Boolean
    ): Drawable {
        val density = context.resources.displayMetrics.density
        val outlineWidth = (OUTLINE_WIDTH_DP * density).toInt()
        val cornerRadius = (cornerRadiusDp * density).toInt()

        val outlineDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            this.cornerRadius = cornerRadius.toFloat()
            setColor(fillColor)
            setStroke(outlineWidth, outlineColor)
        }

        val layerDrawable = buildIconLayers(outlineDrawable, icon, context)

        val iconColor = if (useAccentForIcon) resolveThemeColorAccent(context) else outlineColor
        icon.setTint(iconColor)
        icon.setTintMode(PorterDuff.Mode.SRC_ATOP)

        return layerDrawable
    }

    @ColorInt
    private fun adjustSaturation(@ColorInt color: Int, saturationDelta: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[1] = (hsv[1] + saturationDelta).coerceIn(0f, 1f)
        return Color.HSVToColor(hsv)
    }

    @ColorInt
    private fun resolveThemeColorAccent(context: Context): Int {
        val typedValue = TypedValue()
        context.theme.resolveAttribute(android.R.attr.colorAccent, typedValue, true)
        return if (typedValue.resourceId != 0) {
            context.getColor(typedValue.resourceId)
        } else {
            typedValue.data
        }
    }

    private fun getColorsForPreference(
        key: String?,
        res: Resources,
        randomColors: Boolean
    ): IconColors {
        if (cacheRandomColors != randomColors) {
            colorCache.clear()
            cacheRandomColors = randomColors
        }
        if (key.isNullOrEmpty()) {
            return colorsAt(colorIndex(key, randomColors), res)
        }
        return colorCache.getOrPut(key) { colorsAt(colorIndex(key, randomColors), res) }
    }

    private fun colorIndex(key: String?, randomColors: Boolean): Int {
        val size = MATERIAL_COLOR_BG_RES_IDS.size
        return if (randomColors) Random.nextInt(size) else (key ?: "").hashCode().mod(size)
    }

    private fun colorsAt(index: Int, res: Resources) = IconColors(
        res.getColor(MATERIAL_COLOR_BG_RES_IDS[index], null),
        res.getColor(MATERIAL_COLOR_FG_RES_IDS[index], null)
    )

    @ColorInt
    private fun increaseSaturation(@ColorInt color: Int, saturationBoost: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[1] = (hsv[1] + saturationBoost).coerceAtMost(1f)
        return Color.HSVToColor(hsv)
    }

    @ColorInt
    private fun lightenColor(@ColorInt color: Int, factor: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[2] = (hsv[2] + factor).coerceAtMost(1f)
        return Color.HSVToColor(hsv)
    }

    @ColorInt
    private fun darkenColor(@ColorInt color: Int, factor: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[2] = (hsv[2] - factor).coerceAtLeast(0f)
        return Color.HSVToColor(hsv)
    }

    class SettingsObserver(
        handler: Handler,
        private val context: Context,
        private val screen: PreferenceScreen
    ) : ContentObserver(handler) {

        fun register() {
            val user = settingsUser(context)
            context.contentResolver.registerContentObserver(
                Settings.System.getUriFor(ICON_STYLE),
                false, this, user
            )
            context.contentResolver.registerContentObserver(
                Settings.System.getUriFor(ICON_RANDOM_COLORS),
                false, this, user
            )
            context.contentResolver.registerContentObserver(
                Settings.System.getUriFor(ICON_CORNER_STYLE),
                false, this, user
            )
        }

        fun unregister() {
            context.contentResolver.unregisterContentObserver(this)
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (uri == null) return
            if (uri == Settings.System.getUriFor(ICON_STYLE) ||
                uri == Settings.System.getUriFor(ICON_RANDOM_COLORS) ||
                uri == Settings.System.getUriFor(ICON_CORNER_STYLE)
            ) {
                colorCache.clear()
                tintIcons(screen, context)
            }
        }
    }
}
