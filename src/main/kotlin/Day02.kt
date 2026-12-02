class Day02 : Day(2, 2026, "Fulminating Farmland") {

    val program = input.lines[0]

    val waypoints = "roygbv"
    val track = waypoints + waypoints

    private data class SearchResult(val distance: Int, val nextPos: Int)

    private fun distanceTo(color: Char, pos: Int) =
        track.indexOf(color, pos + 1)
            .let { SearchResult(it - pos, it % waypoints.length) }

    override fun part1(): Int {
        var pos = 0
        var total = 0
        for (i in program) {
            val (distance, nextPos) = distanceTo(i, pos)
            total += distance
            pos = nextPos
        }
        return total
    }

    override fun part2(): Int {
        val remaining = program.groupingBy { it }.eachCount().toMutableMap()
        var total = 0
        var pos = 0
        while (remaining.isNotEmpty()) {
            val on = track[pos]
            val avail = remaining[on] ?: 0

            // same color still available -> distance is always the full 6, no search needed
            val pick =
                if (avail > 0) on
                else remaining.keys.maxBy { distanceTo(it, pos).distance }

            val (distance, nextPos) = distanceTo(pick, pos)
            total += distance
            pos = nextPos
            remaining[pick] = (remaining[pick] ?: 0) - 1
            if (remaining[pick] == 0) remaining.remove(pick)
        }
        return total
    }

}

fun main() {
    solve<Day02> {
        "roygbv" part1 11
        "vbgyor" part1 30
        "vvvvvv" part1 35

        "rybryb" part2 32
        "vrvbvg" part2 33
        "groovyyoyo" part2 55
        "roygbvroygbvroygbv" part2 103
    }
}