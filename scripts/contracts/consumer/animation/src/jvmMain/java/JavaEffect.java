import dev.tarkan.titlemanager.engine.animation.AnimationDefinition;
import dev.tarkan.titlemanager.engine.animation.AnimationEngine;
import dev.tarkan.titlemanager.engine.animation.AnimationFrame;
import dev.tarkan.titlemanager.engine.text.RichText;

public final class JavaEffect {
    public static void main(String[] args) {
        QuestPanelKt.main();
        EffectsKt.checkEffects();

        try (var engine = new AnimationEngine(); var owner = engine.owner()) {
            owner.effect("quest:delay", (content, step) -> new AnimationDefinition(() -> elapsed ->
                elapsed < step ? new AnimationFrame(new RichText(), step - elapsed) : new AnimationFrame(content, null)
            ), "delay");
            var label = new RichText("Go");
            var delay = engine.define("delay", label, 50);
            if (!Long.valueOf(1).equals(delay.frameAt(49).getRemainingMillis()) || delay.frameAt(50).getContent() != label) {
                throw new AssertionError("The delay must reveal the original content after one step");
            }
        }
    }
}
