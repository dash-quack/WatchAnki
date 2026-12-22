package com.watchanki.wear.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight bundled Material Rounded vector icons used by WatchAnki.
 * Replaces `androidx.compose.material:material-icons-extended` (~55 MB DEX) with 10 tiny vectors.
 */
object WatchAnkiIcons {

    val AccountCircle: ImageVector by lazy {
        icon("AccountCircle") {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f)
            close()
            moveTo(12f, 6f)
            curveToRelative(1.93f, 0f, 3.5f, 1.57f, 3.5f, 3.5f)
            reflectiveCurveTo(13.93f, 13f, 12f, 13f)
            reflectiveCurveToRelative(-3.5f, -1.57f, -3.5f, -3.5f)
            reflectiveCurveTo(10.07f, 6f, 12f, 6f)
            close()
            moveTo(12f, 20f)
            curveToRelative(-2.03f, 0f, -4.43f, -0.82f, -6.14f, -2.88f)
            curveTo(7.55f, 15.8f, 9.68f, 15f, 12f, 15f)
            reflectiveCurveToRelative(4.45f, 0.8f, 6.14f, 2.12f)
            curveTo(16.43f, 19.18f, 14.03f, 20f, 12f, 20f)
            close()
        }
    }

    val CheckCircle: ImageVector by lazy {
        icon("CheckCircle") {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f)
            close()
            moveTo(9.29f, 16.29f)
            lineTo(5.7f, 12.7f)
            curveToRelative(-0.39f, -0.39f, -0.39f, -1.02f, 0f, -1.41f)
            curveToRelative(0.39f, -0.39f, 1.02f, -0.39f, 1.41f, 0f)
            lineTo(10f, 14.17f)
            lineToRelative(6.88f, -6.88f)
            curveToRelative(0.39f, -0.39f, 1.02f, -0.39f, 1.41f, 0f)
            curveToRelative(0.39f, 0.39f, 0.39f, 1.02f, 0f, 1.41f)
            lineToRelative(-7.59f, 7.59f)
            curveToRelative(-0.38f, 0.39f, -1.02f, 0.39f, -1.41f, 0f)
            close()
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight", autoMirror = true) {
            moveTo(9.29f, 6.71f)
            curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
            lineTo(13.17f, 12f)
            lineToRelative(-3.88f, 3.88f)
            curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
            curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
            lineToRelative(4.59f, -4.59f)
            curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
            lineTo(10.7f, 6.7f)
            curveToRelative(-0.38f, -0.38f, -1.02f, -0.38f, -1.41f, 0.01f)
            close()
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            moveTo(18.3f, 5.71f)
            curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
            lineTo(12f, 10.59f)
            lineTo(7.11f, 5.7f)
            curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
            curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
            lineTo(10.59f, 12f)
            lineTo(5.7f, 16.89f)
            curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
            curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
            lineTo(12f, 13.41f)
            lineToRelative(4.89f, 4.89f)
            curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
            curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
            lineTo(13.41f, 12f)
            lineToRelative(4.89f, -4.89f)
            curveToRelative(0.38f, -0.38f, 0.38f, -1.02f, 0f, -1.4f)
            close()
        }
    }

    val ExpandMore: ImageVector by lazy {
        icon("ExpandMore") {
            moveTo(15.88f, 9.29f)
            lineTo(12f, 13.17f)
            lineTo(8.12f, 9.29f)
            curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
            curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
            lineToRelative(4.59f, 4.59f)
            curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
            lineToRelative(4.59f, -4.59f)
            curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
            curveToRelative(-0.39f, -0.38f, -1.03f, -0.39f, -1.42f, 0f)
            close()
        }
    }

    val PanTool: ImageVector by lazy {
        icon("PanTool") {
            moveTo(21.5f, 4f)
            curveToRelative(-0.83f, 0f, -1.5f, 0.67f, -1.5f, 1.5f)
            verticalLineToRelative(5f)
            curveToRelative(0f, 0.28f, -0.22f, 0.5f, -0.5f, 0.5f)
            reflectiveCurveToRelative(-0.5f, -0.22f, -0.5f, -0.5f)
            verticalLineToRelative(-8f)
            curveToRelative(0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
            reflectiveCurveTo(16f, 1.67f, 16f, 2.5f)
            verticalLineToRelative(8f)
            curveToRelative(0f, 0.28f, -0.22f, 0.5f, -0.5f, 0.5f)
            reflectiveCurveToRelative(-0.5f, -0.22f, -0.5f, -0.5f)
            verticalLineToRelative(-9f)
            curveTo(15f, 0.67f, 14.33f, 0f, 13.5f, 0f)
            reflectiveCurveTo(12f, 0.67f, 12f, 1.5f)
            verticalLineToRelative(9f)
            curveToRelative(0f, 0.28f, -0.22f, 0.5f, -0.5f, 0.5f)
            reflectiveCurveToRelative(-0.5f, -0.22f, -0.5f, -0.5f)
            verticalLineToRelative(-7f)
            curveTo(11f, 2.67f, 10.33f, 2f, 9.5f, 2f)
            reflectiveCurveTo(8f, 2.67f, 8f, 3.5f)
            verticalLineToRelative(11.39f)
            lineToRelative(-3.4f, -1.89f)
            curveToRelative(-0.62f, -0.34f, -1.39f, -0.23f, -1.89f, 0.28f)
            curveToRelative(-0.63f, 0.64f, -0.63f, 1.66f, 0f, 2.3f)
            lineToRelative(5.68f, 5.79f)
            curveTo(9.07f, 22.07f, 10.02f, 22.5f, 11f, 22.5f)
            horizontalLineToRelative(5.5f)
            curveToRelative(3.59f, 0f, 6.5f, -2.91f, 6.5f, -6.5f)
            verticalLineTo(5.5f)
            curveTo(23f, 4.67f, 22.33f, 4f, 21.5f, 4f)
            close()
        }
    }

    val PhoneAndroid: ImageVector by lazy {
        icon("PhoneAndroid") {
            moveTo(16f, 1f)
            horizontalLineTo(8f)
            curveTo(6.34f, 1f, 5f, 2.34f, 5f, 4f)
            verticalLineToRelative(16f)
            curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f)
            horizontalLineToRelative(8f)
            curveToRelative(1.66f, 0f, 3f, -1.34f, 3f, -3f)
            verticalLineTo(4f)
            curveToRelative(0f, -1.66f, -1.34f, -3f, -3f, -3f)
            close()
            moveTo(13.5f, 21f)
            horizontalLineToRelative(-3f)
            curveToRelative(-0.28f, 0f, -0.5f, -0.22f, -0.5f, -0.5f)
            reflectiveCurveToRelative(0.22f, -0.5f, 0.5f, -0.5f)
            horizontalLineToRelative(3f)
            curveToRelative(0.28f, 0f, 0.5f, 0.22f, 0.5f, 0.5f)
            reflectiveCurveToRelative(-0.22f, 0.5f, -0.5f, 0.5f)
            close()
            moveTo(17f, 18f)
            horizontalLineTo(7f)
            verticalLineTo(4f)
            horizontalLineToRelative(10f)
            verticalLineToRelative(14f)
            close()
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            moveTo(19.14f, 12.94f)
            curveToRelative(0.04f, -0.3f, 0.06f, -0.61f, 0.06f, -0.94f)
            curveToRelative(0f, -0.32f, -0.02f, -0.64f, -0.07f, -0.94f)
            lineToRelative(2.03f, -1.58f)
            curveToRelative(0.18f, -0.14f, 0.23f, -0.41f, 0.12f, -0.61f)
            lineToRelative(-1.92f, -3.32f)
            curveToRelative(-0.12f, -0.22f, -0.37f, -0.29f, -0.59f, -0.22f)
            lineToRelative(-2.39f, 0.96f)
            curveToRelative(-0.5f, -0.38f, -1.03f, -0.7f, -1.62f, -0.94f)
            lineToRelative(-0.36f, -2.54f)
            curveToRelative(-0.04f, -0.24f, -0.24f, -0.41f, -0.48f, -0.41f)
            horizontalLineToRelative(-3.84f)
            curveToRelative(-0.24f, 0f, -0.43f, 0.17f, -0.47f, 0.41f)
            lineTo(9.25f, 5.35f)
            curveTo(8.66f, 5.59f, 8.12f, 5.92f, 7.63f, 6.29f)
            lineTo(5.24f, 5.33f)
            curveToRelative(-0.22f, -0.08f, -0.47f, 0f, -0.59f, 0.22f)
            lineTo(2.74f, 8.87f)
            curveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f)
            lineToRelative(2.03f, 1.58f)
            curveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12f)
            reflectiveCurveToRelative(0.02f, 0.64f, 0.07f, 0.94f)
            lineToRelative(-2.03f, 1.58f)
            curveToRelative(-0.18f, 0.14f, -0.23f, 0.41f, -0.12f, 0.61f)
            lineToRelative(1.92f, 3.32f)
            curveToRelative(0.12f, 0.22f, 0.37f, 0.29f, 0.59f, 0.22f)
            lineToRelative(2.39f, -0.96f)
            curveToRelative(0.5f, 0.38f, 1.03f, 0.7f, 1.62f, 0.94f)
            lineToRelative(0.36f, 2.54f)
            curveToRelative(0.05f, 0.24f, 0.24f, 0.41f, 0.48f, 0.41f)
            horizontalLineToRelative(3.84f)
            curveToRelative(0.24f, 0f, 0.44f, -0.17f, 0.47f, -0.41f)
            lineToRelative(0.36f, -2.54f)
            curveToRelative(0.59f, -0.24f, 1.13f, -0.56f, 1.62f, -0.94f)
            lineToRelative(2.39f, 0.96f)
            curveToRelative(0.22f, 0.08f, 0.47f, 0f, 0.59f, -0.22f)
            lineToRelative(1.92f, -3.32f)
            curveToRelative(0.12f, -0.22f, 0.07f, -0.47f, -0.12f, -0.61f)
            lineToRelative(-2.01f, -1.58f)
            close()
            moveTo(12f, 15.6f)
            curveToRelative(-1.98f, 0f, -3.6f, -1.62f, -3.6f, -3.6f)
            reflectiveCurveToRelative(1.62f, -3.6f, 3.6f, -3.6f)
            reflectiveCurveToRelative(3.6f, 1.62f, 3.6f, 3.6f)
            reflectiveCurveToRelative(-1.62f, 3.6f, -3.6f, 3.6f)
            close()
        }
    }

    val Sync: ImageVector by lazy {
        icon("Sync") {
            moveTo(12f, 4f)
            verticalLineTo(2.21f)
            curveToRelative(0f, -0.45f, -0.54f, -0.67f, -0.85f, -0.35f)
            lineToRelative(-2.8f, 2.79f)
            curveToRelative(-0.2f, 0.2f, -0.2f, 0.51f, 0f, 0.71f)
            lineToRelative(2.79f, 2.79f)
            curveToRelative(0.32f, 0.31f, 0.86f, 0.09f, 0.86f, -0.36f)
            verticalLineTo(6f)
            curveToRelative(3.31f, 0f, 6f, 2.69f, 6f, 6f)
            curveToRelative(0f, 0.79f, -0.15f, 1.56f, -0.44f, 2.25f)
            curveToRelative(-0.15f, 0.36f, -0.04f, 0.77f, 0.23f, 1.04f)
            curveToRelative(0.51f, 0.51f, 1.37f, 0.33f, 1.64f, -0.34f)
            curveTo(19.78f, 14.04f, 20f, 13.04f, 20f, 12f)
            curveToRelative(0f, -4.42f, -3.58f, -8f, -8f, -8f)
            close()
            moveTo(12f, 18f)
            curveToRelative(-3.31f, 0f, -6f, -2.69f, -6f, -6f)
            curveToRelative(0f, -0.79f, 0.15f, -1.56f, 0.44f, -2.25f)
            curveToRelative(0.15f, -0.36f, 0.04f, -0.77f, -0.23f, -1.04f)
            curveToRelative(-0.51f, -0.51f, -1.37f, -0.33f, -1.64f, 0.34f)
            curveTo(4.22f, 9.96f, 4f, 10.96f, 4f, 12f)
            curveToRelative(0f, 4.42f, 3.58f, 8f, 8f, 8f)
            verticalLineToRelative(1.79f)
            curveToRelative(0f, 0.45f, 0.54f, 0.67f, 0.85f, 0.35f)
            lineToRelative(2.79f, -2.79f)
            curveToRelative(0.2f, -0.2f, 0.2f, -0.51f, 0f, -0.71f)
            lineToRelative(-2.79f, -2.79f)
            curveToRelative(-0.31f, -0.31f, -0.85f, -0.09f, -0.85f, 0.36f)
            verticalLineTo(18f)
            close()
        }
    }

    val Tune: ImageVector by lazy {
        icon("Tune") {
            moveTo(3f, 18f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(5f)
            verticalLineToRelative(-2f)
            horizontalLineTo(4f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            close()
            moveTo(3f, 6f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(9f)
            verticalLineTo(5f)
            horizontalLineTo(4f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            close()
            moveTo(13f, 20f)
            verticalLineToRelative(-1f)
            horizontalLineToRelative(7f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            reflectiveCurveToRelative(-0.45f, -1f, -1f, -1f)
            horizontalLineToRelative(-7f)
            verticalLineToRelative(-1f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            reflectiveCurveToRelative(-1f, 0.45f, -1f, 1f)
            verticalLineToRelative(4f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            reflectiveCurveToRelative(1f, -0.45f, 1f, -1f)
            close()
            moveTo(7f, 10f)
            verticalLineToRelative(1f)
            horizontalLineTo(4f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(3f)
            verticalLineToRelative(1f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            reflectiveCurveToRelative(1f, -0.45f, 1f, -1f)
            verticalLineToRelative(-4f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            reflectiveCurveToRelative(-1f, 0.45f, -1f, 1f)
            close()
            moveTo(21f, 12f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            horizontalLineToRelative(-9f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(9f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            close()
            moveTo(16f, 9f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            verticalLineTo(7f)
            horizontalLineToRelative(3f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            reflectiveCurveToRelative(-0.45f, -1f, -1f, -1f)
            horizontalLineToRelative(-3f)
            verticalLineTo(4f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            reflectiveCurveToRelative(-1f, 0.45f, -1f, 1f)
            verticalLineToRelative(4f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            close()
        }
    }

    val Undo: ImageVector by lazy {
        icon("Undo", autoMirror = true) {
            moveTo(12.5f, 8f)
            curveToRelative(-2.65f, 0f, -5.05f, 0.99f, -6.9f, 2.6f)
            lineTo(3.71f, 8.71f)
            curveTo(3.08f, 8.08f, 2f, 8.52f, 2f, 9.41f)
            verticalLineTo(15f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(5.59f)
            curveToRelative(0.89f, 0f, 1.34f, -1.08f, 0.71f, -1.71f)
            lineToRelative(-1.91f, -1.91f)
            curveToRelative(1.39f, -1.16f, 3.16f, -1.88f, 5.12f, -1.88f)
            curveToRelative(3.16f, 0f, 5.89f, 1.84f, 7.19f, 4.5f)
            curveToRelative(0.27f, 0.56f, 0.91f, 0.84f, 1.5f, 0.64f)
            curveToRelative(0.71f, -0.23f, 1.07f, -1.04f, 0.75f, -1.72f)
            curveTo(20.23f, 10.42f, 16.65f, 8f, 12.5f, 8f)
            close()
        }
    }

    val VolumeUp: ImageVector by lazy {
        icon("VolumeUp") {
            moveTo(3f, 10f)
            verticalLineToRelative(4f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(3f)
            lineToRelative(3.29f, 3.29f)
            curveToRelative(0.63f, 0.63f, 1.71f, 0.18f, 1.71f, -0.71f)
            verticalLineTo(6.41f)
            curveToRelative(0f, -0.89f, -1.08f, -1.34f, -1.71f, -0.71f)
            lineTo(7f, 9f)
            horizontalLineTo(4f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            close()
            moveTo(16.5f, 12f)
            curveToRelative(0f, -1.77f, -1.02f, -3.29f, -2.5f, -4.03f)
            verticalLineToRelative(8.05f)
            curveToRelative(1.48f, -0.73f, 2.5f, -2.25f, 2.5f, -4.02f)
            close()
            moveTo(14f, 4.45f)
            verticalLineToRelative(0.2f)
            curveToRelative(0f, 0.38f, 0.25f, 0.71f, 0.6f, 0.85f)
            curveTo(17.18f, 6.53f, 19f, 9.06f, 19f, 12f)
            reflectiveCurveToRelative(-1.82f, 5.47f, -4.4f, 6.5f)
            curveToRelative(-0.36f, 0.14f, -0.6f, 0.47f, -0.6f, 0.85f)
            verticalLineToRelative(0.2f)
            curveToRelative(0f, 0.63f, 0.63f, 1.07f, 1.21f, 0.85f)
            curveTo(18.6f, 19.11f, 21f, 15.84f, 21f, 12f)
            reflectiveCurveToRelative(-2.4f, -7.11f, -5.79f, -8.4f)
            curveToRelative(-0.58f, -0.23f, -1.21f, 0.22f, -1.21f, 0.85f)
            close()
        }
    }

    private fun icon(
        name: String,
        autoMirror: Boolean = false,
        builder: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror,
    ).path(
        fill = SolidColor(Color.Black),
        strokeLineCap = StrokeCap.Butt,
        strokeLineJoin = StrokeJoin.Bevel,
        pathBuilder = builder,
    ).build()
}
