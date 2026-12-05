# CLAUDE.md

Advent of Code 2026 in Kotlin (Java 21, Gradle wrapper).

## The deal: brain first, AI second

The puzzles are solved by a human, by brain. Claude's job starts afterwards: talking about the solution and
turning it into a visualization.

- Do not solve puzzles, write `part1`/`part2` or hint at better algorithms unless explicitly asked.
- Visualize *the author's* approach as found in `DayNN.kt`, not a different or "better" one. If there is a story
  of earlier attempts that failed, it is good material.

## Layout

- `src/main/kotlin/DayNN.kt` - solution of day NN
- `src/main/kotlin/DayNNVisualization.kt` - its visualization
- `src/main/kotlin/visualization/` - what this year's visualizations share, like the train in the distance
- `src/main/kotlin/utils/` - helpers for solving puzzles, nothing about videos
- `puzzles/2026/` - puzzle texts and inputs (git-ignored, never commit them)
- `youtube/` - rendered videos and `youtube-video-descriptions.txt` (git-ignored)

## The visualization library

The pixel engine and the video tools live in their own project, kPixelGameEngine, included as a composite build from
`../kPixelGameEngine-stable` (see `settings.gradle.kts`):

- `de.zordid.kpge` - the engine (`KPixelGameEngine`, `FrameScope`)
- `de.zordid.kpge.stage` - the storytelling framework (`Visualization`, `visualize`, `Effects`, `Synth`, ...)

That clone is a stable state of the library and **read only** from here. If the library needs a fix or something a
second day could use, tell the author: such changes are made in the library's own repository.

`./run 04` runs a day, `./run 04Visualization` runs its visualization (see the modes under Technique).

## New day skeleton

```kotlin
class Day05 : Day(5, 2026) {

    val data = input.lines

    override fun part1(): Any? {
        return NotYetImplemented
    }

    override fun part2(): Any? {
        return NotYetImplemented
    }

}

fun main() {
    solve<Day05> {
        """
            xxx
        """.trimIndent() part1 0
    }
}
```

Add the title once the story is known. Add `test<Day05>(a, b)` to `DaysTest.kt` once both answers exist.

## Visualizations

Every day gets one. Read the puzzle text and the previous visualizations first.

**Goals**

- Fun first: tell the day's story with its scenery, characters and a gag or two.
- This year's red thread is the train the journey is made on. Keep it in the picture where the story allows, subtle
  and small, like arriving at the day's place or moving on at the end (`visualization.DistantTrain`).
- Explain the algorithm: show the idea slowly on a small case, then let a time warp finish the job.
- Always keep an eye on what makes the puzzle interesting: the algorithms at work and the challenges the solution had
  to overcome. Make each challenge visible as a problem first (why the obvious way is not enough: too slow, too many
  possibilities, a tricky special case), then show how the author's solution deals with it. While planning and
  reviewing, check that a viewer would understand both, not just watch the answer appear.
- Look for a Kotlin lesson: a language or standard library feature or a neat trick the author's solution really uses,
  shown at the moment it helps, with a picture of what it does (Day 5: `DeepRecursiveFunction` moving the waiting
  calls to the heap). Not every day has one: do not force it or invent a use.
- Show code where it helps to understand: short, simplified snippets of the author's solution, readable at a glance
  and faithful to what the real code does.
- Show part 1, then part 2, with running counters, and end with "SEE YOU TOMORROW!" and an endless epilogue.
- Never rush. Explaining what happens matters more than a short video: complex puzzles get more time (two minutes
  and more is fine). Let the viewer follow single steps before speeding up, and hold each insight long enough to
  read it.

**No spoilers**

- Use made-up data (seeded random, same shape as the real input). Never show real input or real answers.
- Do not copy the puzzle text. Examples from the story are fine to show, everybody knows them. Pick whatever
  explains best: a story example, or a made-up one with more telling variation.

**Review first**

