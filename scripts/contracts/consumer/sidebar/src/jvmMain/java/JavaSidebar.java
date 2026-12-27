import dev.tarkan.titlemanager.engine.placeholder.Placeholders;
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition;

public final class JavaSidebar {
    public static void main(String[] args) {
        var legacy = SidebarDefinition.legacyBuilder().row("Bottom").row("Top").build();
        var state = legacy.frameAt(0, new Placeholders<String>().evaluate("Alice"), true);
        if (!"Top".equals(state.row(0).getText().plainText()) || !"1".equals(state.row(0).getValue().plainText())) {
            throw new AssertionError("Expected top row with its visible score");
        }
        SidebarDemoKt.main();
    }
}
