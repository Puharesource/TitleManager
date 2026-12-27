import dev.tarkan.titlemanager.engine.color.Gradient

fun main() {
    val red = "oklch(62.795536% .2576833 29.23388)"
    val gradient = Gradient(arrayOf(red, "#00ff00"), "RGB")
    check(gradient.sampleRgb(1.0 / 3) == 0xa95500)
    val stops = arrayOf("#ff0000", "oklch(.6 .5 30)", "#bbbbbb")
    check(Gradient(stops, "OKLCH").sampleRgb(.75) == 0xff624e)
    val primaries = arrayOf(red, "#0000ff")
    check(Gradient(primaries, "HSL").sampleRgb(.5) == 0xff00ff)
    check(Gradient(primaries, "HSL Long").sampleRgb(.5) == 0x00ff00)
    val equalHues = arrayOf("oklch(.7 .1 0)", "oklch(.7 .1 0)")
    check(Gradient(equalHues, "OKLCH Long").sampleRgb(.25) == 0xb79c51)
    check(Gradient(arrayOf("#000000", "#ffffff"), "OKLCH Long").sampleRgb(.5) == 0x636363)
}
