class Day04 : Day(4, 2026, "Perilous Pier") {

    val barcodes = input.lines

    override fun part1() = barcodes.sumOf { code -> code.minimumPatternLength() }

    override fun part2() = barcodes.joinToString("").minimumPatternLength()

    /** The shortest pattern length that fits: put slices of that length underneath each other,
     *  and no column may contain more than one color besides `?`.
     *
     *    rro???g?g?????r?
     *    ??????g???yy?v?o
     *    ???vb?g???y??v?o
     *    r????r?o????????
     *    r??v?r
     */
    fun String.minimumPatternLength() =
        (1..length).first { patternLength ->
            (0..<patternLength).all { column -> columnFits(column, patternLength) }
        }

    private fun String.columnFits(column: Int, patternLength: Int) =
        (column..<length step patternLength).asSequence()
            .map { this[it] }
            .filter { it != '?' }
            .distinct()
            .take(2)
            .count() <= 1

}

fun main() {
    solve<Day04> {
        """
            rgbrgbrgbr
            ?rv
            o??v???y
            ??bg?v??
            ??b?????
            ???
        """.trimIndent() part1 16

        """
            rro??
            ?g
            ?g???
            ??r?????
            ??g?
            ??
            yy?v?o
            ???v
            b?g??
            ?y??v?or
            ????r?o
            ??
            ?????
            ?r??v?r
        """.trimIndent() part2 16
    }
}
