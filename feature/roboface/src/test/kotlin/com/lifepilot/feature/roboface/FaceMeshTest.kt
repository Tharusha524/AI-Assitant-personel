package com.lifepilot.feature.roboface

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceMeshTest {
    private val mesh = FaceMesh()
    private val points = FloatArray(mesh.rows * mesh.cols * 2)

    private fun place(eyes: Float = 1f, mouth: Float = 0f, smile: Float = 0f, turn: Float = 0f) =
        mesh.place(points, eyes, mouth, smile, turn, 0f, 0f, 0f, 1f)

    private fun x(r: Int, c: Int) = points[2 * (r * mesh.cols + c)]
    private fun y(r: Int, c: Int) = points[2 * (r * mesh.cols + c) + 1]
    private val middle = FaceMesh.COLS / 2

    /** The column nearest to [u] on [row]. */
    private fun columnAt(row: Int, u: Float) = (0 until mesh.cols).minBy { kotlin.math.abs(x(row, it) - u) }

    @Test
    fun theNetNeverFoldsOver() {
        for (eyes in listOf(0f, 1f)) for (mouth in listOf(0f, 1f)) for (smile in listOf(-1f, 0f, 1f)) {
            place(eyes, mouth, smile)
            for (r in 0 until mesh.rows - 1) for (c in 0 until mesh.cols) {
                assertTrue("rows $r, col $c, eyes $eyes, mouth $mouth, smile $smile", y(r + 1, c) >= y(r, c) - 0.002f)
            }
            for (r in 1 until mesh.rows - 1) for (c in 0 until mesh.cols - 1) {
                assertTrue("row $r, cols $c", x(r, c + 1) > x(r, c))
            }
        }
    }

    @Test
    fun theNetReachesTheTopTheChinAndTheSides() {
        place()
        assertEquals(FaceShape.TOP, y(0, middle), 0.01f)
        assertEquals(FaceShape.BOTTOM, y(mesh.rows - 1, middle), 0.01f)
        assertTrue((0 until mesh.rows).maxOf { x(it, mesh.cols - 1) } > 0.97f)
    }

    @Test
    fun theEyelidsOpenAndClose() {
        place()
        val c = columnAt(mesh.eyeRow, FaceShape.EYE_X)
        assertTrue(y(mesh.eyeRow + 1, c) - y(mesh.eyeRow, c) > 0.1f)
        place(eyes = 0f)
        assertEquals(y(mesh.eyeRow + 1, c), y(mesh.eyeRow, c), 0.002f)
    }

    @Test
    fun theMouthOpensOnlyWhenTalkingAndTheChinDrops() {
        place()
        val chin = y(mesh.rows - 1, middle)
        assertEquals(y(mesh.mouthRow, middle), y(mesh.mouthRow + 1, middle), 0.002f)
        place(mouth = 1f)
        assertTrue(y(mesh.mouthRow + 1, middle) - y(mesh.mouthRow, middle) > 0.1f)
        assertTrue(y(mesh.rows - 1, middle) > chin + 0.05f)
    }

    @Test
    fun aSmileLiftsTheCornersOfTheMouth() {
        place()
        val c = columnAt(mesh.mouthRow, FaceShape.MOUTH_W)
        val calm = y(mesh.mouthRow, c)
        place(smile = 1f)
        assertTrue(y(mesh.mouthRow, c) < calm - 0.02f)
    }

    @Test
    fun turningTheHeadMovesTheNoseMoreThanTheSides() {
        place()
        val nose = (0 until mesh.rows).minBy { kotlin.math.abs(y(it, middle) - 0.5f) }
        val before = x(nose, middle)
        val side = x(nose, mesh.cols - 1)
        place(turn = 0.08f)
        assertTrue(x(nose, middle) - before > 0.05f)
        assertTrue(kotlin.math.abs(x(nose, mesh.cols - 1) - side) < 0.02f)
    }
}
