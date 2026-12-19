import { core } from "./engine"
import { samplePlayers } from "./minecraft-assets"

// Values normally supplied by a server. Player order and HUD state belong to hud-client.
export const players = samplePlayers.map(({ name }) => name)
export const latency = Int32Array.from(samplePlayers, ({ ping }) => ping)
export function sample(text: string, returning = false, online = players.length) {
  return text
    .replaceAll("%{name}", players[Number(returning)])
    .replaceAll("%{world-online}", String(online))
    .replaceAll("%{online}", String(online))
    .replaceAll("%{ping}", String(latency[Number(returning)]))
    .replaceAll("%{world}", "world")
    .replaceAll("%{hearts}", "9")
    .replaceAll("%{y}", "72")
    .replaceAll("%{health}", "18")
    .replaceAll("%{max-health}", "20")
    .replaceAll("%{level}", "32")
    .replaceAll("%{xp-percentage}", "74")
    .replaceAll("%{coordinates}", "128, 72, -46")
    .replaceAll("%{direction}", "Northeast")
    .replaceAll("%{dimension}", "Overworld")
    .replaceAll("%{biome}", "Cherry Grove")
    .replace(/%\{gradient:([^}]+)\}/g, (_, data) => core.formatLegacyGradient(data))
}
