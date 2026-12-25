package com.admiral456.purecast.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoCollageLayoutPlannerTest {
    @Test
    fun autoLayoutChoosesLayoutForPhotoCount() {
        for (count in 2..6) {
            assertEquals(count, PhotoCollageLayoutPlanner.plan(PhotoCollageLayout.AUTO, count).size)
        }
    }

    @Test
    fun everySupportedLayoutReturnsValidNormalizedCells() {
        PhotoCollageLayout.values().forEach { layout ->
            for (count in layout.minPhotos..layout.maxPhotos) {
                val cells = PhotoCollageLayoutPlanner.plan(layout, count)
                assertEquals(count, cells.size)
                cells.forEach { cell ->
                    assertTrue(cell.left >= 0f && cell.top >= 0f)
                    assertTrue(cell.right <= 1f && cell.bottom <= 1f)
                    assertTrue(cell.left < cell.right && cell.top < cell.bottom)
                }
            }
        }
    }

    @Test
    fun everySupportedLayoutFillsTheCanvasWithoutEmptyBands() {
        PhotoCollageLayout.values().forEach { layout ->
            for (count in layout.minPhotos..layout.maxPhotos) {
                val area = PhotoCollageLayoutPlanner.plan(layout, count).sumOf { cell ->
                    (cell.right - cell.left).toDouble() * (cell.bottom - cell.top).toDouble()
                }
                assertEquals(1.0, area, 0.0001)
            }
        }
    }

    @Test
    fun presetCellsDoNotOverlap() {
        PhotoCollageLayout.values()
            .filter { it != PhotoCollageLayout.AUTO }
            .forEach { layout ->
                val cells = PhotoCollageLayoutPlanner.plan(layout, layout.maxPhotos)
                for (leftIndex in cells.indices) {
                    for (rightIndex in leftIndex + 1 until cells.size) {
                        val left = cells[leftIndex]
                        val right = cells[rightIndex]
                        val overlapWidth = minOf(left.right, right.right) - maxOf(left.left, right.left)
                        val overlapHeight = minOf(left.bottom, right.bottom) - maxOf(left.top, right.top)
                        assertTrue(overlapWidth <= 0f || overlapHeight <= 0f)
                    }
                }
            }
    }

    @Test
    fun samplingPreservesDetailNeededForCenterCrop() {
        assertEquals(1, PhotoCollageRenderer.sampleSize(4_000, 1_000, 1_000, 1_000))
        assertEquals(2, PhotoCollageRenderer.sampleSize(4_000, 3_000, 1_000, 1_000))
        assertEquals(2, PhotoCollageRenderer.sampleSize(2_000, 5_000, 1_000, 1_000))
        assertEquals(1, PhotoCollageRenderer.sampleSize(800, 600, 1_000, 1_000))
    }

    @Test(expected = IllegalArgumentException::class)
    fun layoutRejectsTooFewPhotos() {
        PhotoCollageLayoutPlanner.plan(PhotoCollageLayout.TWO_SIDE, 1)
    }
}
