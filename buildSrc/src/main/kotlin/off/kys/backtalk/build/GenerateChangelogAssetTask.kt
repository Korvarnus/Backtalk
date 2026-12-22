package off.kys.backtalk.build

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit

abstract class GenerateChangelogAssetTask : DefaultTask() {

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    init {
        outputDir.convention(project.layout.projectDirectory.dir("src/main/assets"))
        outputs.upToDateWhen { false }

        val taskRequests = project.gradle.startParameter.taskNames
        val isFDroidTargeted = taskRequests.any { it.contains("fdroid", ignoreCase = true) }

        if (isFDroidTargeted) {
            enabled = false
        }
    }

    @TaskAction
    fun generate() {
        val dir = outputDir.get().asFile
        if (!dir.exists()) dir.mkdirs()
        val changelogFile = File(dir, "changelog.txt")

        val logText = generateFromGit().getOrElse { generateFromMarkdown() }

        changelogFile.writeText(logText)
    }

    private fun generateFromGit(): Result<String> = runCatching {
        runCatching { runCommand("git", "fetch", "--tags") }
        val latestTag = runCommand("git", "describe", "--tags", "--abbrev=0").trim()
        check(latestTag.isNotEmpty()) { "No git tags found" }
        val commits = runCommand("git", "log", "$latestTag..HEAD", "--oneline").trim()
        commits.ifEmpty { "No new commits since $latestTag" }
    }

    private fun generateFromMarkdown(): String {
        val markdownFile = project.rootProject.file("CHANGELOG.md")
        if (!markdownFile.isFile) return "No git tags found. No changelog available."

        val headingRegex = Regex("""^##\s+\[?([^]]+)]?.*$""")
        val linkRegex = Regex("""\[([^]]+)]\(([^)]+)\)""")
        val lines = mutableListOf<String>()
        var version = "Unreleased"

        markdownFile.readLines().forEach { raw ->
            val line = raw.trim()
            val heading = headingRegex.matchEntire(line)
            when {
                line.startsWith("## ") && heading != null -> {
                    version = heading.groupValues[1].trim()
                }

                line.startsWith("- ") || line.startsWith("* ") -> {
                    val text = line
                        .removePrefix("- ")
                        .removePrefix("* ")
                        .replace(linkRegex, "$1")
                        .replace("**", "")
                        .replace("`", "")
                        .trim()
                    if (text.isNotEmpty()) lines.add("$version $text")
                }
            }
        }

        return lines.joinToString("\n").ifEmpty { "No changelog entries found." }
    }

    private fun runCommand(vararg command: String): String {
        val process = ProcessBuilder(*command)
            .redirectError(ProcessBuilder.Redirect.PIPE)
            .start()

        val result = process.inputStream.boostedReadText()
        val error = process.errorStream.boostedReadText()

        val exited = process.waitFor(5, TimeUnit.SECONDS)

        if (!exited) {
            process.destroyForcibly()
            throw RuntimeException("Command timed out: ${command.joinToString(" ")}")
        }

        if (process.exitValue() != 0) {
            throw RuntimeException(error.ifEmpty { "Command failed with exit code ${process.exitValue()}" })
        }

        return result
    }

    private fun InputStream.boostedReadText(): String = bufferedReader().use { it.readText() }
}