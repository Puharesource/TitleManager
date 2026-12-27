import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.placeholder
import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.time.Instant

private data class Account(val cents: Long, val joined: Instant)

fun main() {
    val registry = Placeholders<Account>()
        .provider("bank:balance") { account, wallet -> if (wallet == "main") account.cents else null }
        .alias("coins", placeholder("bank:balance", "main"))
    val joined = Instant.parse("2025-03-19T12:00:00Z")
    val account = Account(9_007_199_254_740_993L, joined)
    val frame = registry.evaluate(account, mapOf("account" to account))
    val balance = placeholder("coins").map { it as? Long }
    val memberSince = placeholder("account").map { it as? Account }.map { it.joined }
    check(frame.value(memberSince) == joined)
    check(frame.value(balance.map { it + 2 }) == 9_007_199_254_740_995L)
    val label = balance.map { (it + 50L) / 100L }.map { "$" + it }
    check(frame.display(label) == RichText("$90071992547410"))
}
