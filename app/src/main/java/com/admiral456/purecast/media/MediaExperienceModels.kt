package com.admiral456.purecast.media

enum class AmbientDisplayStyle(val title: String, val serverKey: String) {
    MINIMAL("Minimalistický", "minimal"),
    ELEGANT("Elegantní", "elegant"),
    GALLERY("Galerie", "gallery"),
    CINEMATIC("Filmový", "cinematic")
}

enum class PhotoCollageLayout(
    val title: String,
    val minPhotos: Int,
    val maxPhotos: Int
) {
    TWO_SIDE("Dvě fotografie vedle sebe", 2, 2),
    THREE_ASYMMETRIC("Tři fotografie – asymetricky", 3, 3),
    GRID_2X2("Mřížka 2 × 2", 2, 4),
    GRID_3X2("Mřížka 3 × 2", 2, 6),
    FEATURED("Jedna hlavní a tři menší", 4, 4),
    AUTO("Automatické rozložení", 2, 6)
}

data class PhotoCollageCell(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

object PhotoCollageLayoutPlanner {
    fun plan(layout: PhotoCollageLayout, photoCount: Int): List<PhotoCollageCell> {
        require(photoCount in layout.minPhotos..layout.maxPhotos) {
            "Rozložení ${layout.title} podporuje ${layout.minPhotos} až ${layout.maxPhotos} fotografií."
        }
        val effectiveLayout = if (layout == PhotoCollageLayout.AUTO) {
            when {
                photoCount == 2 -> PhotoCollageLayout.TWO_SIDE
                photoCount == 3 -> PhotoCollageLayout.THREE_ASYMMETRIC
                photoCount == 4 -> PhotoCollageLayout.GRID_2X2
                else -> PhotoCollageLayout.GRID_3X2
            }
        } else {
            layout
        }
        val cells = when (effectiveLayout) {
            PhotoCollageLayout.TWO_SIDE -> listOf(
                PhotoCollageCell(0f, 0f, 0.5f, 1f),
                PhotoCollageCell(0.5f, 0f, 1f, 1f)
            )
            PhotoCollageLayout.THREE_ASYMMETRIC -> listOf(
                PhotoCollageCell(0f, 0f, 0.62f, 1f),
                PhotoCollageCell(0.62f, 0f, 1f, 0.5f),
                PhotoCollageCell(0.62f, 0.5f, 1f, 1f)
            )
            PhotoCollageLayout.GRID_2X2 -> when (photoCount) {
                2 -> listOf(
                    PhotoCollageCell(0f, 0f, 0.5f, 1f),
                    PhotoCollageCell(0.5f, 0f, 1f, 1f)
                )
                3 -> listOf(
                    PhotoCollageCell(0f, 0f, 0.5f, 1f),
                    PhotoCollageCell(0.5f, 0f, 1f, 0.5f),
                    PhotoCollageCell(0.5f, 0.5f, 1f, 1f)
                )
                else -> listOf(
                    PhotoCollageCell(0f, 0f, 0.5f, 0.5f),
                    PhotoCollageCell(0.5f, 0f, 1f, 0.5f),
                    PhotoCollageCell(0f, 0.5f, 0.5f, 1f),
                    PhotoCollageCell(0.5f, 0.5f, 1f, 1f)
                )
            }
            PhotoCollageLayout.GRID_3X2 -> when (photoCount) {
                2 -> listOf(
                    PhotoCollageCell(0f, 0f, 0.5f, 1f),
                    PhotoCollageCell(0.5f, 0f, 1f, 1f)
                )
                3 -> listOf(
                    PhotoCollageCell(0f, 0f, 1f / 3f, 1f),
                    PhotoCollageCell(1f / 3f, 0f, 2f / 3f, 1f),
                    PhotoCollageCell(2f / 3f, 0f, 1f, 1f)
                )
                4 -> listOf(
                    PhotoCollageCell(0f, 0f, 0.5f, 0.5f),
                    PhotoCollageCell(0.5f, 0f, 1f, 0.5f),
                    PhotoCollageCell(0f, 0.5f, 0.5f, 1f),
                    PhotoCollageCell(0.5f, 0.5f, 1f, 1f)
                )
                5 -> listOf(
                    PhotoCollageCell(0f, 0f, 1f / 3f, 0.5f),
                    PhotoCollageCell(1f / 3f, 0f, 2f / 3f, 0.5f),
                    PhotoCollageCell(2f / 3f, 0f, 1f, 0.5f),
                    PhotoCollageCell(0f, 0.5f, 0.5f, 1f),
                    PhotoCollageCell(0.5f, 0.5f, 1f, 1f)
                )
                else -> listOf(
                    PhotoCollageCell(0f, 0f, 1f / 3f, 0.5f),
                    PhotoCollageCell(1f / 3f, 0f, 2f / 3f, 0.5f),
                    PhotoCollageCell(2f / 3f, 0f, 1f, 0.5f),
                    PhotoCollageCell(0f, 0.5f, 1f / 3f, 1f),
                    PhotoCollageCell(1f / 3f, 0.5f, 2f / 3f, 1f),
                    PhotoCollageCell(2f / 3f, 0.5f, 1f, 1f)
                )
            }
            PhotoCollageLayout.FEATURED -> listOf(
                PhotoCollageCell(0f, 0f, 0.64f, 1f),
                PhotoCollageCell(0.64f, 0f, 1f, 1f / 3f),
                PhotoCollageCell(0.64f, 1f / 3f, 1f, 2f / 3f),
                PhotoCollageCell(0.64f, 2f / 3f, 1f, 1f)
            )
            PhotoCollageLayout.AUTO -> error("Automatické rozložení musí být převedeno na konkrétní rozložení.")
        }
        return cells.take(photoCount)
    }
}
