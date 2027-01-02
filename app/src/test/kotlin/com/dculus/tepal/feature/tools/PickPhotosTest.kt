package com.dculus.tepal.feature.tools

import androidx.lifecycle.SavedStateHandle
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.selection.FakeMedia
import org.junit.Assert.assertArrayEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PickPhotosTest {
    private val model = PickPhotosViewModel(FakeMedia((1L..4L).map { item(it) }), SavedStateHandle())

    @Test
    fun `photos keep the order they were chosen in, and never more than allowed`() {
        listOf(3L, 1L, 2L).forEach { model.toggle(it, most = 2) }
        assertArrayEquals(longArrayOf(3, 1), model.chosen.value)

        model.toggle(3, most = 2)
        model.toggle(2, most = 2)
        assertArrayEquals(longArrayOf(1, 2), model.chosen.value)
    }
}
