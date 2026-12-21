suspend fun main() {
    replay()
    greet()
    check(firstFrame() == "Ready")
}
