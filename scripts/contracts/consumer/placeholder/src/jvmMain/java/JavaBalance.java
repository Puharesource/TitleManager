import dev.tarkan.titlemanager.engine.placeholder.Placeholders;
import java.math.BigDecimal;
import java.math.RoundingMode;

import static dev.tarkan.titlemanager.engine.placeholder.Expressions.placeholder;

public final class JavaBalance {
    public static void main(String[] args) {
        PlaceholderDemoKt.main();

        var registry = new Placeholders<BigDecimal>()
            .provider("bank:balance", (amount, wallet) -> "main".equals(wallet) ? amount : null);
        var balance = placeholder("bank:balance", "main").map(BigDecimal.class::cast);
        var rounded = balance.map(value -> value.setScale(2, RoundingMode.HALF_UP)).map(BigDecimal::toPlainString);
        var frame = registry.evaluate(new BigDecimal("1250.755"));
        if (!"1250.76".equals(frame.display(rounded).plainText())) {
            throw new AssertionError("Expected the label to round to cents");
        }
        var plusOneCent = balance.map(value -> value.add(new BigDecimal("0.01")));
        if (!new BigDecimal("1250.765").equals(frame.value(plusOneCent))) {
            throw new AssertionError("The rounded label changed the original balance");
        }
    }
}
