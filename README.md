# Advent of Code 2026

My solutions to [Advent of Code](https://adventofcode.com/2026), written in
[Kotlin](https://kotlinlang.org/), each with a little pixel art visualization.

## 🧠 Solved by brain, visualized with AI

Advent of Code is about the joy of cracking a puzzle yourself: reading the story, having an idea, getting it
wrong, and finally seeing it click. The official FAQ answers "Should I use AI to solve Advent of Code puzzles?"
like this:

> No. If you send a friend to the gym on your behalf, would you expect to get stronger?

So the order of things here is fixed:

1. **Solve the puzzle by brain.** The solution in `DayNN.kt` is my own idea, including the dead ends on the way.
2. **Then play with AI.** [Claude Code](https://claude.com/claude-code) has a look at my solution, and together
   we build a visualization that tells the day's story and explains *my* algorithmic approach.
3. **Every single day.** One puzzle, one solution, one animation.

How the AI is supposed to behave is written down in [CLAUDE.md](CLAUDE.md).

## 👾 The visualizations

| Day | Puzzle               | Solution                       | Visualization                                           |
|-----|----------------------|--------------------------------|---------------------------------------------------------|
| 1   | Dusty Shed           | [Day01](src/main/kotlin/Day01.kt) | [Day01Visualization](src/main/kotlin/Day01Visualization.kt) |
| 2   | Fulminating Farmland | [Day02](src/main/kotlin/Day02.kt) | [Day02Visualization](src/main/kotlin/Day02Visualization.kt) |
| 3   | Foggy Forest         | [Day03](src/main/kotlin/Day03.kt) | [Day03Visualization](src/main/kotlin/Day03Visualization.kt) |

⚠️ They visualize solution ideas, so solve the puzzle first! The data shown in them is made up.

Everything is drawn on a tiny screen (so far 320×200, but configurable) using
[kPixelGameEngine](https://github.com/Zordid/kPixelGameEngine), my very rudimentary Kotlin version of the
[olcPixelGameEngine](https://github.com/OneLoneCoder/olcPixelGameEngine) by
[OneLoneCoder](https://www.youtube.com/@javidx9) (see [LICENSE.md](LICENSE.md)).

To watch one:

```sh
./run 04Visualization
```

### 🎬 The video tools

The pixel engine and everything needed to produce the videos started out in this repository and now form a library
of their own, [kPixelGameEngine](https://github.com/Zordid/kPixelGameEngine): the
[engine](https://github.com/Zordid/kPixelGameEngine/blob/main/engine/KPixelGameEngine.md) and, on top of it, the
[storytelling framework](https://github.com/Zordid/kPixelGameEngine/blob/main/stage/Visualization.md) with sound and
video. Every visualization offers these modes:

```sh
./run 04Visualization                  # watch live
./run 04Visualization live violet      # watch live, starting at a scene, chapter or frame
./run 04Visualization chapters         # list chapters and scenes
./run 04Visualization stills 100       # save every 100th frame as PNG, without a window
./run 04Visualization levels           # report the sound levels
./run 04Visualization record           # render an mp4 into build/, needs ffmpeg
```

While watching live, the keyboard is in control:

| Key           | Action                           |
|---------------|----------------------------------|
| Space         | pause and resume                 |
| `.`           | one frame forward                |
| Left / Right  | previous / next scene            |
| Up / Down     | previous / next chapter          |
| `+` / `-`     | faster / slower                  |
| `R`           | restart                          |
| `I`           | show chapter, scene and frame    |
| `Q` / Esc     | quit                             |

The window's title bar shows the current chapter and scene.

Visualizations are reviewed live and polished together before any video gets rendered.

## Getting started

Java 21 is required. The visualization library is built from source, so clone it next to this repository:

```sh
git clone git@github.com:Zordid/kPixelGameEngine.git ../kPixelGameEngine-stable
```

The Gradle wrapper handles the build (the library uses a Java 17 toolchain, downloaded if missing):

```sh
./gradlew test
./gradlew run
```

The runner executes all `DayNN` classes. A new day looks like this:

```kotlin
class Day05 : Day(5, 2026, "Puzzle title") {
    override fun part1(): Any? {
        // Use input.lines, input.raw, or another PuzzleInput accessor.
        return NotYetImplemented
    }

    override fun part2(): Any? = NotYetImplemented
}

fun main() {
    solve<Day05> {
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