1. Build the visualization and show it live (`./run NNVisualization`).
2. Discuss it with the author and make changes. Repeat until the author gives an explicit OK.
3. Only after that OK: render the final mp4, copy it to `youtube/` and update the descriptions file.

An OK covers what was shown. Anything changed afterwards, bug fixes included, is shown live again before the next
render. Checking single frames as PNG stills is fine at any time, that is not a render.

**Telling the story**

- Follow the author's way of thinking for the idea, including the moment it clicked. Ask if unsure.
- Replay earlier attempts faithfully, as the old code really worked, not a simplified version of it.
  Introduce an attempt neutrally, as the idea it was at that moment. Do not reveal early that it will turn out to
  be a bad or rushed one, and do not make it sound like an excuse. Any hindsight comes after the insight.
- Name the concepts at the moment they are visible (recursion, backtracking, minimum, exponential growth, ...),
  always in the same highlight color.
- Show single steps with all they involve (what is tried, what it produces, why it fails) before speeding up.
- Make visible what the algorithm is after. If it searches for a minimum, a first fit is not the end: show going
  back, trying the rest, collecting results and handing the best one up.
- The decisive step (the winner, the last branch) is shown slowly and with sound, never lost in a time warp.
- State the effort where it helps (like the number of checks), counted from what the code really does.
- Bridge the parts: after part 1 works, take that moment ("it works!", hoping it holds for part 2).
- The same thing looks the same everywhere: a marker introduced on the small example is reused on the big one.
  Do not draw markers that could be mistaken for puzzle data (like a row of colored dots above colored data).
- Order rows the way they are read, and put what gets compared directly next to each other (instructions, what
  they print, then the barcode to check against).
- Draw only what exists: no empty boxes that seem to wait for content.
- Choose examples with telling variation, and check that nothing seems skipped (a `?` without its own row of
  results raises questions). Replay the algorithm on candidates in a script before picking one.
- Text needs no backing plate on calm backgrounds (titles, subtitles, counters). Use one only where text would
  get lost in busy scenery, like floating texts.

**Technique**

Read `../kPixelGameEngine-stable/stage/Visualization.md` (and `../kPixelGameEngine-stable/engine/KPixelGameEngine.md`)
before building one.

- A visualization extends `de.zordid.kpge.stage.Visualization`, which brings a `KPixelGameEngine` screen, the script,
  sound, sparks (`burst`, `drawSparks`), floating texts (`popup`, `drawPopups`, `clearPopups`) and text helpers
  (`centered`, `boxed`). Things that glide to their places use `Glider` or `approach`, text is placed with `align`.
  Reuse these, and point out whatever a second day could use as a candidate for the library.
- The screen is configurable: pass `screen = ...` to `Visualization`. `Screen.CLASSIC` (320x200, the default and
  what days 1 to 4 use), `Screen.WIDE` (320x180, fills a 16:9 video), `Screen.HD` (640x360, more detail) or any
  `Screen(width, height)`. Use `screenWidth` and `screenHeight` instead of numbers where possible.
- All chance in a story comes from its own `random`, which is seeded, so live viewing, jumps, stills and the video
  show the same: write `random.nextInt()` and `list.random(random)`, never `Random.nextInt()` or a plain `.random()`.
  Helpers outside the visualization class get it passed in. Made-up data keeps its own `Random(seed)`.
- The font is 8x8, ASCII only: 40 characters per line on 320 pixels. Day 4 keeps the bottom (from y = 172) for
  scenery and the part counters.
- Keep private top-level class names unique across files, or nest them inside the visualization class.

```kotlin
class Day05Visualization(recorder: VideoRecorder? = null, mixer: Mixer? = null) :
    Visualization("Puzzle Title", recorder, mixer) {

    override suspend fun FrameScope.story() {
        chapter("The intro")
        scene("The scenery")
        music(Tunes.theme)
        animate(100)
        epilogue() // the endless end
    }

    override fun update() {} // move things

    override fun render() { // draw one frame
        clear()
        centered(4, "SEE YOU TOMORROW!", Color.WHITE)
        drawSparks()
    }
}

fun main(args: Array<String>) = visualize(args, "day05-visualization", sound = true) { recorder, mixer ->
    Day05Visualization(recorder, mixer)
}
```

