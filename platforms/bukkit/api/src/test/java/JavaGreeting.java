import dev.tarkan.titlemanager.bukkit.api.HudText;
import dev.tarkan.titlemanager.text.RichStyle;
import dev.tarkan.titlemanager.text.RichText;
import dev.tarkan.titlemanager.text.TextShadow;

class JavaGreeting {
    static RichText badges() {
        return RichText.builder("")
            .append(HudText.icon("rank"))
            .append(HudText.head("%{player}", false, ""))
            .append(HudText.sprite("hud:item/ruby", "items", "Ruby"))
            .build();
    }

    static RichText icons(java.util.UUID player) {
        return RichText.builder("A").shadow(TextShadow.disabled())
            .append(HudText.sprite("item/diamond"))
            .append(HudText.sprite("item/diamond", "blocks"))
            .append(HudText.head("Alice"))
            .append(HudText.head(player, false))
            .append(HudText.head("hud:skin/alex", false))
            .append("!")
            .build();
    }

    static RichStyle bold(RichStyle style) {
        return style.copy(style.getColor(), style.getFont(), true, style.getItalic(),
            style.getUnderlined(), style.getStrikethrough(), style.getObfuscated());
    }

    static RichText heading() {
        return RichText.builder("A").shadow(HudText.shadow("black", 0.8))
            .append(RichText.builder("B").shadow(HudText.shadow("#663300")).build())
            .append(RichText.builder("C").shadow(HudText.shadow("gold", 0.5)).build())
            .append(RichText.builder("D").shadow(TextShadow.disabled()).build())
            .append("!")
            .build();
    }

    static RichText welcome(String name) {
        return RichText.builder("Welcome ").color("gold").font("hud:heading").bold(true)
            .append(RichText.builder(name).color("green").bold(false).underlined(true).build())
            .append("!")
            .build();
    }
}
