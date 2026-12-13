package com.bxc.voidline

import android.graphics.Bitmap
import com.bxc.voidline.data.lens.CompositeRecipes
import com.bxc.voidline.feature.camera.CompositeProcessor
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CompositeProcessorTest {
    @Test fun everyRecipeRendersAndScopeCrops() {
        val src = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        CompositeRecipes.ids.forEach { id ->
            val r = CompositeRecipes.forLens(id)!!.local
            val out = CompositeProcessor.apply(src, r)
            assertEquals(id, 800, out.width)
            assertEquals(id, if (r.cinemaScope) (800 / 2.39f).toInt() else 600, out.height)
        }
    }
}
