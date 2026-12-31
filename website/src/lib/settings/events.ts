import {
  avoidRepeats,
  example,
  messageFields,
  selection,
  textFormat,
  timings,
  type Settings,
} from "./shared"

const event = {
  title: "Build contest",
  subtitle: "Meet at spawn",
  timings,
  delay: "1s",
  actionbar: { text: "Entries close in five minutes", duration: "6s" },
  bossBar: { text: "Registration open", duration: "10s", color: "blue" },
}
const announcements: Settings = {
  guide: "announcements",
  descriptions: {
    textFormat,
    enabled:
      "Start automatic delivery. Set false to stop schedules while keeping named messages available to commands and integrations.",
    messages:
      "Define reusable messages by name. Use the same name in a schedule or preview command.",
    ...Object.fromEntries(
      Object.entries(messageFields).flatMap(([key, detail]) => [
        ["messages.*." + key, detail],
        ["schedules.*.defaults." + key, detail],
      ]),
    ),
    "messages.*.chat":
      "List chat lines in reading order. Each line can contain plain text or a text field with hover and click actions.",
    schedules:
      "Give each independent rotation a name. Schedules can share messages while keeping separate intervals and selection history.",
    "schedules.*.enabled": "Pause automatic delivery for this schedule alone by setting false.",
    "schedules.*.interval":
      "Set a positive time between deliveries. Use 5m for five minutes or 100t for 100 server ticks.",
    "schedules.*.initialDelay":
      "Wait this long before the first delivery. Omit it to wait one full interval.",
    "schedules.*.selection": selection,
    "schedules.*.avoidRepeats": avoidRepeats,
    "schedules.*.persistSelection":
      "Keep selection history across restarts. Give repeated references distinct IDs so the schedule can tell them apart.",
    "schedules.*.defaults":
      "Supply display fields that apply to every entry unless a named message or an individual entry overrides them.",
    "schedules.*.messages":
      "List message names, inline messages or references with overrides. In weighted mode each entry can specify a positive weight.",
    announcements: "Define a legacy rotation. Each interval advances one position in both lists.",
    "announcements.*.interval":
      "Set the interval in whole seconds. Each second represents 20 server ticks in this format.",
    "announcements.*.timings": "Apply one set of Title timings to the whole rotation.",
    "announcements.*.timings.fadeIn": "Set the fade-in time in ticks.",
    "announcements.*.timings.stay": "Set the fully visible time in ticks.",
    "announcements.*.timings.fadeOut": "Set the fade-out time in ticks.",
    "announcements.*.titles":
      "List the Titles to send in order. A blank entry leaves that position silent.",
    "announcements.*.actionbar": "Pair each Actionbar with the Title at the same position.",
  },
  examples: [
    example(
      "rotation",
      "Schedule a rotation",
      "The first notice goes out after 30 seconds. Every five minutes the schedule picks another notice. Shuffle visits each one before starting a new round.",
      {
        enabled: true,
        messages: {
          market: { title: "Market open" },
          race: { title: "Race at spawn" },
          vote: { title: "Vote for the next map" },
        },
        schedules: {
          news: {
            enabled: true,
            initialDelay: "30s",
            interval: "5m",
            selection: "shuffle",
            avoidRepeats: true,
            persistSelection: true,
            messages: ["market", "race", "vote"],
          },
        },
      },
    ),
    example(
      "message",
      "Combine displays and chat",
      "Run `/tm announce preview contest` to check all parts of one message. Hover over the chat line to read the hint. Clicking it fills the chat input.",
      {
        textFormat: "minimessage",
        messages: {
          contest: {
            ...event,
            chat: [
              {
                text: "<aqua>Contest rules</aqua>",
                hover: "Suggest the rules command",
                click: { action: "suggest_command", value: "/rules" },
              },
            ],
          },
        },
      },
    ),
    example(
      "defaults",
      "Shared schedule defaults",
      "Both entries inherit the event timing and displays. Each supplies its own subtitle. The first entry is twice as likely to appear.",
      {
        enabled: true,
        schedules: {
          contest: {
            interval: "5m",
            selection: "weighted",
            defaults: event,
            messages: [
              { id: "teams", weight: 2, subtitle: "Register your team at spawn" },
              { id: "solo", weight: 1, subtitle: "Solo entries welcome" },
            ],
          },
        },
      },
    ),
    example(
      "legacy",
      "Legacy rotations",
      "Older rotations pair the two lists by position. The first delivery shows Market with Visit the stalls. The next shows Arena with Join the queue.",
      {
        enabled: true,
        announcements: {
          news: {
            interval: 60,
            timings: { fadeIn: 10, stay: 60, fadeOut: 10 },
            titles: ["Market", "Arena"],
            actionbar: ["Visit the stalls", "Join the queue"],
          },
        },
      },
    ),
  ],
}
const countdowns: Settings = {
  guide: "countdown",
  descriptions: {
    textFormat,
    countdowns:
      "Name each timer here. Use the same ID in commands, Boss bars and placeholders such as %{countdown:event}.",
    "countdowns.*.duration":
      "Count down from a positive duration such as 5m or 100t. Choose either duration or deadline.",
    "countdowns.*.deadline":
      "End at a fixed ISO date and time. Include a UTC offset or supply a timezone.",
    "countdowns.*.startsAt":
      "Give a deadline timer an earlier origin so TitleManager can calculate percentage progress.",
    "countdowns.*.timezone":
      "Interpret local timestamps in this named time zone. Use an explicit offset when a clock change makes a time ambiguous.",
    "countdowns.*.start":
      "Use automatic to start on activation or manual to wait for a command or API call. Deadlines default to automatic and durations to manual.",
    "countdowns.*.scope":
      "Use global for one shared timer or player for a separate timer per player.",
    "countdowns.*.onDisconnect":
      "For a player timer, choose continue, pause or cancel when the player leaves. A fixed deadline cannot pause.",
    "countdowns.*.persistent":
      "Keep timer state across server restarts. Deadline timers always persist.",
    "countdowns.*.format":
      "Format the remaining time with a pattern such as `mm:ss` or choose compact or verbose.",
    "countdowns.*.inactiveText": "Replace the remaining time while the timer is idle or cancelled.",
    "countdowns.*.completedText":
      "Replace the remaining time after completion. Omit it to show the formatted zero.",
    "countdowns.*.milestones":
      "Use time remaining as the key. Match the clock of the Countdown by using ticks for tick timers and elapsed units for elapsed timers.",
    "countdowns.*.onComplete":
      "Send this message when the Countdown reaches zero. Use a named Announcement or inline display fields.",
    "countdowns.*.onCancel": "Send this message if the timer is cancelled before completion.",
    adHocRetention:
      "Keep finished ad hoc timers available for this long before TitleManager removes them.",
  },
  examples: [
    example(
      "warnings",
      "Milestones and completion",
      "Start event with `/tm cd start event`. Players get a one-minute warning, a final five-second warning and a Title at zero. Cancellation sends a different message.",
      {
        textFormat: "minimessage",
        countdowns: {
          event: {
            duration: "5m",
            scope: "global",
            start: "manual",
            milestones: {
              "1m": { chat: ["Race starts in one minute"] },
              "5s": { actionbar: "Starting in 5 seconds" },
            },
            onComplete: { title: "<green>Go!</green>" },
            onCancel: { actionbar: "Race cancelled" },
          },
        },
      },
    ),
    example(
      "personal",
      "Player timers",
      "Each player gets ten minutes. Leaving the server pauses their timer. Display %{countdown:trial} to show the remaining time or its status.",
      {
        countdowns: {
          trial: {
            duration: "10m",
            scope: "player",
            start: "automatic",
            onDisconnect: "pause",
            persistent: true,
            format: "mm:ss",
            inactiveText: "Waiting",
            completedText: "Time up",
          },
        },
      },
    ),
    example(
      "deadline",
      "Fixed deadlines",
      "Replace both dates with the event times. A Boss bar linked to this timer measures progress over the hour from 18:00 to 19:00 in Copenhagen.",
      {
        countdowns: {
          final: {
            startsAt: "2030-07-12T18:00:00",
            deadline: "2030-07-12T19:00:00",
            timezone: "Europe/Copenhagen",
            start: "automatic",
            format: "compact",
          },
        },
      },
    ),
    example(
      "retention",
      "Ad hoc timers",
      "Keep a finished one-off timer available for ten minutes. This setting applies to timers created on demand outside the named countdowns map.",
      { adHocRetention: "10m" },
    ),
  ],
}
export const events: Record<string, Settings> = {
  "announcements.yml": announcements,
  "countdowns.yml": countdowns,
}
