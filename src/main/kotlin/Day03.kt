import arrow.core.compareTo
import com.github.ajalt.mordant.table.grid
import utils.Area
import utils.Grid
import utils.Point
import utils.allPoints
import utils.area
import utils.div
import utils.down
import utils.get
import utils.minus
import utils.plus
import utils.right
import utils.rotateRight90
import utils.width
import utils.x
import utils.y

class Day03 : Day(3, 2026) {

    val data = input.grid

    override fun part1(): Any? {
        val squares = mutableSetOf<Set<Point>>()
        val area = data.area
        val width = data.width
        data.allPoints().forEach { p ->
            if (data[p] == '#') {
                var right = p.right
                var down = p.down
                var c = right.down
                while (right in area && down in area && c in area) {
                    if (data[right] == '#' && data[down] == '#' && data[c] == '#') {
                        squares.add(setOf(right, down, c))
                    }
                    right = right.right
                    down = down.down
                    c = c.right.down
                }
            }
        }
        return squares.size
    }

    override fun part2(): Any? {
        val squares = mutableSetOf<Set<Point>>()
        val area = data.area
        val allPoints = area.allPoints()

        allPoints.forEach { p ->
            val candidates = allPoints.filter { it.x > p.x  }.toSet()
            val cs = candidates.mapNotNull { area.buildSquare(p, it-p) }.toSet()
            cs.forEach { if (it.all { data[it] == '#' }) { squares.add(it) } }
        }

        return squares.size
    }

    fun Area.buildSquare(start: Point, delta: Point): Set<Point>? {
        val s = mutableSetOf(start)
        var p = start
        var d = delta
        repeat(3) {
            p += d
            s.add(p)
            d = d.rotateRight90(1)
        }
        require(p + d == start) { "$s but last is ${p  + delta}"}
        return s.takeIf { it.all { it in this } }
    }

}

fun main() {
    solve<Day03> {
        """
            #...#
            .....
            .....
            .....
            #...#
        """.trimIndent() part1 1

        """
            #...#
            .....
            ..#.#
            .....
            #.#.#
        """.trimIndent() part1 2

        """
            #####
            #####
            #####
            #####
            #####
        """.trimIndent() part1 30

        """
            ....#..
            .......
            #......
            .......
            ......#
            .......
            ..#....
        """.trimIndent() part2 1

        """
            #..#..#
            .......
            .......
            #..#..#
            .......
            .......
            #..#..#
        """.trimIndent() part2 6

        """
            #.###
            .##.#
            ##.##
            .#.#.
            .##.#
        """.trimIndent() part2 5

        """
        """.trimIndent() part2 196
    }
}
