// Link to the exact overload used in each Java and Kotlin example.
const base = "/api/javadoc/dev/tarkan/titlemanager/bukkit/api/"
const api = base + "TitleManager.html"
const services = base + "TitleManagerServices.html"
export const bukkit = {
  api,
  session: base + "TitleManagerSession.html",
  require: services + "#requireFor(org.bukkit.plugin.Plugin)",
  get: services + "#findFor(org.bukkit.plugin.Plugin)",
  actionbar: base + "Actionbars.html#send(org.bukkit.entity.Player,java.lang.String)",
  timedActionbar:
    base +
    "Actionbars.html#send(org.bukkit.entity.Player,java.lang.String,dev.tarkan.titlemanager.time.TitleManagerDuration)",
  bossBar: show("BossBars", "dev.tarkan.titlemanager.bukkit.api.BossBarDisplay"),
  title: show("Titles", "java.lang.String,java.lang.String,dev.tarkan.titlemanager.time.Timing"),
  sidebar: show("Sidebars", "java.lang.String,java.util.List"),
  playerList:
    base + "PlayerLists.html#show(org.bukkit.entity.Player,java.lang.String,java.lang.String)",
}

// The offline Javadoc snapshot predates these owner-bound overloads.
function show(service: string, parameters: string) {
  const page = base + service + ".html"
  return process.env.TITLEMANAGER_SITE_BUILD === "1"
    ? page + "#show(org.bukkit.entity.Player," + parameters + ")"
    : page
}
