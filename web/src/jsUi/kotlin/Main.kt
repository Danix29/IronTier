import io.github.danix29.irontier.web.App
import io.github.danix29.irontier.web.EngineReport

suspend fun main() {
    // Outside a browser there is nothing to show: it writes the report that the tests compare with the JVM.
    if (jsTypeOf(js("globalThis.document")) == "undefined") writeReport() else App.start()
}

private suspend fun writeReport() {
    // Taken from the global object, so the bundler does not look for a module of Node.
    val node = js("globalThis.process")
    val path = node.argv[2] as String
    node.getBuiltinModule("fs").writeFileSync(path, EngineReport().write())
}
