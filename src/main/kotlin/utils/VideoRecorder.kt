package utils

import java.awt.Color
import java.io.File

/**
 * Records frames of pixels into an MP4 file by piping them into ffmpeg, which needs to be installed.
 *
 * Pixels are enlarged by an integer [scale] to keep them crisp and then centered on a black video canvas.
 */
class VideoRecorder(
    val file: File,
    private val width: Int,
    private val height: Int,
    scale: Int = 5,
    fps: Int = 50,
    videoWidth: Int = 1920,
    videoHeight: Int = 1080,
) : AutoCloseable {

    private val ffmpeg: Process = run {
        file.absoluteFile.parentFile.mkdirs()
        // apps started from the Dock do not necessarily have Homebrew in their PATH
        val executable = "/opt/homebrew/bin/ffmpeg".takeIf { File(it).canExecute() } ?: "ffmpeg"
        ProcessBuilder(
            executable, "-y", "-loglevel", "error",
            "-f", "rawvideo", "-pixel_format", "rgb24", "-video_size", "${width}x$height",
            "-framerate", "$fps", "-i", "-",
            "-vf", "scale=iw*$scale:ih*$scale:flags=neighbor,pad=$videoWidth:$videoHeight:(ow-iw)/2:(oh-ih)/2",
            "-c:v", "libx264", "-preset", "slow", "-crf", "16", "-pix_fmt", "yuv420p",
            file.path,
        ).redirectOutput(ProcessBuilder.Redirect.INHERIT)
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .start()
    }

    private val input = ffmpeg.outputStream.buffered()
    private val bytes = ByteArray(width * height * 3)

    /** Appends one frame, given row by row. */
    fun write(frame: Array<Color>) {
        require(frame.size == width * height) { "Frame does not match ${width}x$height" }
        frame.forEachIndexed { index, color ->
            bytes[index * 3] = color.red.toByte()
            bytes[index * 3 + 1] = color.green.toByte()
            bytes[index * 3 + 2] = color.blue.toByte()
        }
        input.write(bytes)
    }

    /** Finishes the video file. */
    override fun close() {
        input.close()
        val exitCode = ffmpeg.waitFor()
        check(exitCode == 0) { "ffmpeg failed with exit code $exitCode" }
    }
}
