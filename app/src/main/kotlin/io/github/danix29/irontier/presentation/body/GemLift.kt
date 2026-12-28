package io.github.danix29.irontier.presentation.body

/** How a touched muscle rises over the others. Plain Kotlin, shared with the web app. */
internal object GemLift {
    /** How much it grows when fully lifted. */
    const val GROWTH = 0.16f

    /** How much the others fade meanwhile. */
    const val DIM = 0.65f
    private const val MARGIN = 1f

    /**
     * The point one half grows from, on the left side of a figure [width] wide; the other half mirrors it. It is the
     * center of the half unless that would push it over the other one or out of the figure.
     */
    fun pivot(paths: List<String>, width: Float): Point {
        val points = paths.flatMap(::contours).flatten().map { Point(minOf(it.x, width - it.x), it.y) }
        val outer = points.minOf { it.x }
        val inner = points.maxOf { it.x }
        val fromInner = inner - (width / 2 - inner) / GROWTH
        val fromOuter = outer + (outer - MARGIN) / GROWTH
        val center = (outer + inner) / 2
        val x = if (fromOuter < fromInner) center else center.coerceIn(fromInner, fromOuter)
        return Point(x, (points.minOf { it.y } + points.maxOf { it.y }) / 2)
    }
}
