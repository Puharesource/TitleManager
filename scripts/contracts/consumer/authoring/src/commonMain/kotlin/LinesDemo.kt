@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.authoring.SidebarReader
import dev.tarkan.titlemanager.minecraft.authoring.SidebarSource
import dev.tarkan.titlemanager.minecraft.authoring.SourceLocation
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue

fun main() {
    val formats = mapOf("lines" to ::readLines)
    fun reader(name: String, text: String) = formats.getValue(name.substringAfterLast('.'))(name, text)

    val shop = reader("shop.lines", "Shop\nItems\n\nItems")
    val inputs = Placeholders<Unit>().evaluate(Unit)
    val state = shop.read().resolve().main.definition.frameAt(0, inputs, true)
    check(state.heading.plainText() == "Shop")
    check(state.rows.map { it.text.plainText() } == listOf("Items", "", "Items"))

    val broken = reader("shop.lines", "Shop\nItems\n\${missing}")
    val finding = DesignValidator().sidebar(broken).single { it.code == "animation.missing" }
    check(finding.location.name == "shop.lines")
    check(finding.location.path == "rows[1]" && finding.location.line == 3)
}

/** The first line is the heading. Every following line, including an empty one, is a row. */
private fun readLines(name: String, text: String) = SidebarReader {
    fun at(path: String, line: Int) = SourceLocation(name, path, line, 1)
    val lines = text.lines()
    val title = SourceValue.Scalar(at("title", 1), lines.first())
    val rows = lines.drop(1).mapIndexed { index, row ->
        SourceValue.Scalar(at("rows[$index]", index + 2), row)
    }
    val fields = mapOf("title" to title, "rows" to SourceValue.Sequence(at("rows", 2), rows))
    SidebarSource(SourceValue.Mapping(at("", 1), fields))
}
