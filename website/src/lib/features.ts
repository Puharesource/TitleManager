export function backdrop(id: string) {
  const scenes: Record<string, number> = {
    sidebar: 3,
    hint: 1,
    hunt: 2,
    list: 4,
    return: 0,
    announce: 5,
    countdown: 2,
  }
  return scenes[id] === undefined ? "/valley.svg" : "/world-" + scenes[id] + ".svg"
}

export const features = [
  { slug: "welcome", label: "Welcome", id: "welcome", icon: "tm:welcome", field: "Title" },
  { slug: "sidebar", label: "Sidebar", id: "sidebar", icon: "tm:sidebar", field: "Heading" },
  { slug: "actionbar", label: "Actionbar", id: "hint", icon: "tm:actionbar", field: "Message" },
  {
    slug: "boss-bar",
    label: "Boss bar",
    id: "hunt",
    icon: "tm:boss-bar",
    field: "Bar text",
  },
  { slug: "player-list", label: "Player list", id: "list", icon: "users", field: "Header" },
  {
    slug: "announcements",
    label: "Announcements",
    id: "announce",
    icon: "megaphone",
    field: "Title",
  },
  { slug: "countdown", label: "Countdown", id: "countdown", icon: "timer", field: "Final title" },
] as const

export function featureFor(value: string | null) {
  return features.find((feature) => feature.slug === value || feature.id === value) ?? features[0]
}

export function hasSecondLine(id: string) {
  return !["hunt", "hint", "sidebar"].includes(id)
}

export function featureSettings() {
  return {
    visit: "first",
    returningSubtitle: "Welcome back, %{name}!",
    decoration: "none",
    stay: 80,
    scores: "custom",
    rows: [
      { text: "Player", value: "%{name}" },
      { text: "Level", value: "&e%{level}" },
      { text: "World", value: "&b%{world}" },
      { text: "Online", value: "&a%{online}" },
    ],
    reading: "none",
    barType: "persistent",
    barColor: "blue",
    barStyle: "segmented-10",
    fill: 70,
    duration: 60,
    line: "Welcome, %{name}!",
    interval: 5,
    scope: "global",
    finish: "Well played, %{name}!",
  }
}
export type FeatureSettings = ReturnType<typeof featureSettings>
