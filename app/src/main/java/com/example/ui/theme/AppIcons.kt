package com.example.ui.theme

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

object AppIcons {
    private var _directionsRun: ImageVector? = null
    val DirectionsRun: ImageVector
        get() {
            _directionsRun?.let { return it }
            val built = materialIcon(name = "Rounded.DirectionsRun", autoMirror = true) {
                materialPath {
                    moveTo(13.49f, 5.48f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2f)
                    reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
                    close()
                    moveTo(10.32f, 17.48f)
                    lineToRelative(0.57f, -2.5f)
                    lineToRelative(2.1f, 2f)
                    verticalLineToRelative(5.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-5.64f)
                    curveToRelative(0f, -0.55f, -0.22f, -1.07f, -0.62f, -1.45f)
                    lineToRelative(-1.48f, -1.41f)
                    lineToRelative(0.6f, -3.0f)
                    curveToRelative(1.07f, 1.24f, 2.62f, 2.13f, 4.36f, 2.41f)
                    curveToRelative(0.6f, 0.09f, 1.14f, -0.39f, 1.14f, -1.0f)
                    curveToRelative(0f, -0.49f, -0.36f, -0.9f, -0.85f, -0.98f)
                    curveToRelative(-1.52f, -0.25f, -2.78f, -1.15f, -3.45f, -2.33f)
                    lineToRelative(-1.0f, -1.6f)
                    curveToRelative(-0.4f, -0.6f, -1.0f, -1.0f, -1.7f, -1.0f)
                    curveToRelative(-0.3f, 0f, -0.5f, 0.1f, -0.8f, 0.1f)
                    lineTo(7.21f, 7.76f)
                    curveToRelative(-0.74f, 0.32f, -1.22f, 1.04f, -1.22f, 1.85f)
                    verticalLineToRelative(2.37f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-2.4f)
                    lineToRelative(1.8f, -0.7f)
                    lineToRelative(-1.6f, 8.1f)
                    lineToRelative(-3.92f, -0.8f)
                    curveToRelative(-0.54f, -0.11f, -1.07f, 0.24f, -1.18f, 0.78f)
                    lineTo(3.09f, 17.0f)
                    curveToRelative(-0.11f, 0.54f, 0.24f, 1.07f, 0.78f, 1.18f)
                    lineToRelative(4.11f, 0.82f)
                    curveToRelative(1.06f, 0.21f, 2.1f, -0.46f, 2.34f, -1.52f)
                    close()
                }
            }
            _directionsRun = built
            return built
        }

