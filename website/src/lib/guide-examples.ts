import { playgroundDraft, setMotion } from "./examples"

export function guideDraft(id: string) {
  const draft = playgroundDraft(id)
  const settings = draft.feature!
  if (id === "sidebar") {
    draft.text = "Survival"
    settings.rows = [
      { text: "<head:%{name}> &f%{name}", value: "&a%{ping} ms" },
      { text: "<sprite:particles:heart> Health", value: "&c%{health}/%{max-health}" },
      { text: "<sprite:item/experience_bottle> Level", value: "&e%{level}" },
      { text: "<sprite:item/emerald> Online", value: "&a%{online}" },
      { text: "<sprite:item/diamond> &b%{dimension}", value: "" },
    ]
  }
  if (id === "hint") {
    draft.text = "Exploring"
    settings.reading = "Biome"
  }
  if (id === "hunt") draft.text = "Community goal"
  if (id === "announce") {
    draft.text = "Build contest"
    draft.detail = "Meet at spawn, %{name}!"
    setMotion(draft, "sparkle")
  }
  return draft
}
