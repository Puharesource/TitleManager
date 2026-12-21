suspend fun main() {
    replay()
    replayAnnouncements()
    greet()
    check(firstFrame() == "Ready")
}
