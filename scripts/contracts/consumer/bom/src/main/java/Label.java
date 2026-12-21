import dev.tarkan.titlemanager.engine.animation.Animations;
import dev.tarkan.titlemanager.engine.color.Gradient;

public class Label {
    public static void main(String[] args) {
        var gradient = new Gradient(new String[]{"#004400", "#ff4400"}, "RGB");
        var label = "Key " + Integer.toHexString(gradient.sampleRgb(8.0 / 15));
        var frame = Animations.typewriter(label, 50).frameAt(473);
        if (!"Key 88440".equals(frame.getContent().plainText()) || frame.getRemainingMillis() != 27) {
            throw new AssertionError("Unexpected frame");
        }
    }
}