    private var _directionsWalk: ImageVector? = null
    val DirectionsWalk: ImageVector
        get() {
            _directionsWalk?.let { return it }
            val built = materialIcon(name = "Rounded.DirectionsWalk", autoMirror = true) {
                materialPath {
                    moveTo(13.5f, 5.5f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2f)
                    reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
                    close()
                    moveTo(9.8f, 8.9f)
                    lineTo(7.24f, 21.81f)
                    curveToRelative(-0.13f, 0.61f, 0.35f, 1.19f, 0.98f, 1.19f)
                    horizontalLineToRelative(0.08f)
                    curveToRelative(0.47f, 0f, 0.87f, -0.32f, 0.98f, -0.78f)
                    lineTo(10.9f, 15.0f)
                    lineToRelative(2.1f, 2f)
                    verticalLineToRelative(5.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-5.64f)
                    curveToRelative(0f, -0.55f, -0.22f, -1.07f, -0.62f, -1.45f)
                    lineTo(12.9f, 13.5f)
                    lineToRelative(0.6f, -3.0f)
                    curveToRelative(1.07f, 1.24f, 2.62f, 2.13f, 4.36f, 2.41f)
                    curveToRelative(0.6f, 0.09f, 1.14f, -0.39f, 1.14f, -1.0f)
                    curveToRelative(0f, -0.49f, -0.36f, -0.9f, -0.85f, -0.98f)
                    curveToRelative(-1.52f, -0.25f, -2.78f, -1.15f, -3.45f, -2.33f)
                    lineToRelative(-1.0f, -1.6f)
                    curveToRelative(-0.56f, -0.89f, -1.68f, -1.25f, -2.65f, -0.84f)
                    lineTo(7.22f, 7.78f)
                    curveTo(6.48f, 8.1f, 6.0f, 8.82f, 6.0f, 9.63f)
                    verticalLineTo(12.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    verticalLineTo(9.6f)
                    lineToRelative(1.8f, -0.7f)
                }
            }
            _directionsWalk = built
            return built
        }

    private var _redo: ImageVector? = null
    val Redo: ImageVector
        get() {
            _redo?.let { return it }
            val built = materialIcon(name = "Rounded.Redo", autoMirror = true) {
                materialPath {
                    moveTo(18.4f, 10.6f)
                    curveTo(16.55f, 8.99f, 14.15f, 8.0f, 11.5f, 8.0f)
                    curveToRelative(-4.16f, 0f, -7.74f, 2.42f, -9.44f, 5.93f)
                    curveToRelative(-0.32f, 0.67f, 0.04f, 1.47f, 0.75f, 1.71f)
                    curveToRelative(0.59f, 0.2f, 1.23f, -0.08f, 1.5f, -0.64f)
                    curveToRelative(1.3f, -2.66f, 4.03f, -4.5f, 7.19f, -4.5f)
                    curveToRelative(1.95f, 0f, 3.73f, 0.72f, 5.12f, 1.88f)
                    lineToRelative(-1.91f, 1.91f)
                    curveToRelative(-0.63f, 0.63f, -0.19f, 1.71f, 0.7f, 1.71f)
                    horizontalLineTo(21.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineTo(9.41f)
                    curveToRelative(0f, -0.89f, -1.08f, -1.34f, -1.71f, -0.71f)
                    lineToRelative(-1.89f, 1.9f)
                    close()
                }
            }
            _redo = built
            return built
        }

    private var _undo: ImageVector? = null
    val Undo: ImageVector
        get() {
            _undo?.let { return it }
            val built = materialIcon(name = "Rounded.Undo", autoMirror = true) {
                materialPath {
                    moveTo(12.5f, 8.0f)
                    curveToRelative(-2.65f, 0f, -5.05f, 0.99f, -6.9f, 2.6f)
                    lineTo(3.71f, 8.71f)
                    curveTo(3.08f, 8.08f, 2f, 8.52f, 2f, 9.41f)
                    verticalLineTo(15.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(5.59f)
                    curveToRelative(0.89f, 0f, 1.34f, -1.08f, 0.71f, -1.71f)
                    lineToRelative(-1.91f, -1.91f)
                    curveToRelative(1.39f, -1.16f, 3.16f, -1.88f, 5.12f, -1.88f)
                    curveToRelative(3.16f, 0f, 5.89f, 1.84f, 7.19f, 4.5f)
                    curveToRelative(0.27f, 0.56f, 0.91f, 0.84f, 1.5f, 0.64f)
                    curveToRelative(0.71f, -0.23f, 1.07f, -1.04f, 0.75f, -1.72f)
                    curveTo(20.23f, 10.42f, 16.65f, 8.0f, 12.5f, 8.0f)
                    close()
                }
            }
            _undo = built
            return built
        }

    private var _volumeOff: ImageVector? = null
    val VolumeOff: ImageVector
        get() {
            _volumeOff?.let { return it }
            val built = materialIcon(name = "Rounded.VolumeOff", autoMirror = true) {
                materialPath {
                    moveTo(3.63f, 3.63f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
                    lineTo(7.29f, 8.7f)
                    lineTo(7.0f, 9.0f)
                    lineTo(4.0f, 9.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(4.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(3.0f)
                    lineToRelative(3.29f, 3.29f)
                    curveToRelative(0.63f, 0.63f, 1.71f, 0.18f, 1.71f, -0.71f)
                    verticalLineToRelative(-4.17f)
                    lineToRelative(4.18f, 4.18f)
                    curveToRelative(-0.49f, 0.37f, -1.02f, 0.68f, -1.6f, 0.91f)
                    curveToRelative(-0.36f, 0.15f, -0.58f, 0.53f, -0.58f, 0.92f)
                    curveToRelative(0f, 0.72f, 0.73f, 1.18f, 1.39f, 0.91f)
                    curveToRelative(0.8f, -0.33f, 1.55f, -0.77f, 2.22f, -1.31f)
                    lineToRelative(1.34f, 1.34f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
                    lineTo(5.05f, 3.63f)
                    curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.42f, 0f)
                    close()
                    moveTo(19.0f, 12.0f)
                    curveToRelative(0f, 0.82f, -0.15f, 1.61f, -0.41f, 2.34f)
                    lineToRelative(1.53f, 1.53f)
                    curveToRelative(0.56f, -1.17f, 0.88f, -2.48f, 0.88f, -3.87f)
                    curveToRelative(0f, -3.83f, -2.4f, -7.11f, -5.78f, -8.4f)
                    curveToRelative(-0.59f, -0.23f, -1.22f, 0.23f, -1.22f, 0.86f)
                    verticalLineToRelative(0.19f)
                    curveToRelative(0f, 0.38f, 0.25f, 0.71f, 0.61f, 0.85f)
                    curveTo(17.18f, 6.54f, 19.0f, 9.06f, 19.0f, 12.0f)
                    close()
                    moveTo(10.29f, 5.71f)
                    lineToRelative(-0.17f, 0.17f)
                    lineTo(12.0f, 7.76f)
                    lineTo(12.0f, 6.41f)
                    curveToRelative(0f, -0.89f, -1.08f, -1.33f, -1.71f, -0.7f)
                    close()
                    moveTo(16.5f, 12.0f)
                    curveToRelative(0f, -1.77f, -1.02f, -3.29f, -2.5f, -4.03f)
                    verticalLineToRelative(1.79f)
                    lineToRelative(2.48f, 2.48f)
                    curveToRelative(0.01f, -0.08f, 0.02f, -0.16f, 0.02f, -0.24f)
                    close()
                }
            }
            _volumeOff = built
            return built
        }

    private var _volumeUp: ImageVector? = null
    val VolumeUp: ImageVector
        get() {
            _volumeUp?.let { return it }
            val built = materialIcon(name = "Rounded.VolumeUp", autoMirror = true) {
                materialPath {
                    moveTo(3.0f, 10.0f)
                    verticalLineToRelative(4.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(3.0f)
                    lineToRelative(3.29f, 3.29f)
                    curveToRelative(0.63f, 0.63f, 1.71f, 0.18f, 1.71f, -0.71f)
                    lineTo(12.0f, 6.41f)
                    curveToRelative(0f, -0.89f, -1.08f, -1.34f, -1.71f, -0.71f)
                    lineTo(7.0f, 9.0f)
                    lineTo(4.0f, 9.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    close()
                    moveTo(16.5f, 12.0f)
                    curveToRelative(0f, -1.77f, -1.02f, -3.29f, -2.5f, -4.03f)
                    verticalLineToRelative(8.05f)
                    curveToRelative(1.48f, -0.73f, 2.5f, -2.25f, 2.5f, -4.02f)
                    close()
                    moveTo(14.0f, 4.45f)
                    verticalLineToRelative(0.2f)
                    curveToRelative(0f, 0.38f, 0.25f, 0.71f, 0.6f, 0.85f)
                    curveTo(17.18f, 6.53f, 19.0f, 9.06f, 19.0f, 12.0f)
                    reflectiveCurveToRelative(-1.82f, 5.47f, -4.4f, 6.5f)
                    curveToRelative(-0.36f, 0.14f, -0.6f, 0.47f, -0.6f, 0.85f)
                    verticalLineToRelative(0.2f)
                    curveToRelative(0f, 0.63f, 0.63f, 1.07f, 1.21f, 0.85f)
                    curveTo(18.6f, 19.11f, 21.0f, 15.84f, 21.0f, 12.0f)
                    reflectiveCurveToRelative(-2.4f, -7.11f, -5.79f, -8.4f)
                    curveToRelative(-0.58f, -0.23f, -1.21f, 0.22f, -1.21f, 0.85f)
                    close()
                }
            }
            _volumeUp = built
            return built
        }

    private var _addRoad: ImageVector? = null
    val AddRoad: ImageVector
        get() {
            _addRoad?.let { return it }
            val built = materialIcon(name = "Rounded.AddRoad") {
                materialPath {
                    moveTo(20.0f, 18.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(2f)
                    horizontalLineToRelative(-2.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(2f)
                    verticalLineToRelative(2f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineTo(20.0f)
                    close()
                }
                materialPath {
                    moveTo(19.0f, 4.0f)
                    lineTo(19.0f, 4.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(7.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineTo(5.0f)
                    curveTo(20.0f, 4.45f, 19.55f, 4.0f, 19.0f, 4.0f)
                    close()
                }
                materialPath {
                    moveTo(5.0f, 20.0f)
                    lineTo(5.0f, 20.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineTo(5.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(0f)
                    curveTo(4.45f, 4.0f, 4.0f, 4.45f, 4.0f, 5.0f)
                    verticalLineToRelative(14.0f)
                    curveTo(4.0f, 19.55f, 4.45f, 20.0f, 5.0f, 20.0f)
                    close()
                }
                materialPath {
                    moveTo(12.0f, 8.0f)
                    lineTo(12.0f, 8.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineTo(5.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(2f)
                    curveTo(11.0f, 7.55f, 11.45f, 8.0f, 12.0f, 8.0f)
                    close()
                }
                materialPath {
                    moveTo(12.0f, 14.0f)
                    lineTo(12.0f, 14.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(2f)
                    curveTo(11.0f, 13.55f, 11.45f, 14.0f, 12.0f, 14.0f)
                    close()
                }
                materialPath {
                    moveTo(12.0f, 20.0f)
                    lineTo(12.0f, 20.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(2f)
                    curveTo(11.0f, 19.55f, 11.45f, 20.0f, 12.0f, 20.0f)
                    close()
                }
            }
            _addRoad = built
            return built
        }

    private var _apartment: ImageVector? = null
    val Apartment: ImageVector
        get() {
            _apartment?.let { return it }
            val built = materialIcon(name = "Rounded.Apartment") {
                materialPath {
                    moveTo(17.0f, 11.0f)
                    verticalLineTo(5.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineTo(9.0f)
                    curveTo(7.9f, 3.0f, 7.0f, 3.9f, 7.0f, 5.0f)
                    verticalLineToRelative(2f)
                    horizontalLineTo(5.0f)
                    curveTo(3.9f, 7.0f, 3.0f, 7.9f, 3.0f, 9.0f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(5.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineToRelative(2f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(5.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    verticalLineToRelative(-6.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineTo(17.0f)
                    close()
                    moveTo(7.0f, 19.0f)
                    horizontalLineTo(5.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(19.0f)
                    close()
                    moveTo(7.0f, 15.0f)
                    horizontalLineTo(5.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(15.0f)
                    close()
                    moveTo(7.0f, 11.0f)
                    horizontalLineTo(5.0f)
                    verticalLineTo(9.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(11.0f)
                    close()
                    moveTo(11.0f, 15.0f)
                    horizontalLineTo(9.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(15.0f)
                    close()
                    moveTo(11.0f, 11.0f)
                    horizontalLineTo(9.0f)
                    verticalLineTo(9.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(11.0f)
                    close()
                    moveTo(11.0f, 7.0f)
                    horizontalLineTo(9.0f)
                    verticalLineTo(5.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(7.0f)
                    close()
                    moveTo(15.0f, 15.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(15.0f)
                    close()
                    moveTo(15.0f, 11.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineTo(9.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(11.0f)
                    close()
                    moveTo(15.0f, 7.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineTo(5.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(7.0f)
                    close()
                    moveTo(19.0f, 19.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(19.0f)
                    close()
                    moveTo(19.0f, 15.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(15.0f)
                    close()
                }
            }
            _apartment = built
            return built
        }

    private var _arrowDownward: ImageVector? = null
    val ArrowDownward: ImageVector
        get() {
            _arrowDownward?.let { return it }
            val built = materialIcon(name = "Rounded.ArrowDownward") {
                materialPath {
                    moveTo(11.0f, 5.0f)
                    verticalLineToRelative(11.17f)
                    lineToRelative(-4.88f, -4.88f)
                    curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.42f, 0f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
                    lineToRelative(6.59f, 6.59f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
                    lineToRelative(6.59f, -6.59f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
                    curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
                    lineTo(13.0f, 16.17f)
                    verticalLineTo(5.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    close()
                }
            }
            _arrowDownward = built
            return built
        }

    private var _arrowUpward: ImageVector? = null
    val ArrowUpward: ImageVector
        get() {
            _arrowUpward?.let { return it }
            val built = materialIcon(name = "Rounded.ArrowUpward") {
                materialPath {
                    moveTo(13.0f, 19.0f)
                    verticalLineTo(7.83f)
                    lineToRelative(4.88f, 4.88f)
                    curveToRelative(0.39f, 0.39f, 1.03f, 0.39f, 1.42f, 0f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
                    lineToRelative(-6.59f, -6.59f)
                    curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
                    lineToRelative(-6.6f, 6.58f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
                    lineTo(11.0f, 7.83f)
                    verticalLineTo(19.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    close()
                }
            }
            _arrowUpward = built
            return built
        }

    private var _autoAwesome: ImageVector? = null
    val AutoAwesome: ImageVector
        get() {
            _autoAwesome?.let { return it }
            val built = materialIcon(name = "Rounded.AutoAwesome") {
                materialPath {
                    moveTo(19.46f, 8.0f)
                    lineToRelative(0.79f, -1.75f)
                    lineTo(22.0f, 5.46f)
                    curveToRelative(0.39f, -0.18f, 0.39f, -0.73f, 0f, -0.91f)
                    lineToRelative(-1.75f, -0.79f)
                    lineTo(19.46f, 2f)
                    curveToRelative(-0.18f, -0.39f, -0.73f, -0.39f, -0.91f, 0f)
                    lineToRelative(-0.79f, 1.75f)
                    lineTo(16.0f, 4.54f)
                    curveToRelative(-0.39f, 0.18f, -0.39f, 0.73f, 0f, 0.91f)
                    lineToRelative(1.75f, 0.79f)
                    lineTo(18.54f, 8.0f)
                    curveTo(18.72f, 8.39f, 19.28f, 8.39f, 19.46f, 8.0f)
                    close()
                    moveTo(11.5f, 9.5f)
                    lineTo(9.91f, 6.0f)
                    curveTo(9.56f, 5.22f, 8.44f, 5.22f, 8.09f, 6.0f)
                    lineTo(6.5f, 9.5f)
                    lineTo(3.0f, 11.09f)
                    curveToRelative(-0.78f, 0.36f, -0.78f, 1.47f, 0f, 1.82f)
                    lineToRelative(3.5f, 1.59f)
                    lineTo(8.09f, 18.0f)
                    curveToRelative(0.36f, 0.78f, 1.47f, 0.78f, 1.82f, 0f)
                    lineToRelative(1.59f, -3.5f)
                    lineToRelative(3.5f, -1.59f)
                    curveToRelative(0.78f, -0.36f, 0.78f, -1.47f, 0f, -1.82f)
                    lineTo(11.5f, 9.5f)
                    close()
                    moveTo(18.54f, 16.0f)
                    lineToRelative(-0.79f, 1.75f)
                    lineTo(16.0f, 18.54f)
                    curveToRelative(-0.39f, 0.18f, -0.39f, 0.73f, 0f, 0.91f)
                    lineToRelative(1.75f, 0.79f)
                    lineTo(18.54f, 22.0f)
                    curveToRelative(0.18f, 0.39f, 0.73f, 0.39f, 0.91f, 0f)
                    lineToRelative(0.79f, -1.75f)
                    lineTo(22.0f, 19.46f)
                    curveToRelative(0.39f, -0.18f, 0.39f, -0.73f, 0f, -0.91f)
                    lineToRelative(-1.75f, -0.79f)
                    lineTo(19.46f, 16.0f)
                    curveTo(19.28f, 15.61f, 18.72f, 15.61f, 18.54f, 16.0f)
                    close()
                }
            }
            _autoAwesome = built
            return built
        }

    private var _autoFixHigh: ImageVector? = null
    val AutoFixHigh: ImageVector
        get() {
            _autoFixHigh?.let { return it }
            val built = materialIcon(name = "Rounded.AutoFixHigh") {
                materialPath {
                    moveTo(20.45f, 6.0f)
                    lineToRelative(0.49f, -1.06f)
                    lineTo(22.0f, 4.45f)
                    curveToRelative(0.39f, -0.18f, 0.39f, -0.73f, 0f, -0.91f)
                    lineToRelative(-1.06f, -0.49f)
                    lineTo(20.45f, 2f)
                    curveToRelative(-0.18f, -0.39f, -0.73f, -0.39f, -0.91f, 0f)
                    lineToRelative(-0.49f, 1.06f)
                    lineTo(18.0f, 3.55f)
                    curveToRelative(-0.39f, 0.18f, -0.39f, 0.73f, 0f, 0.91f)
                    lineToRelative(1.06f, 0.49f)
                    lineTo(19.55f, 6.0f)
                    curveTo(19.72f, 6.39f, 20.28f, 6.39f, 20.45f, 6.0f)
                    close()
                }
                materialPath {
                    moveTo(8.95f, 6.0f)
                    lineToRelative(0.49f, -1.06f)
                    lineToRelative(1.06f, -0.49f)
                    curveToRelative(0.39f, -0.18f, 0.39f, -0.73f, 0f, -0.91f)
                    lineTo(9.44f, 3.06f)
                    lineTo(8.95f, 2f)
                    curveTo(8.78f, 1.61f, 8.22f, 1.61f, 8.05f, 2f)
                    lineTo(7.56f, 3.06f)
                    lineTo(6.5f, 3.55f)
                    curveToRelative(-0.39f, 0.18f, -0.39f, 0.73f, 0f, 0.91f)
                    lineToRelative(1.06f, 0.49f)
                    lineTo(8.05f, 6.0f)
                    curveTo(8.22f, 6.39f, 8.78f, 6.39f, 8.95f, 6.0f)
                    close()
                }
                materialPath {
                    moveTo(19.55f, 13.5f)
                    lineToRelative(-0.49f, 1.06f)
                    lineTo(18.0f, 15.05f)
                    curveToRelative(-0.39f, 0.18f, -0.39f, 0.73f, 0f, 0.91f)
                    lineToRelative(1.06f, 0.49f)
                    lineToRelative(0.49f, 1.06f)
                    curveToRelative(0.18f, 0.39f, 0.73f, 0.39f, 0.91f, 0f)
                    lineToRelative(0.49f, -1.06f)
                    lineTo(22.0f, 15.95f)
                    curveToRelative(0.39f, -0.18f, 0.39f, -0.73f, 0f, -0.91f)
                    lineToRelative(-1.06f, -0.49f)
                    lineToRelative(-0.49f, -1.06f)
                    curveTo(20.28f, 13.11f, 19.72f, 13.11f, 19.55f, 13.5f)
                    close()
                }
                materialPath {
                    moveTo(17.71f, 9.12f)
                    lineToRelative(-2.83f, -2.83f)
                    curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
                    lineTo(2.29f, 17.46f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
                    lineToRelative(2.83f, 2.83f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
                    lineToRelative(11.17f, -11.17f)
                    curveTo(18.1f, 10.15f, 18.1f, 9.51f, 17.71f, 9.12f)
                    close()
                    moveTo(14.21f, 11.21f)
                    lineToRelative(-1.41f, -1.41f)
                    lineToRelative(1.38f, -1.38f)
                    lineToRelative(1.41f, 1.41f)
                    lineTo(14.21f, 11.21f)
                    close()
                }
            }
            _autoFixHigh = built
            return built
        }

    private var _centerFocusStrong: ImageVector? = null
    val CenterFocusStrong: ImageVector
        get() {
            _centerFocusStrong?.let { return it }
            val built = materialIcon(name = "Rounded.CenterFocusStrong") {
                materialPath {
                    moveTo(12.0f, 8.0f)
                    curveToRelative(-2.21f, 0f, -4.0f, 1.79f, -4.0f, 4.0f)
                    reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
                    reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
                    reflectiveCurveToRelative(-1.79f, -4.0f, -4.0f, -4.0f)
                    close()
                    moveTo(4.0f, 15.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    lineTo(6.0f, 19.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    close()
                    moveTo(5.0f, 6.0f)
                    curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
                    horizontalLineToRelative(2f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    lineTo(5.0f, 3.0f)
                    curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    lineTo(5.0f, 6.0f)
                    close()
                    moveTo(19.0f, 3.0f)
                    horizontalLineToRelative(-3.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(2f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    verticalLineToRelative(2f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    lineTo(21.0f, 5.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(19.0f, 18.0f)
                    curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
                    horizontalLineToRelative(-2.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(2f)
                    close()
                }
            }
            _centerFocusStrong = built
            return built
        }

    private var _cloudDownload: ImageVector? = null
    val CloudDownload: ImageVector
        get() {
            _cloudDownload?.let { return it }
            val built = materialIcon(name = "Rounded.CloudDownload") {
                materialPath {
                    moveTo(19.35f, 10.04f)
                    curveTo(18.67f, 6.59f, 15.64f, 4.0f, 12.0f, 4.0f)
                    curveTo(9.11f, 4.0f, 6.6f, 5.64f, 5.35f, 8.04f)
                    curveTo(2.34f, 8.36f, 0f, 10.91f, 0f, 14.0f)
                    curveToRelative(0f, 3.31f, 2.69f, 6.0f, 6.0f, 6.0f)
                    horizontalLineToRelative(13.0f)
                    curveToRelative(2.76f, 0f, 5.0f, -2.24f, 5.0f, -5.0f)
                    curveToRelative(0f, -2.64f, -2.05f, -4.78f, -4.65f, -4.96f)
                    close()
                    moveTo(17.0f, 13.0f)
                    lineToRelative(-4.65f, 4.65f)
                    curveToRelative(-0.2f, 0.2f, -0.51f, 0.2f, -0.71f, 0f)
                    lineTo(7.0f, 13.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineTo(9.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(4.0f)
                    horizontalLineToRelative(3.0f)
                    close()
                }
            }
            _cloudDownload = built
            return built
        }

    private var _construction: ImageVector? = null
    val Construction: ImageVector
        get() {
            _construction?.let { return it }
            val built = materialIcon(name = "Rounded.Construction") {
                materialPath {
                    moveTo(20.99f, 17.99f)
                    lineToRelative(-4.94f, -4.94f)
                    lineToRelative(-2.12f, 2.12f)
                    lineToRelative(4.94f, 4.94f)
                    curveToRelative(0.59f, 0.59f, 1.54f, 0.59f, 2.12f, 0f)
                    curveTo(21.57f, 19.52f, 21.57f, 18.57f, 20.99f, 17.99f)
                    close()
                }
                materialPath {
                    moveTo(17.65f, 10.0f)
                    curveToRelative(1.93f, 0f, 3.5f, -1.57f, 3.5f, -3.5f)
                    curveToRelative(0f, -0.58f, -0.16f, -1.12f, -0.41f, -1.6f)
                    lineToRelative(-2.7f, 2.7f)
                    lineToRelative(-1.49f, -1.49f)
                    lineToRelative(2.7f, -2.7f)
                    curveTo(18.77f, 3.16f, 18.23f, 3.0f, 17.65f, 3.0f)
                    curveToRelative(-1.93f, 0f, -3.5f, 1.57f, -3.5f, 3.5f)
                    curveToRelative(0f, 0.41f, 0.08f, 0.8f, 0.21f, 1.16f)
                    lineToRelative(-1.85f, 1.85f)
                    lineToRelative(-1.78f, -1.78f)
                    lineToRelative(0f, 0f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
                    lineToRelative(-0.71f, -0.71f)
                    lineToRelative(2.12f, -2.12f)
                    curveToRelative(-1.17f, -1.17f, -3.07f, -1.17f, -4.24f, 0f)
                    lineTo(5.08f, 6.32f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
                    lineToRelative(0.71f, 0.71f)
                    horizontalLineTo(3.25f)
                    curveToRelative(-0.19f, 0f, -0.37f, 0.07f, -0.5f, 0.21f)
                    curveToRelative(-0.28f, 0.28f, -0.28f, 0.72f, 0f, 1f)
                    lineToRelative(2.54f, 2.54f)
                    curveToRelative(0.28f, 0.28f, 0.72f, 0.28f, 1f, 0f)
                    curveToRelative(0.13f, -0.13f, 0.21f, -0.31f, 0.21f, -0.5f)
                    verticalLineTo(9.15f)
                    lineTo(7.2f, 9.85f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
                    lineToRelative(1.78f, 1.78f)
                    lineToRelative(-6.35f, 6.35f)
                    curveToRelative(-0.59f, 0.59f, -0.59f, 1.54f, 0f, 2.12f)
                    verticalLineToRelative(0f)
                    curveToRelative(0.59f, 0.59f, 1.54f, 0.59f, 2.12f, 0f)
                    lineTo(16.48f, 9.79f)
                    curveTo(16.85f, 9.92f, 17.24f, 10.0f, 17.65f, 10.0f)
                    close()
                }
            }
            _construction = built
            return built
        }

    private var _contentCopy: ImageVector? = null
    val ContentCopy: ImageVector
        get() {
            _contentCopy?.let { return it }
            val built = materialIcon(name = "Rounded.ContentCopy") {
                materialPath {
                    moveTo(15.0f, 20.0f)
                    horizontalLineTo(5.0f)
                    verticalLineTo(7.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(0f)
                    curveTo(3.45f, 6.0f, 3.0f, 6.45f, 3.0f, 7.0f)
                    verticalLineToRelative(13.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(10.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(0f)
                    curveTo(16.0f, 20.45f, 15.55f, 20.0f, 15.0f, 20.0f)
                    close()
                    moveTo(20.0f, 16.0f)
                    verticalLineTo(4.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineTo(9.0f)
                    curveTo(7.9f, 2f, 7.0f, 2.9f, 7.0f, 4.0f)
                    verticalLineToRelative(12.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(9.0f)
                    curveTo(19.1f, 18.0f, 20.0f, 17.1f, 20.0f, 16.0f)
                    close()
                    moveTo(18.0f, 16.0f)
                    horizontalLineTo(9.0f)
                    verticalLineTo(4.0f)
                    horizontalLineToRelative(9.0f)
                    verticalLineTo(16.0f)
                    close()
                }
            }
            _contentCopy = built
            return built
        }

    private var _developerMode: ImageVector? = null
    val DeveloperMode: ImageVector
        get() {
            _developerMode?.let { return it }
            val built = materialIcon(name = "Rounded.DeveloperMode") {
                materialPath {
                    moveTo(7.0f, 5.0f)
                    horizontalLineToRelative(10.0f)
                    verticalLineToRelative(1f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    lineTo(19.0f, 3.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -1.99f, -2.0f, -1.99f)
                    lineTo(7.0f, 1f)
                    curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    lineTo(7.0f, 5.0f)
                    close()
                    moveTo(16.12f, 15.88f)
                    lineToRelative(3.17f, -3.17f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
                    lineToRelative(-3.17f, -3.17f)
                    curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.42f, 0f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
                    lineTo(17.17f, 12.0f)
                    lineToRelative(-2.47f, 2.47f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
                    curveToRelative(0.39f, 0.39f, 1.03f, 0.39f, 1.42f, 0f)
                    close()
                    moveTo(9.29f, 14.46f)
                    lineTo(6.83f, 12.0f)
                    lineToRelative(2.46f, -2.46f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
                    curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.42f, 0f)
                    lineTo(4.7f, 11.3f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
                    lineToRelative(3.17f, 3.17f)
                    curveToRelative(0.39f, 0.39f, 1.03f, 0.39f, 1.42f, 0f)
                    curveToRelative(0.4f, -0.39f, 0.39f, -1.03f, 0f, -1.42f)
                    close()
                    moveTo(17.0f, 19.0f)
                    lineTo(7.0f, 19.0f)
                    verticalLineToRelative(-1.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(10.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(1f)
                    close()
                }
            }
            _developerMode = built
            return built
        }

    private var _directionsCar: ImageVector? = null
    val DirectionsCar: ImageVector
        get() {
            _directionsCar?.let { return it }
            val built = materialIcon(name = "Rounded.DirectionsCar") {
                materialPath {
                    moveTo(18.92f, 6.01f)
                    curveTo(18.72f, 5.42f, 18.16f, 5.0f, 17.5f, 5.0f)
                    horizontalLineToRelative(-11.0f)
                    curveToRelative(-0.66f, 0f, -1.21f, 0.42f, -1.42f, 1.01f)
                    lineToRelative(-1.97f, 5.67f)
                    curveToRelative(-0.07f, 0.21f, -0.11f, 0.43f, -0.11f, 0.66f)
                    verticalLineToRelative(7.16f)
                    curveToRelative(0f, 0.83f, 0.67f, 1.5f, 1.5f, 1.5f)
                    reflectiveCurveTo(6.0f, 20.33f, 6.0f, 19.5f)
                    lineTo(6.0f, 19.0f)
                    horizontalLineToRelative(12.0f)
                    verticalLineToRelative(0.5f)
                    curveToRelative(0f, 0.82f, 0.67f, 1.5f, 1.5f, 1.5f)
                    curveToRelative(0.82f, 0f, 1.5f, -0.67f, 1.5f, -1.5f)
                    verticalLineToRelative(-7.16f)
                    curveToRelative(0f, -0.22f, -0.04f, -0.45f, -0.11f, -0.66f)
                    lineToRelative(-1.97f, -5.67f)
                    close()
                    moveTo(6.5f, 16.0f)
                    curveToRelative(-0.83f, 0f, -1.5f, -0.67f, -1.5f, -1.5f)
                    reflectiveCurveTo(5.67f, 13.0f, 6.5f, 13.0f)
                    reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
                    reflectiveCurveTo(7.33f, 16.0f, 6.5f, 16.0f)
                    close()
                    moveTo(17.5f, 16.0f)
                    curveToRelative(-0.83f, 0f, -1.5f, -0.67f, -1.5f, -1.5f)
                    reflectiveCurveToRelative(0.67f, -1.5f, 1.5f, -1.5f)
                    reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
                    reflectiveCurveToRelative(-0.67f, 1.5f, -1.5f, 1.5f)
                    close()
                    moveTo(5.0f, 11.0f)
                    lineToRelative(1.27f, -3.82f)
                    curveToRelative(0.14f, -0.4f, 0.52f, -0.68f, 0.95f, -0.68f)
                    horizontalLineToRelative(9.56f)
                    curveToRelative(0.43f, 0f, 0.81f, 0.28f, 0.95f, 0.68f)
                    lineTo(19.0f, 11.0f)
                    lineTo(5.0f, 11.0f)
                    close()
                }
            }
            _directionsCar = built
            return built
        }

    private var _editRoad: ImageVector? = null
    val EditRoad: ImageVector
        get() {
            _editRoad?.let { return it }
            val built = materialIcon(name = "Rounded.EditRoad") {
                materialPath {
                    moveTo(17.0f, 4.0f)
                    lineTo(17.0f, 4.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(6.9f)
                    lineToRelative(2f, -2.0f)
                    verticalLineTo(5.0f)
                    curveTo(18.0f, 4.45f, 17.55f, 4.0f, 17.0f, 4.0f)
                    close()
                }
                materialPath {
                    moveTo(5.0f, 20.0f)
                    lineTo(5.0f, 20.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineTo(5.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(0f)
                    curveTo(4.45f, 4.0f, 4.0f, 4.45f, 4.0f, 5.0f)
                    verticalLineToRelative(14.0f)
                    curveTo(4.0f, 19.55f, 4.45f, 20.0f, 5.0f, 20.0f)
                    close()
                }
                materialPath {
                    moveTo(11.0f, 8.0f)
                    lineTo(11.0f, 8.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineTo(5.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(2f)
                    curveTo(10.0f, 7.55f, 10.45f, 8.0f, 11.0f, 8.0f)
                    close()
                }
                materialPath {
                    moveTo(11.0f, 14.0f)
                    lineTo(11.0f, 14.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(2f)
                    curveTo(10.0f, 13.55f, 10.45f, 14.0f, 11.0f, 14.0f)
                    close()
                }
                materialPath {
                    moveTo(11.0f, 20.0f)
                    lineTo(11.0f, 20.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(2f)
                    curveTo(10.0f, 19.55f, 10.45f, 20.0f, 11.0f, 20.0f)
                    close()
                }
                materialPath {
                    moveTo(22.56f, 12.59f)
                    lineToRelative(-1.15f, -1.15f)
                    curveToRelative(-0.59f, -0.59f, -1.54f, -0.59f, -2.12f, 0f)
                    lineTo(14.0f, 16.73f)
                    verticalLineToRelative(2.77f)
                    curveToRelative(0f, 0.28f, 0.22f, 0.5f, 0.5f, 0.5f)
                    horizontalLineToRelative(2.77f)
                    lineToRelative(5.29f, -5.29f)
                    curveTo(23.15f, 14.12f, 23.15f, 13.17f, 22.56f, 12.59f)
                    close()
                    moveTo(16.58f, 18.45f)
                    horizontalLineToRelative(-1.03f)
                    verticalLineToRelative(-1.03f)
                    lineTo(19.0f, 13.97f)
                    lineTo(20.03f, 15.0f)
                    lineTo(16.58f, 18.45f)
                    close()
                }
            }
            _editRoad = built
            return built
        }

    private var _fileDownload: ImageVector? = null
    val FileDownload: ImageVector
        get() {
            _fileDownload?.let { return it }
            val built = materialIcon(name = "Rounded.FileDownload") {
                materialPath {
                    moveTo(16.59f, 9.0f)
                    horizontalLineTo(15.0f)
                    verticalLineTo(4.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-4.0f)
                    curveTo(9.45f, 3.0f, 9.0f, 3.45f, 9.0f, 4.0f)
                    verticalLineToRelative(5.0f)
                    horizontalLineTo(7.41f)
                    curveToRelative(-0.89f, 0f, -1.34f, 1.08f, -0.71f, 1.71f)
                    lineToRelative(4.59f, 4.59f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
                    lineToRelative(4.59f, -4.59f)
                    curveTo(17.92f, 10.08f, 17.48f, 9.0f, 16.59f, 9.0f)
                    close()
                    moveTo(5.0f, 19.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineTo(6.0f)
                    curveTo(5.45f, 18.0f, 5.0f, 18.45f, 5.0f, 19.0f)
                    close()
                }
            }
            _fileDownload = built
            return built
        }

    private var _fileUpload: ImageVector? = null
    val FileUpload: ImageVector
        get() {
            _fileUpload?.let { return it }
            val built = materialIcon(name = "Rounded.FileUpload") {
                materialPath {
                    moveTo(7.4f, 10.0f)
                    horizontalLineToRelative(1.59f)
                    verticalLineToRelative(5.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(4.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-5.0f)
                    horizontalLineToRelative(1.59f)
                    curveToRelative(0.89f, 0f, 1.34f, -1.08f, 0.71f, -1.71f)
                    lineTo(12.7f, 3.7f)
                    curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
                    lineTo(6.7f, 8.29f)
                    curveTo(6.07f, 8.92f, 6.51f, 10.0f, 7.4f, 10.0f)
                    close()
                    moveTo(5.0f, 19.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineTo(6.0f)
                    curveTo(5.45f, 18.0f, 5.0f, 18.45f, 5.0f, 19.0f)
                    close()
                }
            }
            _fileUpload = built
            return built
        }

    private var _flag: ImageVector? = null
    val Flag: ImageVector
        get() {
            _flag?.let { return it }
            val built = materialIcon(name = "Rounded.Flag") {
                materialPath {
                    moveTo(14.4f, 6.0f)
                    lineToRelative(-0.24f, -1.2f)
                    curveToRelative(-0.09f, -0.46f, -0.5f, -0.8f, -0.98f, -0.8f)
                    horizontalLineTo(6.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(15.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-6.0f)
                    horizontalLineToRelative(5.6f)
                    lineToRelative(0.24f, 1.2f)
                    curveToRelative(0.09f, 0.47f, 0.5f, 0.8f, 0.98f, 0.8f)
                    horizontalLineTo(19.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineTo(7.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-4.6f)
                    close()
                }
            }
            _flag = built
            return built
        }

    private var _folderOpen: ImageVector? = null
    val FolderOpen: ImageVector
        get() {
            _folderOpen?.let { return it }
            val built = materialIcon(name = "Rounded.FolderOpen") {
                materialPath {
                    moveTo(20.0f, 6.0f)
                    horizontalLineToRelative(-8.0f)
                    lineToRelative(-1.41f, -1.41f)
                    curveTo(10.21f, 4.21f, 9.7f, 4.0f, 9.17f, 4.0f)
                    lineTo(4.0f, 4.0f)
                    curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f)
                    lineTo(2f, 18.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(22.0f, 8.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(19.0f, 18.0f)
                    lineTo(5.0f, 18.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    lineTo(4.0f, 9.0f)
                    curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    verticalLineToRelative(8.0f)
                    curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
                    close()
                }
            }
            _folderOpen = built
            return built
        }

    private var _gpsFixed: ImageVector? = null
    val GpsFixed: ImageVector
        get() {
            _gpsFixed?.let { return it }
            val built = materialIcon(name = "Rounded.GpsFixed") {
                materialPath {
                    moveTo(12.0f, 8.0f)
                    curveToRelative(-2.21f, 0f, -4.0f, 1.79f, -4.0f, 4.0f)
                    reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
                    reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
                    reflectiveCurveToRelative(-1.79f, -4.0f, -4.0f, -4.0f)
                    close()
                    moveTo(20.94f, 11.0f)
                    curveToRelative(-0.46f, -4.17f, -3.77f, -7.48f, -7.94f, -7.94f)
                    lineTo(13.0f, 2f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(1.06f)
                    curveTo(6.83f, 3.52f, 3.52f, 6.83f, 3.06f, 11.0f)
                    lineTo(2f, 11.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(1.06f)
                    curveToRelative(0.46f, 4.17f, 3.77f, 7.48f, 7.94f, 7.94f)
                    lineTo(11.0f, 22.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-1.06f)
                    curveToRelative(4.17f, -0.46f, 7.48f, -3.77f, 7.94f, -7.94f)
                    lineTo(22.0f, 13.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-1.06f)
                    close()
                    moveTo(12.0f, 19.0f)
                    curveToRelative(-3.87f, 0f, -7.0f, -3.13f, -7.0f, -7.0f)
                    reflectiveCurveToRelative(3.13f, -7.0f, 7.0f, -7.0f)
                    reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
                    reflectiveCurveToRelative(-3.13f, 7.0f, -7.0f, 7.0f)
                    close()
                }
            }
            _gpsFixed = built
            return built
        }

    private var _gridOn: ImageVector? = null
    val GridOn: ImageVector
        get() {
            _gridOn?.let { return it }
            val built = materialIcon(name = "Rounded.GridOn") {
                materialPath {
                    moveTo(20.0f, 2f)
                    lineTo(4.0f, 2f)
                    curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
                    verticalLineToRelative(16.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(22.0f, 4.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(8.0f, 20.0f)
                    lineTo(5.0f, 20.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(4.0f)
                    close()
                    moveTo(8.0f, 14.0f)
                    lineTo(4.0f, 14.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(4.0f)
                    close()
                    moveTo(8.0f, 8.0f)
                    lineTo(4.0f, 8.0f)
                    lineTo(4.0f, 5.0f)
                    curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(4.0f)
                    close()
                    moveTo(14.0f, 20.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(4.0f)
                    close()
                    moveTo(14.0f, 14.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(4.0f)
                    close()
                    moveTo(14.0f, 8.0f)
                    horizontalLineToRelative(-4.0f)
                    lineTo(10.0f, 4.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(4.0f)
                    close()
                    moveTo(19.0f, 20.0f)
                    horizontalLineToRelative(-3.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
                    close()
                    moveTo(20.0f, 14.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(4.0f)
                    close()
                    moveTo(20.0f, 8.0f)
                    horizontalLineToRelative(-4.0f)
                    lineTo(16.0f, 4.0f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    verticalLineToRelative(3.0f)
                    close()
                }
            }
            _gridOn = built
            return built
        }

    private var _homeWork: ImageVector? = null
    val HomeWork: ImageVector
        get() {
            _homeWork?.let { return it }
            val built = materialIcon(name = "Rounded.HomeWork") {
                materialPath {
                    moveTo(14.16f, 10.4f)
                    lineToRelative(-5.0f, -3.57f)
                    curveToRelative(-0.7f, -0.5f, -1.63f, -0.5f, -2.32f, 0f)
                    lineToRelative(-5.0f, 3.57f)
                    curveTo(1.31f, 10.78f, 1f, 11.38f, 1f, 12.03f)
                    verticalLineTo(20.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(-6.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(4.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-7.97f)
                    curveTo(15.0f, 11.38f, 14.69f, 10.78f, 14.16f, 10.4f)
                    close()
                }
                materialPath {
                    moveTo(21.03f, 3.0f)
                    horizontalLineToRelative(-9.06f)
                    curveTo(10.88f, 3.0f, 10.0f, 3.88f, 10.0f, 4.97f)
                    lineToRelative(0.09f, 0.09f)
                    curveToRelative(0.08f, 0.05f, 0.16f, 0.09f, 0.24f, 0.14f)
                    lineToRelative(5.0f, 3.57f)
                    curveToRelative(0.76f, 0.54f, 1.3f, 1.34f, 1.54f, 2.23f)
                    horizontalLineTo(19.0f)
                    verticalLineToRelative(2f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2f)
                    horizontalLineToRelative(2f)
                    verticalLineToRelative(2f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(3.0f)
                    verticalLineToRelative(1f)
                    horizontalLineToRelative(4.03f)
                    curveToRelative(1.09f, 0f, 1.97f, -0.88f, 1.97f, -1.97f)
                    verticalLineTo(4.97f)
                    curveTo(23.0f, 3.88f, 22.12f, 3.0f, 21.03f, 3.0f)
                    close()
                    moveTo(19.0f, 9.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineTo(7.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(9.0f)
                    close()
                }
            }
            _homeWork = built
            return built
        }

    private var _monitor: ImageVector? = null
    val Monitor: ImageVector
        get() {
            _monitor?.let { return it }
            val built = materialIcon(name = "Rounded.Monitor") {
                materialPath {
                    moveTo(20.0f, 3.0f)
                    horizontalLineTo(4.0f)
                    curveTo(2.9f, 3.0f, 2f, 3.9f, 2f, 5.0f)
                    verticalLineToRelative(11.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(-0.55f, 0.55f, -1.0f, 0.87f, -1.0f, 1.59f)
                    verticalLineToRelative(0f)
                    curveTo(6.0f, 20.37f, 6.63f, 21.0f, 7.41f, 21.0f)
                    horizontalLineToRelative(9.17f)
                    curveToRelative(0.78f, 0f, 1.41f, -0.63f, 1.41f, -1.41f)
                    verticalLineToRelative(0f)
                    curveToRelative(0f, -0.72f, -0.44f, -1.03f, -1.0f, -1.59f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    verticalLineTo(5.0f)
                    curveTo(22.0f, 3.9f, 21.1f, 3.0f, 20.0f, 3.0f)
                    close()
                    moveTo(20.0f, 16.0f)
                    horizontalLineTo(4.0f)
                    verticalLineTo(5.0f)
                    horizontalLineToRelative(16.0f)
                    verticalLineTo(16.0f)
                    close()
                }
            }
            _monitor = built
            return built
        }

    private var _openWith: ImageVector? = null
    val OpenWith: ImageVector
        get() {
            _openWith?.let { return it }
            val built = materialIcon(name = "Rounded.OpenWith") {
                materialPath {
                    moveTo(10.5f, 9.0f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(0.28f, 0f, 0.5f, -0.22f, 0.5f, -0.5f)
                    lineTo(14.0f, 6.0f)
                    horizontalLineToRelative(1.79f)
                    curveToRelative(0.45f, 0f, 0.67f, -0.54f, 0.35f, -0.85f)
                    lineToRelative(-3.79f, -3.79f)
                    curveToRelative(-0.2f, -0.2f, -0.51f, -0.2f, -0.71f, 0f)
                    lineTo(7.85f, 5.15f)
                    curveToRelative(-0.31f, 0.31f, -0.09f, 0.85f, 0.36f, 0.85f)
                    lineTo(10.0f, 6.0f)
                    verticalLineToRelative(2.5f)
                    curveToRelative(0f, 0.28f, 0.22f, 0.5f, 0.5f, 0.5f)
                    close()
                    moveTo(8.5f, 10.0f)
                    lineTo(6.0f, 10.0f)
                    lineTo(6.0f, 8.21f)
                    curveToRelative(0f, -0.45f, -0.54f, -0.67f, -0.85f, -0.35f)
                    lineToRelative(-3.79f, 3.79f)
                    curveToRelative(-0.2f, 0.2f, -0.2f, 0.51f, 0f, 0.71f)
                    lineToRelative(3.79f, 3.79f)
                    curveToRelative(0.31f, 0.31f, 0.85f, 0.09f, 0.85f, -0.36f)
                    lineTo(6.0f, 14.0f)
                    horizontalLineToRelative(2.5f)
                    curveToRelative(0.28f, 0f, 0.5f, -0.22f, 0.5f, -0.5f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0f, -0.28f, -0.22f, -0.5f, -0.5f, -0.5f)
                    close()
                    moveTo(22.65f, 11.65f)
                    lineToRelative(-3.79f, -3.79f)
                    curveToRelative(-0.32f, -0.32f, -0.86f, -0.1f, -0.86f, 0.35f)
                    lineTo(18.0f, 10.0f)
                    horizontalLineToRelative(-2.5f)
                    curveToRelative(-0.28f, 0f, -0.5f, 0.22f, -0.5f, 0.5f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0f, 0.28f, 0.22f, 0.5f, 0.5f, 0.5f)
                    lineTo(18.0f, 14.0f)
                    verticalLineToRelative(1.79f)
                    curveToRelative(0f, 0.45f, 0.54f, 0.67f, 0.85f, 0.35f)
                    lineToRelative(3.79f, -3.79f)
                    curveToRelative(0.2f, -0.19f, 0.2f, -0.51f, 0.01f, -0.7f)
                    close()
                    moveTo(13.5f, 15.0f)
                    horizontalLineToRelative(-3.0f)
                    curveToRelative(-0.28f, 0f, -0.5f, 0.22f, -0.5f, 0.5f)
                    lineTo(10.0f, 18.0f)
                    lineTo(8.21f, 18.0f)
                    curveToRelative(-0.45f, 0f, -0.67f, 0.54f, -0.35f, 0.85f)
                    lineToRelative(3.79f, 3.79f)
                    curveToRelative(0.2f, 0.2f, 0.51f, 0.2f, 0.71f, 0f)
                    lineToRelative(3.79f, -3.79f)
                    curveToRelative(0.31f, -0.31f, 0.09f, -0.85f, -0.35f, -0.85f)
                    lineTo(14.0f, 18.0f)
                    verticalLineToRelative(-2.5f)
                    curveToRelative(0f, -0.28f, -0.22f, -0.5f, -0.5f, -0.5f)
                    close()
                }
            }
            _openWith = built
            return built
        }

    private var _public: ImageVector? = null
    val Public: ImageVector
        get() {
            _public?.let { return it }
            val built = materialIcon(name = "Rounded.Public") {
                materialPath {
                    moveTo(12.0f, 2f)
                    curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12.0f)
                    reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                    reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                    reflectiveCurveTo(17.52f, 2f, 12.0f, 2f)
                    close()
                    moveTo(11.0f, 19.93f)
                    curveToRelative(-3.95f, -0.49f, -7.0f, -3.85f, -7.0f, -7.93f)
                    curveToRelative(0f, -0.62f, 0.08f, -1.21f, 0.21f, -1.79f)
                    lineTo(9.0f, 15.0f)
                    verticalLineToRelative(1f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    verticalLineToRelative(1.93f)
                    close()
                    moveTo(17.9f, 17.39f)
                    curveToRelative(-0.26f, -0.81f, -1.0f, -1.39f, -1.9f, -1.39f)
                    horizontalLineToRelative(-1.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    lineTo(8.0f, 12.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    lineTo(11.0f, 7.0f)
                    horizontalLineToRelative(2f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    verticalLineToRelative(-0.41f)
                    curveToRelative(2.93f, 1.19f, 5.0f, 4.06f, 5.0f, 7.41f)
                    curveToRelative(0f, 2.08f, -0.8f, 3.97f, -2.1f, 5.39f)
                    close()
                }
            }
            _public = built
            return built
        }

    private var _save: ImageVector? = null
    val Save: ImageVector
        get() {
            _save?.let { return it }
            val built = materialIcon(name = "Rounded.Save") {
                materialPath {
                    moveTo(17.59f, 3.59f)
                    curveToRelative(-0.38f, -0.38f, -0.89f, -0.59f, -1.42f, -0.59f)
                    lineTo(5.0f, 3.0f)
                    curveToRelative(-1.11f, 0f, -2.0f, 0.9f, -2.0f, 2f)
                    verticalLineToRelative(14.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(21.0f, 7.83f)
                    curveToRelative(0f, -0.53f, -0.21f, -1.04f, -0.59f, -1.41f)
                    lineToRelative(-2.82f, -2.83f)
                    close()
                    moveTo(12.0f, 19.0f)
                    curveToRelative(-1.66f, 0f, -3.0f, -1.34f, -3.0f, -3.0f)
                    reflectiveCurveToRelative(1.34f, -3.0f, 3.0f, -3.0f)
                    reflectiveCurveToRelative(3.0f, 1.34f, 3.0f, 3.0f)
                    reflectiveCurveToRelative(-1.34f, 3.0f, -3.0f, 3.0f)
                    close()
                    moveTo(13.0f, 9.0f)
                    lineTo(7.0f, 9.0f)
                    curveToRelative(-1.1f, 0f, -2.0f, -0.9f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(0.9f, -2.0f, 2f, -2.0f)
                    horizontalLineToRelative(6.0f)
                    curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
                    reflectiveCurveToRelative(-0.9f, 2f, -2.0f, 2f)
                    close()
                }
            }
            _save = built
            return built
        }

    private var _shield: ImageVector? = null
    val Shield: ImageVector
        get() {
            _shield?.let { return it }
            val built = materialIcon(name = "Rounded.Shield") {
                materialPath {
                    moveTo(11.3f, 2.26f)
                    lineToRelative(-6.0f, 2.25f)
                    curveTo(4.52f, 4.81f, 4.0f, 5.55f, 4.0f, 6.39f)
                    verticalLineToRelative(4.7f)
                    curveToRelative(0f, 4.83f, 3.13f, 9.37f, 7.43f, 10.75f)
                    curveToRelative(0.37f, 0.12f, 0.77f, 0.12f, 1.14f, 0f)
                    curveToRelative(4.3f, -1.38f, 7.43f, -5.91f, 7.43f, -10.75f)
                    verticalLineToRelative(-4.7f)
                    curveToRelative(0f, -0.83f, -0.52f, -1.58f, -1.3f, -1.87f)
                    lineToRelative(-6.0f, -2.25f)
                    curveTo(12.25f, 2.09f, 11.75f, 2.09f, 11.3f, 2.26f)
                    close()
                }
            }
            _shield = built
            return built
        }

    private var _sportsEsports: ImageVector? = null
    val SportsEsports: ImageVector
        get() {
            _sportsEsports?.let { return it }
            val built = materialIcon(name = "Rounded.SportsEsports") {
                materialPath {
                    moveTo(21.58f, 16.09f)
                    lineToRelative(-1.09f, -7.66f)
                    curveTo(20.21f, 6.46f, 18.52f, 5.0f, 16.53f, 5.0f)
                    horizontalLineTo(7.47f)
                    curveTo(5.48f, 5.0f, 3.79f, 6.46f, 3.51f, 8.43f)
                    lineToRelative(-1.09f, 7.66f)
                    curveTo(2.2f, 17.63f, 3.39f, 19.0f, 4.94f, 19.0f)
                    horizontalLineToRelative(0f)
                    curveToRelative(0.68f, 0f, 1.32f, -0.27f, 1.8f, -0.75f)
                    lineTo(9.0f, 16.0f)
                    horizontalLineToRelative(6.0f)
                    lineToRelative(2.25f, 2.25f)
                    curveToRelative(0.48f, 0.48f, 1.13f, 0.75f, 1.8f, 0.75f)
                    horizontalLineToRelative(0f)
                    curveTo(20.61f, 19.0f, 21.8f, 17.63f, 21.58f, 16.09f)
                    close()
                    moveTo(11.0f, 11.0f)
                    horizontalLineTo(9.0f)
                    verticalLineToRelative(2f)
                    horizontalLineTo(8.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(6.0f)
                    verticalLineToRelative(-1.0f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(8.0f)
                    horizontalLineToRelative(1f)
                    verticalLineToRelative(2f)
                    horizontalLineToRelative(2f)
                    verticalLineTo(11.0f)
                    close()
                    moveTo(15.0f, 10.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
                    reflectiveCurveToRelative(1f, 0.45f, 1f, 1f)
                    curveTo(16.0f, 9.55f, 15.55f, 10.0f, 15.0f, 10.0f)
                    close()
                    moveTo(17.0f, 13.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
                    reflectiveCurveToRelative(1f, 0.45f, 1f, 1f)
                    curveTo(18.0f, 12.55f, 17.55f, 13.0f, 17.0f, 13.0f)
                    close()
                }
            }
            _sportsEsports = built
            return built
        }

    private var _straighten: ImageVector? = null
    val Straighten: ImageVector
        get() {
            _straighten?.let { return it }
            val built = materialIcon(name = "Rounded.Straighten") {
                materialPath {
                    moveTo(21.0f, 6.0f)
                    lineTo(3.0f, 6.0f)
                    curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
                    verticalLineToRelative(8.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(18.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(23.0f, 8.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(20.0f, 16.0f)
                    lineTo(4.0f, 16.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    lineTo(3.0f, 9.0f)
                    curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
                    horizontalLineToRelative(1f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    lineTo(7.0f, 8.0f)
                    horizontalLineToRelative(2f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    lineTo(11.0f, 8.0f)
                    horizontalLineToRelative(2f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    lineTo(15.0f, 8.0f)
                    horizontalLineToRelative(2f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    lineTo(19.0f, 8.0f)
                    horizontalLineToRelative(1f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    verticalLineToRelative(6.0f)
                    curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
                    close()
                }
            }
            _straighten = built
            return built
        }

    private var _tune: ImageVector? = null
    val Tune: ImageVector
        get() {
            _tune?.let { return it }
            val built = materialIcon(name = "Rounded.Tune") {
                materialPath {
                    moveTo(3.0f, 18.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(5.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(4.0f, 17.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    close()
                    moveTo(3.0f, 6.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(9.0f)
                    lineTo(13.0f, 5.0f)
                    lineTo(4.0f, 5.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    close()
                    moveTo(13.0f, 20.0f)
                    verticalLineToRelative(-1.0f)
                    horizontalLineToRelative(7.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-7.0f)
                    verticalLineToRelative(-1.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(4.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    close()
                    moveTo(7.0f, 10.0f)
                    verticalLineToRelative(1f)
                    lineTo(4.0f, 11.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(1f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-4.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    close()
                    moveTo(21.0f, 12.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-9.0f)
                    verticalLineToRelative(2f)
                    horizontalLineToRelative(9.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    close()
                    moveTo(16.0f, 9.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    lineTo(17.0f, 7.0f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-3.0f)
                    lineTo(17.0f, 4.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(4.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    close()
                }
            }
            _tune = built
            return built
        }

    private var _uploadFile: ImageVector? = null
    val UploadFile: ImageVector
        get() {
            _uploadFile?.let { return it }
            val built = materialIcon(name = "Rounded.UploadFile") {
                materialPath {
                    moveTo(19.41f, 7.41f)
                    lineToRelative(-4.83f, -4.83f)
                    curveTo(14.21f, 2.21f, 13.7f, 2f, 13.17f, 2f)
                    horizontalLineTo(6.0f)
                    curveTo(4.9f, 2f, 4.01f, 2.9f, 4.01f, 4.0f)
                    lineTo(4.0f, 20.0f)
                    curveToRelative(0f, 1.1f, 0.89f, 2f, 1.99f, 2f)
                    horizontalLineTo(18.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    verticalLineTo(8.83f)
                    curveTo(20.0f, 8.3f, 19.79f, 7.79f, 19.41f, 7.41f)
                    close()
                    moveTo(14.8f, 15.0f)
                    horizontalLineTo(13.0f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
                    reflectiveCurveToRelative(-1.0f, -0.45f, -1.0f, -1.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineTo(9.21f)
                    curveToRelative(-0.45f, 0f, -0.67f, -0.54f, -0.35f, -0.85f)
                    lineToRelative(2.8f, -2.79f)
                    curveToRelative(0.2f, -0.19f, 0.51f, -0.19f, 0.71f, 0f)
                    lineToRelative(2.79f, 2.79f)
                    curveTo(15.46f, 14.46f, 15.24f, 15.0f, 14.8f, 15.0f)
                    close()
                    moveTo(14.0f, 9.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    verticalLineTo(3.5f)
                    lineTo(18.5f, 9.0f)
                    horizontalLineTo(14.0f)
                    close()
                }
            }
            _uploadFile = built
            return built
        }

    private var _viewInAr: ImageVector? = null
    val ViewInAr: ImageVector
        get() {
            _viewInAr?.let { return it }
            val built = materialIcon(name = "Rounded.ViewInAr") {
                materialPath {
                    moveTo(2f, 6.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineTo(4.0f)
                    curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
                    horizontalLineToRelative(1f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveTo(5.55f, 1f, 5.0f, 1f)
                    horizontalLineTo(4.0f)
                    curveTo(2.34f, 1f, 1f, 2.34f, 1f, 4.0f)
                    verticalLineToRelative(1f)
                    curveTo(1f, 5.55f, 1.45f, 6.0f, 2f, 6.0f)
                    close()
                }
                materialPath {
                    moveTo(5.0f, 21.0f)
                    horizontalLineTo(4.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    verticalLineToRelative(-1.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(1f)
                    curveToRelative(0f, 1.66f, 1.34f, 3.0f, 3.0f, 3.0f)
                    horizontalLineToRelative(1f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveTo(5.55f, 21.0f, 5.0f, 21.0f)
                    close()
                }
                materialPath {
                    moveTo(20.0f, 1f)
                    horizontalLineToRelative(-1.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(1f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    verticalLineToRelative(1f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineTo(4.0f)
                    curveTo(23.0f, 2.34f, 21.66f, 1f, 20.0f, 1f)
                    close()
                }
                materialPath {
                    moveTo(22.0f, 18.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(1f)
                    curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
                    horizontalLineToRelative(-1.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(1f)
                    curveToRelative(1.66f, 0f, 3.0f, -1.34f, 3.0f, -3.0f)
                    verticalLineToRelative(-1.0f)
                    curveTo(23.0f, 18.45f, 22.55f, 18.0f, 22.0f, 18.0f)
                    close()
                }
                materialPath {
                    moveTo(19.0f, 14.87f)
                    verticalLineTo(9.13f)
                    curveToRelative(0f, -0.72f, -0.38f, -1.38f, -1.0f, -1.73f)
                    lineToRelative(-5.0f, -2.88f)
                    curveToRelative(-0.31f, -0.18f, -0.65f, -0.27f, -1.0f, -0.27f)
                    reflectiveCurveToRelative(-0.69f, 0.09f, -1.0f, 0.27f)
                    lineTo(6.0f, 7.39f)
                    curveTo(5.38f, 7.75f, 5.0f, 8.41f, 5.0f, 9.13f)
                    verticalLineToRelative(5.74f)
                    curveToRelative(0f, 0.72f, 0.38f, 1.38f, 1f, 1.73f)
                    lineToRelative(5.0f, 2.88f)
                    curveToRelative(0.31f, 0.18f, 0.65f, 0.27f, 1f, 0.27f)
                    reflectiveCurveToRelative(0.69f, -0.09f, 1f, -0.27f)
                    lineToRelative(5.0f, -2.88f)
                    curveTo(18.62f, 16.25f, 19.0f, 15.59f, 19.0f, 14.87f)
                    close()
                    moveTo(11.0f, 17.17f)
                    lineToRelative(-4.0f, -2.3f)
                    verticalLineToRelative(-4.63f)
                    lineToRelative(4.0f, 2.33f)
                    verticalLineTo(17.17f)
                    close()
                    moveTo(12.0f, 10.84f)
                    lineTo(8.04f, 8.53f)
                    lineTo(12.0f, 6.25f)
                    lineToRelative(3.96f, 2.28f)
                    lineTo(12.0f, 10.84f)
                    close()
                    moveTo(17.0f, 14.87f)
                    lineToRelative(-4.0f, 2.3f)
                    verticalLineToRelative(-4.6f)
                    lineToRelative(4.0f, -2.33f)
                    verticalLineTo(14.87f)
                    close()
                }
            }
            _viewInAr = built
            return built
        }

    private var _waterDrop: ImageVector? = null
    val WaterDrop: ImageVector
        get() {
            _waterDrop?.let { return it }
            val built = materialIcon(name = "Rounded.WaterDrop") {
                materialPath {
                    moveTo(12.0f, 2.0f)
                    curveTo(12.0f, 2.0f, 5.0f, 9.15f, 5.0f, 14.2f)
                    curveTo(5.0f, 18.08f, 8.13f, 21.2f, 12.0f, 21.2f)
                    curveTo(15.87f, 21.2f, 19.0f, 18.08f, 19.0f, 14.2f)
                    curveTo(19.0f, 9.15f, 12.0f, 2.0f, 12.0f, 2.0f)
                    close()
                    moveTo(10.75f, 17.6f)
                    curveTo(9.1f, 17.6f, 7.8f, 16.3f, 7.8f, 14.65f)
                    curveTo(7.8f, 14.24f, 8.14f, 13.9f, 8.55f, 13.9f)
                    curveTo(8.96f, 13.9f, 9.3f, 14.24f, 9.3f, 14.65f)
                    curveTo(9.3f, 15.48f, 9.97f, 16.1f, 10.75f, 16.1f)
                    curveTo(11.16f, 16.1f, 11.5f, 16.44f, 11.5f, 16.85f)
                    curveTo(11.5f, 17.26f, 11.16f, 17.6f, 10.75f, 17.6f)
                    close()
                }
            }
            _waterDrop = built
            return built
        }

    private var _terrain: ImageVector? = null
    val Terrain: ImageVector
        get() {
            _terrain?.let { return it }
            val built = materialIcon(name = "Rounded.Terrain") {
                materialPath {
                    moveTo(14.0f, 6.0f)
                    lineToRelative(-3.75f, 5.0f)
                    lineToRelative(2.85f, 3.8f)
                    lineToRelative(-1.6f, 1.2f)
                    curveTo(9.81f, 13.75f, 7.0f, 10.0f, 7.0f, 10.0f)
                    lineToRelative(-4.5f, 6.0f)
                    curveTo(2.05f, 16.6f, 2.48f, 17.5f, 3.25f, 17.5f)
                    horizontalLineToRelative(17.5f)
                    curveToRelative(0.77f, 0f, 1.2f, -0.9f, 0.75f, -1.5f)
                    lineTo(14.0f, 6.0f)
                    close()
                }
            }
            _terrain = built
            return built
        }

}
