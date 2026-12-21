suspend fun main() {
    replay()
    replayAnnouncements()
    check(firstFrame() == "Ready")
}
