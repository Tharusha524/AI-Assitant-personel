package com.lifepilot.feature.roboface

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FaceShapeTest {

    @Test
    fun theHeadIsWidestAboveTheEyesAndClosesAtTheTopAndChin() {
        assertEquals(0f, FaceShape.halfWidth(FaceShape.TOP), 0.05f)
        assertEquals(0f, FaceShape.halfWidth(FaceShape.BOTTOM), 0.05f)
        assertEquals(1f, FaceShape.halfWidth(-0.36f), 0.01f)
        assertTrue("the jaw is narrower than the cheeks", FaceShape.halfWidth(1.2f) < FaceShape.halfWidth(0.4f) - 0.1f)
    }

    @Test
    fun theFaceHasLightAndShadowWhereAFaceDoes() {
        val shade = FaceShape::shade
        assertTrue("forehead lighter than the side of the head", shade(0f, -0.5f) > shade(0.95f, -0.3f) + 0.3f)
        assertTrue("nose tip lighter than under the nose", shade(0f, 0.45f) > shade(0f, 0.6f) + 0.3f)
        assertTrue("nose bridge lighter than its side", shade(0f, 0.3f) > shade(0.13f, 0.3f) + 0.15f)
        assertTrue("brow darker than the forehead", shade(0.42f, -0.285f) < shade(0.42f, -0.5f) - 0.2f)
        assertTrue("the face is symmetric", abs(shade(0.3f, 0.4f) - shade(-0.3f, 0.4f)) < 0.001f)
    }

    @Test
    fun theUpperLidMeetsTheLowerLidWhenClosed() {
        val u = FaceShape.EYE_X
        assertTrue(FaceShape.eyeTop(u, 1, 1f) < FaceShape.eyeBottom(u, 1) - 0.1f)
        assertEquals(FaceShape.eyeBottom(u, 1), FaceShape.eyeTop(u, 1, 0f), 0.001f)
    }
}
