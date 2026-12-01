import utils.productOf

class Day01 : Day(1, 2026, "Dusty Shed") {

    val ids = input.integers

    override fun part1(): Long {
        val idsWithCount = ids.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
        return idsWithCount.take(3).productOf { it.key }
    }

    override fun part2(): Long {
        val sorted = ids.groupingBy { it }.eachCount().entries.sortedBy { it.value }
        return sorted.take(3).productOf { it.key }
    }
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
