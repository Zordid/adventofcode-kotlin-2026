import utils.productOf

class Day01 : Day(1, 2026, "Dusty Shed") {

    val idsWithCount = input.integers
        .groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }

    override fun part1() = idsWithCount.take(3).productOf { it.key }

    override fun part2() = idsWithCount.takeLast(3).productOf { it.key }

}

fun main() {
    solve<Day01> {
        """
            57
            57
            55
            57
            76
            78
            57
            45
            43
            78
            43
            76
            43
            78
            57
            45
            57
            76
            43
            43
            76
        """.trimIndent() part1 186276 part2 193050
    }
}
