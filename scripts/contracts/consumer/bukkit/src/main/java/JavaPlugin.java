package consumer;

import dev.tarkan.titlemanager.bukkit.api.HudText;
import dev.tarkan.titlemanager.engine.placeholder.AnimationCall;
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar;
import dev.tarkan.titlemanager.text.RichText;

public final class JavaPlugin {
    public static void main(String[] args) {
        RichText text = HudText.parse("<bold>Java</bold>");
        if (!"Java".equals(text.runs().getFirst().getText())) {
            throw new AssertionError(text);
        }
        var call = MinecraftGrammar.QUALIFIED.parse("${fx::wave:Hi}").getFirst();
        if (!new AnimationCall("fx:wave", "Hi").equals(call)) {
            throw new AssertionError(call);
        }
        KotlinPluginKt.checkExpressions();
        KotlinPluginKt.checkIcon();
        KotlinPluginKt.checkGradient();
    }
}
