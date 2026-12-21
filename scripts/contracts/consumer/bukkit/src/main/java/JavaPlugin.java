package consumer;

import dev.tarkan.titlemanager.bukkit.api.HudText;
import dev.tarkan.titlemanager.text.RichText;

public final class JavaPlugin {
    public static void main(String[] args) {
        RichText text = HudText.parse("<bold>Java</bold>");
        if (!"Java".equals(text.runs().getFirst().getText())) {
            throw new AssertionError(text);
        }
        KotlinPluginKt.checkIcon();
        KotlinPluginKt.checkGradient();
    }
}
