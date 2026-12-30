package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * High-contrast HUD action icons built directly from inline SVG path strings
 * so no extra drawable files need to be loaded.
 */
object ActionIcons {
    private data class SvgLayer(
        val d: String,
        val fill: Boolean = true,
        val fillAlpha: Float = 1f,
        val strokeWidth: Float = 0f,
    )

    private fun fromInlineSvg(name: String, vararg layers: SvgLayer, rotationDeg: Float = 0f): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        )
        if (rotationDeg != 0f) {
            builder.addGroup(
                rotate = rotationDeg,
                pivotX = 12f,
                pivotY = 12f,
            )
        }
        for (layer in layers) {
            builder.addPath(
                pathData = PathParser().parsePathString(layer.d).toNodes(),
                fill = if (layer.fill) SolidColor(Color.White) else null,
                fillAlpha = layer.fillAlpha,
                stroke = if (layer.strokeWidth > 0f) SolidColor(Color.White) else null,
                strokeLineWidth = layer.strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        if (rotationDeg != 0f) {
            builder.clearGroup()
        }
        return builder.build()
    }

    /** Bold angled bullet cartridge icon for the icon-only Fire button. */
    val Fire: ImageVector by lazy {
        fromInlineSvg(
            "svg_fire",
            // Pointed warhead / ogive
            SvgLayer(
                d = "M12.0,2.2 C14.9,5.6 16.0,8.2 16.0,11.0 V12.1 H8.0 V11.0 C8.0,8.2 9.1,5.6 12.0,2.2 Z",
            ),
            // Brass casing body
            SvgLayer(
                d = "M8.0,13.2 H16.0 V19.0 H8.0 Z",
            ),
            // Extractor groove baseplate rim
            SvgLayer(
                d = "M7.2,19.9 H16.8 V21.8 H7.2 Z",
            ),
            rotationDeg = 40f,
        )
    }

    /** Upright bullet cartridge icon for compact ammo count chips. */
    val Bullet: ImageVector by lazy {
        fromInlineSvg(
            "svg_bullet",
            // Pointed warhead / ogive
            SvgLayer(
                d = "M12.0,2.0 C15.2,5.6 16.4,8.3 16.4,11.1 V12.2 H7.6 V11.1 C7.6,8.3 8.8,5.6 12.0,2.0 Z",
            ),
            // Casing body
            SvgLayer(
                d = "M7.6,13.3 H16.4 V19.1 H7.6 Z",
            ),
            // Base rim
            SvgLayer(
                d = "M6.8,20.0 H17.2 V22.0 H6.8 Z",
            ),
        )
    }

    /** Optic reticle icon for Scope. */
    val Scope: ImageVector by lazy {
        fromInlineSvg(
            "svg_scope",
            SvgLayer(
                d = "M12.0,3.2 A8.8,8.8 0 1,0 12.0,20.8 A8.8,8.8 0 1,0 12.0,3.2 Z",
                fill = false,
                strokeWidth = 2.1f,
            ),
            SvgLayer(
                d = "M12.0,1.6 V8.0 M12.0,16.0 V22.4 M1.6,12.0 H8.0 M16.0,12.0 H22.4",
                fill = false,
                strokeWidth = 2.0f,
            ),
            SvgLayer(
                d = "M12.0,10.3 A1.7,1.7 0 1,0 12.0,13.7 A1.7,1.7 0 1,0 12.0,10.3 Z",
            ),
        )
    }

    /** Circular reload arrow icon for the icon-only Reload button. */
    val Reload: ImageVector by lazy {
        fromInlineSvg(
            "svg_reload",
            // Bold clockwise circular arc sweeping from bottom-right around left & top to upper-right
            SvgLayer(
                d = "M17.2,17.2 A7.5,7.5 0 1,1 18.4,8.2",
                fill = false,
                strokeWidth = 2.5f,
            ),
            // Crisp triangular arrowhead pointing clockwise at the end of the arc
            SvgLayer(
                d = "M19.9,10.8 L20.5,5.9 L15.5,8.7 Z",
            ),
        )
    }

    /** Upward arrow icon for Jump. */
    val Jump: ImageVector by lazy {
        fromInlineSvg(
            "svg_jump",
            SvgLayer(
                d = "M12.0,3.2 L19.2,10.6 H15.4 V17.4 H8.6 V10.6 H4.8 Z " +
                    "M6.5,19.4 H17.5 V21.4 H6.5 Z",
            ),
        )
    }

    /** Downward-bending soldier silhouette for Crouch. */
    val Crouch: ImageVector by lazy {
        fromInlineSvg(
            "svg_crouch",
            // Head leaned forward
            SvgLayer(
                d = "M13.6,3.9 A2.1,2.1 0 1,0 13.6,8.1 A2.1,2.1 0 1,0 13.6,3.9 Z",
            ),
            // Hunched torso, forward arm, and bent legs
            SvgLayer(
                d = "M8.6,14.4 Q10.0,11.2 12.2,9.8 L14.4,12.2 L17.2,11.4 " +
                    "M8.6,14.4 L13.8,15.2 L13.4,19.8 " +
                    "M8.6,14.4 L7.0,16.8 L8.9,19.8",
                fill = false,
                strokeWidth = 2.4f,
            ),
            // Small downward motion arrow cue
            SvgLayer(
                d = "M4.4,5.2 V10.4 M2.7,8.7 L4.4,10.6 L6.1,8.7",
                fill = false,
                strokeWidth = 1.8f,
            ),
        )
    }

    /** Smiley face icon for Emote. */
    val Emote: ImageVector by lazy {
        fromInlineSvg(
            "svg_emote",
            SvgLayer(
                d = "M12.0,3.2 A8.8,8.8 0 1,0 12.0,20.8 A8.8,8.8 0 1,0 12.0,3.2 Z",
                fill = false,
                strokeWidth = 2.1f,
            ),
            SvgLayer(
                d = "M8.9,9.2 A1.25,1.25 0 1,0 8.9,11.7 A1.25,1.25 0 1,0 8.9,9.2 Z " +
                    "M15.1,9.2 A1.25,1.25 0 1,0 15.1,11.7 A1.25,1.25 0 1,0 15.1,9.2 Z",
            ),
            SvgLayer(
                d = "M8.1,14.2 C9.3,16.9 14.7,16.9 15.9,14.2",
                fill = false,
                strokeWidth = 2.1f,
            ),
        )
    }

    /** Tactical backpack icon for Bag. */
    val Bag: ImageVector by lazy {
        fromInlineSvg(
            "svg_bag",
            // Top carry handle loop
            SvgLayer(
                d = "M9.6,6.0 V4.5 C9.6,3.7 10.3,3.0 11.1,3.0 H12.9 C13.7,3.0 14.4,3.7 14.4,4.5 V6.0",
                fill = false,
                strokeWidth = 1.9f,
            ),
            // Main backpack contour
            SvgLayer(
                d = "M6.2,9.2 C6.2,7.2 7.8,6.0 9.8,6.0 H14.2 C16.2,6.0 17.8,7.2 17.8,9.2 V18.5 C17.8,19.8 16.8,20.8 15.5,20.8 H8.5 C7.2,20.8 6.2,19.8 6.2,18.5 Z",
                fill = false,
                strokeWidth = 2.0f,
            ),
            // Top flap seam & front pouch
            SvgLayer(
                d = "M6.4,10.8 Q12.0,12.6 17.6,10.8 M8.9,14.5 H15.1 V18.5 H8.9 Z",
                fill = false,
                strokeWidth = 1.7f,
            ),
            // Buckle latch & side gear pockets
            SvgLayer(
                d = "M11.0,11.0 H13.0 V13.1 H11.0 Z " +
                    "M4.2,13.0 H5.8 V18.2 H4.2 Z " +
                    "M18.2,13.0 H19.8 V18.2 H18.2 Z",
            ),
        )
    }

    /** Bold medical cross icon for Medkit. */
    val Med: ImageVector by lazy {
        fromInlineSvg(
            "svg_med",
            SvgLayer(
                d = "M9.5,4.2 C9.5,3.8 9.8,3.5 10.2,3.5 H13.8 C14.2,3.5 14.5,3.8 14.5,4.2 " +
                    "V9.5 H19.8 C20.2,9.5 20.5,9.8 20.5,10.2 V13.8 C20.5,14.2 20.2,14.5 19.8,14.5 " +
                    "H14.5 V19.8 C14.5,20.2 14.2,20.5 13.8,20.5 H10.2 C9.8,20.5 9.5,20.2 9.5,19.8 " +
                    "V14.5 H4.2 C3.8,14.5 3.5,14.2 3.5,13.8 V10.2 C3.5,9.8 3.8,9.5 4.2,9.5 H9.5 Z",
            ),
        )
    }

    /** Segmented pineapple grenade icon for Frag. */
    val Frag: ImageVector by lazy {
        fromInlineSvg(
            "svg_frag",
            // Fuse collar
            SvgLayer(
                d = "M9.6,5.8 H14.4 V8.6 H9.6 Z",
            ),
            // Pull ring & safety spoon lever
            SvgLayer(
                d = "M6.2,4.8 A2.0,2.0 0 1,0 6.2,8.8 A2.0,2.0 0 1,0 6.2,4.8 Z",
                fill = false,
                strokeWidth = 1.7f,
            ),
            SvgLayer(
                d = "M8.0,6.8 H10.0 M11.4,4.2 H15.6 C16.5,4.2 17.2,4.8 17.5,5.7 L19.2,11.6",
                fill = false,
                strokeWidth = 1.9f,
            ),
            // Pineapple grenade shell & cross-segmentation ribs
            SvgLayer(
                d = "M12.0,8.8 C15.3,8.8 17.2,11.2 17.2,14.7 C17.2,18.2 15.3,20.8 12.0,20.8 " +
                    "C8.7,20.8 6.8,18.2 6.8,14.7 C6.8,11.2 8.7,8.8 12.0,8.8 Z",
                fill = false,
                strokeWidth = 2.0f,
            ),
            SvgLayer(
                d = "M10.3,9.3 V20.3 M13.7,9.3 V20.3 M7.2,12.8 H16.8 M7.2,16.7 H16.8",
                fill = false,
                strokeWidth = 1.5f,
            ),
        )
    }

    /** Steering wheel icon for Ride vehicle button. */
    val Ride: ImageVector by lazy {
        fromInlineSvg(
            "svg_ride",
            SvgLayer(
                d = "M12.0,3.4 A8.6,8.6 0 1,0 12.0,20.6 A8.6,8.6 0 1,0 12.0,3.4 Z",
                fill = false,
                strokeWidth = 2.1f,
            ),
            SvgLayer(
                d = "M12.0,10.0 A2.0,2.0 0 1,0 12.0,14.0 A2.0,2.0 0 1,0 12.0,10.0 Z",
                fill = false,
                strokeWidth = 1.9f,
            ),
            SvgLayer(
                d = "M4.0,11.4 H10.0 M14.0,11.4 H20.0 M12.0,14.0 V20.2",
                fill = false,
                strokeWidth = 2.0f,
            ),
        )
    }

    /** Exit door arrow icon for Exit vehicle button. */
    val Exit: ImageVector by lazy {
        fromInlineSvg(
            "svg_exit",
            SvgLayer(
                d = "M13.5,7.2 V4.5 H5.0 V19.5 H13.5 V16.8 " +
                    "M10.2,12.0 H20.0 M16.6,8.6 L20.0,12.0 L16.6,15.4",
                fill = false,
                strokeWidth = 2.1f,
            ),
        )
    }

    /** Double downward chevron arrow icon for live free-fall Dive button. */
    val Dive: ImageVector by lazy {
        fromInlineSvg(
            "svg_dive",
            SvgLayer(
                d = "M6.5,5.5 L12.0,11.0 L17.5,5.5 " +
                    "M6.5,12.0 L12.0,17.5 L17.5,12.0",
                fill = false,
                strokeWidth = 2.6f,
            ),
            SvgLayer(
                d = "M8.0,20.5 H16.0",
                fill = false,
                strokeWidth = 2.2f,
            ),
        )
    }
}
