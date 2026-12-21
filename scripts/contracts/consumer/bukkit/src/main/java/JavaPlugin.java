package consumer;

import dev.tarkan.titlemanager.bukkit.api.HudText;
import dev.tarkan.titlemanager.bukkit.titles.BukkitTitles;
import dev.tarkan.titlemanager.engine.placeholder.AnimationCall;
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar;
import dev.tarkan.titlemanager.minecraft.hud.title.Title;
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel;
import dev.tarkan.titlemanager.text.RichText;
import org.mockbukkit.mockbukkit.MockBukkit;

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
        var server = MockBukkit.mock();
        try {
            var player = server.addPlayer("Alex");
            try (var titles = new BukkitTitles(player)) {
                var message = new Title(new dev.tarkan.titlemanager.engine.text.RichText("Java"));
                if (titles.show(message, 0).getLevel() != SupportLevel.FULL || !"Java".equals(player.nextTitle())) {
                    throw new AssertionError("Java Title was not delivered");
                }
            }
            KotlinPluginKt.checkTitle(player);
        } finally {
            MockBukkit.unmock();
        }
    }
}
