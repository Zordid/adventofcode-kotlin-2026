class Day05 : Day(5, 2026, "Rhythmic Factory") {

    val buttons = input.lines.first().split(" ").map { it.trim('[', ']') }

    override fun part1() = allNumbersMaxPresses(presses = 3).sum()

    override fun part2() = allNumbersMaxDisplay(maxDisplay = 9999).sum()

    fun allNumbersMaxPresses(
        presses: Int,
        display: Int = 0,
        seen: MutableSet<Int> = mutableSetOf(0),
    ): Set<Int> {
        if (presses == 0) return seen
        for (button in buttons) {
            val newDisplay = press(display, button)
            seen += newDisplay
            allNumbersMaxPresses(presses - 1, newDisplay, seen)
        }
        return seen
    }

    fun allNumbersMaxDisplay(maxDisplay: Int): Set<Int> {
        val seen = mutableSetOf(0)
        val explore = DeepRecursiveFunction { display ->
            for (button in buttons) {
                val newDisplay = press(display, button)
                if (newDisplay <= maxDisplay && seen.add(newDisplay))
                    callRecursive(newDisplay)
            }
        }
        explore(0)
        return seen
    }

    fun press(display: Int, button: String): Int = when (button) {
        "bksp" -> display.toString().dropLast(1).ifEmpty { "0" }.toInt()
        "oct" -> display.toString(8).toInt()
        else if button.startsWith('*') -> display * button.drop(1).toInt()
        else if button.startsWith('/') -> display / button.drop(1).toInt()
        else if "->" in button -> display.toString().replace(button[0], button[3]).toInt()

        else -> (display.toString() + button).toInt()
    }

}

fun main() {
    solve<Day05> {
        """[9] [*9] [/2] [1->9] [oct] [bksp]""".trimIndent() part1 4268 part2 35332647
    }
}
