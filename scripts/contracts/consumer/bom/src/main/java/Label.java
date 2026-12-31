import dev.tarkan.titlemanager.engine.animation.Animations;
import dev.tarkan.titlemanager.engine.color.Gradient;
import dev.tarkan.titlemanager.engine.placeholder.Placeholders;
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader;

public class Label {
    public static void main(String[] args) {
        var gradient = new Gradient(new String[]{"#004400", "#ff4400"}, "RGB");
        var label = "Key " + Integer.toHexString(gradient.sampleRgb(8.0 / 15));
        var frame = Animations.typewriter(label, 50).frameAt(473);
        if (!"Key 88440".equals(frame.getContent().plainText()) || frame.getRemainingMillis() != 27) {
            throw new AssertionError("Unexpected frame");
        }
        var shop = YamlReader.INSTANCE.sidebar("shop.yml", """
            title: "<gold>Shop"
            textFormat: mixed
            rows: [Price, {text: Coins, value: "25"}]
            """);
        var inputs = new Placeholders<String>().evaluate("Alex");
        var state = shop.resolve().getMain().getDefinition().frameAt(0, inputs, true);
        if (!"Shop".equals(state.getHeading().plainText()) || !"25".equals(state.row(1).getValue().plainText())) {
            throw new AssertionError("Unexpected Sidebar");
        }
    }
}
