import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations

abstract class RunStyluaTask : DefaultTask() {
    @get:Internal
    abstract val projectRoot: DirectoryProperty

    @get:InputFile
    abstract val styluaExe: RegularFileProperty

    @get:InputFile
    abstract val styluaToml: RegularFileProperty

    @get:Input
    abstract val runCheck: Property<Boolean>

    @get:Input
    abstract val luaPathRoots: ListProperty<String>

    @get:Inject
    abstract val execOperations: ExecOperations

    @TaskAction
    fun runStylua() {
        val rootDir = projectRoot.asFile.get()
        val existingRoots =
            luaPathRoots.get().filter { relative ->
                rootDir.resolve(relative).isDirectory
            }
        if (existingRoots.isEmpty()) {
            error(
                "No StyLua path roots exist under ${rootDir.absolutePath}. " +
                    "Configured roots: ${luaPathRoots.get()}",
            )
        }
        val command =
            buildList {
                add(styluaExe.get().asFile.absolutePath)
                if (runCheck.get()) {
                    add("--check")
                }
                add("--config-path")
                add(styluaToml.get().asFile.absolutePath)
                addAll(existingRoots)
            }
        execOperations.exec {
            workingDir = rootDir
            commandLine(command)
        }
    }
}