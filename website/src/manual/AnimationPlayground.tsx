import { useMemo, useState } from "react"
import AnimationPreview, { defaultLimits } from "./AnimationPreview"

const fields = [
  ["maxInputCharacters", "Maximum input characters"],
  ["maxLines", "Maximum lines"],
  ["maxFrames", "Maximum frames"],
  ["maxOutputCharacters", "Maximum output characters"],
] as const

const examples = [
  {
    label: "Shine",
    text: "${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}",
  },
  {
    label: "Marquee",
    text: "${marquee:[0;2;0][20]Scrolling text}",
  },
  {
    label: "Text write",
    text: "${text_write:Typed text}",
  },
  {
    label: "Countdown",
    text: "${countdown:10}",
  },
  {
    label: "Multiline",
    text: "[0;20;0]&bWelcome\n[0;20;0]&7Enjoy your stay",
  },
]

export default function AnimationPlayground() {
  const [text, setText] = useState(examples[0].text)
  const [scale, setScale] = useState(50)
  const [limits, setLimits] = useState(defaultLimits)
  const [error, setError] = useState("")
  async function importTimeline(file: File) {
    try {
      if (file.size > 2_000_000) throw Error()
      const data = JSON.parse(await file.text())
      if (typeof data.text !== "string" || data.text.length > defaultLimits.maxInputCharacters)
        throw Error()
      const next = { ...defaultLimits }
      for (const [key] of fields) {
        const value = data.limits?.[key]
        if (Number.isSafeInteger(value) && value >= 1) next[key] = Math.min(value, next[key])
      }
      setLimits(next)
      setText(data.text)
      setScale(clampScale(data.timingScale))
      setError("")
    } catch {
      setError(
        "Choose a timeline JSON file up to 2 MB with up to 10,000 characters of animation text.",
      )
    }
  }
  const lineCount = useMemo(() => text.split("\n").length, [text])
  const characterCount = text.length

  return (
    <section className="tm-animation-playground">
      <div className="tm-animation-playground__controls">
        <label className="tm-animation-playground__field">
          <span>Animation text</span>
          <textarea
            value={text}
            rows={8}
            spellCheck={false}
            onChange={(event) => setText(event.target.value)}
          />
        </label>

        <label className="tm-animation-playground__field">
          <span>Timing scale</span>
          <input
            type="number"
            min={1}
            max={1000}
            value={scale}
            onChange={(event) => setScale(clampScale(event.target.valueAsNumber))}
          />
        </label>

        <div className="tm-animation-playground__examples" aria-label="Example animations">
          {examples.map((example) => (
            <button key={example.label} type="button" onClick={() => setText(example.text)}>
              {example.label}
            </button>
          ))}
        </div>

        <details>
          <summary>Preview safety limits</summary>
          {fields.map(([key, label]) => (
            <label key={key} className="tm-animation-playground__field">
              {label}
              <input
                type="number"
                min={1}
                max={defaultLimits[key]}
                value={limits[key]}
                onChange={(event) => {
                  const value = Math.trunc(event.target.valueAsNumber) || 1
                  setLimits({ ...limits, [key]: Math.min(defaultLimits[key], Math.max(1, value)) })
                }}
              />
            </label>
          ))}
        </details>
        <label className="tm-animation-playground__field">
          Import timeline JSON
          <input
            type="file"
            accept=".json,application/json"
            onChange={(event) => {
              const file = event.target.files?.[0]
              if (file) void importTimeline(file)
              event.target.value = ""
            }}
          />
        </label>
        {error && <p role="alert">{error}</p>}
        <p className="tm-animation-playground__meta">
          {characterCount} characters · {lineCount} {lineCount === 1 ? "line" : "lines"}
        </p>
      </div>

      <AnimationPreview controls limits={limits} title="Live preview" text={text} scale={scale} />
    </section>
  )
}

function clampScale(value: number): number {
  if (!Number.isFinite(value)) {
    return 50
  }

  return Math.min(1000, Math.max(1, Math.trunc(value)))
}
