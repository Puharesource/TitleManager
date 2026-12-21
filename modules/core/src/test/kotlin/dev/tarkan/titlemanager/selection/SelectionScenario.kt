package dev.tarkan.titlemanager.selection

internal val originalEntries = listOf(
    SelectionEntry("a", "Hello"),
    SelectionEntry("b", "Hello", 2.5),
    SelectionEntry("c", "Welcome", 0.1),
    SelectionEntry("d", "Good morning"),
)

internal val editedEntries = listOf(
    originalEntries[3],
    originalEntries[1].copy(value = "Updated"),
    SelectionEntry("e", "New", 1.5),
    originalEntries[2],
)

internal fun rotation(strategy: SelectionStrategy) = TitleManagerSelector<String>(strategy, avoidRepeats = true, seed = 9_007_199_254_740_993L)

internal fun startRotation(strategy: SelectionStrategy) = rotation(strategy).apply {
    repeat(2) { checkNotNull(select(originalEntries)).commit() }
}

internal fun continueRotation(selector: TitleManagerSelector<String>): List<String> = List(24) { step ->
    val choice = checkNotNull(selector.select(editedEntries) { step % 3 != 0 || it.id != "d" })
    if (step % 5 == 0) choice.discard() else choice.commit()
    choice.id
}
