# Advent of Code 2026

My solutions to [Advent of Code](https://adventofcode.com/2026), written in
[Kotlin](https://kotlinlang.org/).

## Getting started

Java 21 is required. The Gradle wrapper handles the build:

```sh
./gradlew test
./gradlew run
```

The runner executes all `DayNN` classes. A `Day01` stub is ready for the first
puzzle.

Use `src/main/kotlin/Day01.kt` as a starting point for each puzzle:

```kotlin
class Day01 : Day(1, AOC_YEAR, "Puzzle title") {
    override fun part1(): Any? {
        // Use input.lines, input.raw, or another PuzzleInput accessor.
        return NotYetImplemented
    }

    override fun part2(): Any? = NotYetImplemented
}

fun main() {
    solve<Day01> {
        // Add examples here, e.g. "example input" part1 expectedPart1
    }
}
```

Run an individual day with `./run 01`. Its `solve` entry point checks any
examples before solving the real input and may prompt before submitting an
answer for today's puzzle.

Set `AOC_COOKIE` to the value of your Advent of Code `session` cookie to
download inputs and submit answers. Inputs are cached in
`puzzles/2026/dayNN.txt`; you can also place input files there manually.
The cookie and puzzle cache must not be committed.
