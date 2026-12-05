class Day05 : Day(5, 2026, "Rhythmic Factory") {

    val buttons = input.lines.first().split(" ").map { it.trim('[', ']') }

    override fun part1(): Any {
        return allNumbers(buttons, 3).sum()
    }

    override fun part2(): Any {
        return allNumbersMax(buttons).sum()
    }

    fun allNumbersMax(b: List<String>, maxDisplay: Int = 9999): Set<Int> {
        val seen = mutableSetOf(0)
        val explore = DeepRecursiveFunction<Int, Unit> { display ->
            for (button in b) {
                val newDisplay = when (button) {
                    "bksp" -> display.toString().dropLast(1).ifEmpty { "0" }.toInt()
                    "oct" -> display.toString(8).toInt()
                    else if button.startsWith('*') -> display * button.drop(1).toInt()
                    else if button.startsWith('/') -> display / button.drop(1).toInt()
                    else if "->" in button -> {
                        require(button.length == 4)
                        display.toString().replace(button[0], button[3]).toInt()
                    }

                    else -> (display.toString() + button).toInt()
                }
                if (newDisplay <= maxDisplay && seen.add(newDisplay))
                    callRecursive(newDisplay)
            }
        }
        explore(0)
        return seen
    }

    fun allNumbers(
        b: List<String>,
        presses: Int,
        display: Int = 0,
        seen: MutableSet<Int> = mutableSetOf(0),
    ): MutableSet<Int> {
        if (presses == 0) return seen
        for (button in b) {
            val newDisplay = when (button) {
                "bksp" -> display.toString().dropLast(1).ifEmpty { "0" }.toInt()
                "oct" -> display.toString(8).toInt()
                else if button.startsWith('*') -> display * button.drop(1).toInt()
                else if button.startsWith('/') -> display / button.drop(1).toInt()
                else if "->" in button -> {
                    require(button.length == 4)
                    display.toString().replace(button[0], button[3]).toInt()
                }

                else -> (display.toString() + button).toInt()
            }
            seen += newDisplay
            allNumbers(b, presses - 1, newDisplay, seen)
        }
        return seen
    }

}

fun main() {
    solve<Day05> {
        """[9] [*9] [/2] [1->9] [oct] [bksp]""".trimIndent() part1 4268 part2 35332647
    }
}
