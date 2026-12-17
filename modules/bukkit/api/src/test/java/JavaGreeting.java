import dev.tarkan.titlemanager.text.RichText;

class JavaGreeting {
    static RichText welcome(String name) {
        return RichText.builder("Welcome ").color("gold").font("hud:heading").bold(true)
            .append(RichText.builder(name).color("green").bold(false).underlined(true).build())
            .append("!")
            .build();
    }
}