**Chapters and scenes**: structure every story with them. A chapter is a big part of the story, a scene one beat in
it that one might want to watch or discuss on its own. They have nothing to do with what gets drawn. Use their names
when talking about a visualization.

**Modes** (`./run 05Visualization <mode>`)

| Mode                         | What it does                                                         |
|------------------------------|----------------------------------------------------------------------|
| (none)                       | watch live, with sound and keyboard control                          |
| `live <scene or frame>`      | the same, starting at a scene, chapter or frame, like `live violet`  |
| `chapters`                   | list chapters and scenes with their first frames, and the length     |
| `stills [every] [from] [to]` | PNG frames and contact sheets in `build/stills/`, without a window   |
| `levels`                     | peak sound levels over time and clipped samples                      |
| `record`                     | render `build/dayNN-visualization.mp4` (only after the OK)           |

While watching live: Space pauses, `.` steps one frame, left/right jump between scenes, up/down between chapters,
`+`/`-` change the speed, `R` restarts and `I` shows chapter, scene and frame. The title bar always names the current chapter and scene. Stories only run forwards, so jumping
replays them silently: keep them deterministic apart from decoration, and keep drawing cheap.

After recording, copy the mp4 to `youtube/`. Check it with `ffprobe` (video and audio streams of equal length),
ffmpeg's `volumedetect` and a look at some frames. Report anything odd, such as clipping.

## Sound

Visualizations have sound effects and subtle music, all generated by the library:

- `Synth` creates sounds: `tone`, `noise`, `note` (half tones from A4) and `voice` for tunes written as note strings.
  Combine sounds with `with` and `then`.
- `Mixer` plays effects (`play`, optionally delayed) and one endlessly looping tune (`music`, fading over;
  `null` for silence). `Speaker` puts the mixer on the speakers.
- `Effects` holds the sound effects every day can use. A day's own effects go into its `Sfx` object, its tunes into
  a `Tunes` object; effects that prove useful are candidates for the library's `Effects`.
- Inside a `Visualization`, use `play` and `music`. `visualize` connects the mixer to the speakers or the recorder.

How we want it:

- Effects first, music second, and let the author hear each step live.
- Effects explain: they mark choices, success and failure, and events of the story.
- Music stays subtle, well behind the effects (Day 4 uses a music volume of 0.4). It may fall silent to let a
  moment land, like right before an insight.
- Only original tunes and generated sounds, never licensed or downloaded audio.
- Claude cannot hear: check the `levels` mode and leave the judgement about the sound to the author.

## YouTube descriptions

Add a section per day to `youtube/youtube-video-descriptions.txt`, following the previous day's format.

- Two A/B titles, each at most 100 characters.
- Say that the visualization was built with the assistance of Claude Code, and that the puzzle was solved by brain
  (worded without "I").
- Warn that the video visualizes a solution idea, and that all numbers are made up.
- Keep the text spoiler free: tell the story and tease, but never name the insight or how the solution works.
- Do not tell it as a story about the author: no "I", "my" or "me", neither in the video nor in the description.
  Keep it generic, showing what anyone might think and try: "ah, here's an idea", "let's try", "all we need".
- Mention sound and music only if the uploaded video actually has them.
- Sections, in this order: A/B titles; opening; sound note; "no puzzle answers" warning; puzzle and code links;
  "USE YOUR OWN BRAIN" with the quote from the official FAQ; "WHAT YOU SEE"; "THE PIXEL STYLE" crediting
  KPixelGameEngine and OneLoneCoder; "THE KOTLIN BEHIND IT"; a question for the comments; greeting; hashtags.
  The Day 4 section is the model.
- No live stream link (only day 1 had a stream).
