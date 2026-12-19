// Link to the exact overload used in each Java and Kotlin example.
const base = "/api/javadoc/dev/tarkan/titlemanager/bukkit/api/"
const api = base + "TitleManagerApi.html"
const services = base + "TitleManagerServices.html"
export const bukkit = {
  api,
  session: base + "TitleManagerSession.html",
  require: services + "#require(org.bukkit.plugin.Plugin)",
  get: services + "#get(org.bukkit.plugin.Plugin)",
  actionbar: api + "#sendActionbar(org.bukkit.entity.Player,java.lang.String)",
  timedActionbar:
    api +
    "#sendActionbar(org.bukkit.entity.Player,java.lang.String,dev.tarkan.titlemanager.time.TitleManagerDuration)",
  bossBar:
    api +
    "#showBossBar(org.bukkit.entity.Player,dev.tarkan.titlemanager.bukkit.api.BossBarDisplay)",
  title:
    api +
    "#showTitle(org.bukkit.entity.Player,java.lang.String,java.lang.String,dev.tarkan.titlemanager.time.Timing)",
  sidebar: api + "#setSidebar(org.bukkit.entity.Player,java.lang.String,java.util.List)",
  playerList:
    api +
    "#setPlayerListHeaderAndFooter(org.bukkit.entity.Player,java.lang.String,java.lang.String)",
  clearList: api + "#clearPlayerListHeaderAndFooter(org.bukkit.entity.Player)",
}
