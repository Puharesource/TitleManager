import type { ReactNode } from "react"
import { useEffect, useMemo, useState } from "react"
import { NamedGradient, core as api } from "../generated/hud.mjs"

type TimelineFrame = {
  startMilliseconds: number
  endMilliseconds?: number | null
  text: string
}

type AnimationPreviewProps = {
  title?: string
  text?: string
  scale?: number
  kind?: "timeline" | "cycle" | "gradient" | "cgradient"
  label?: string
  gradient?: string
  colorSpace?: "HSL" | "HSL Long" | "OKLCH" | "OKLCH Long"
  precision?: number
  separator?: string
  preset?: "left-to-right" | "right-to-left"
  controls?: boolean
  limits?: typeof defaultLimits
  autoplay?: boolean
}

export const defaultLimits = {
  maxInputCharacters: 10_000,
  maxLines: 500,
  maxFrames: 2_000,
  maxOutputCharacters: 100_000,
}

const defaultGradient = ["#833AB4", "#FD1D1D", "#FCB045"]
const defaultGradientPrecision = 100

const animationPresets: Record<NonNullable<AnimationPreviewProps["preset"]>, string> = {
  "left-to-right": [
    "[0;5;0]&7&b-&7---------",
    "[0;2;0]&7-&b-&7--------",
    "[0;2;0]&7--&b-&7-------",
    "[0;2;0]&7---&b-&7------",
    "[0;2;0]&7----&b-&7-----",
    "[0;2;0]&7-----&b-&7----",
    "[0;2;0]&7------&b-&7---",
    "[0;2;0]&7-------&b-&7--",
    "[0;2;0]&7--------&b-&7-",
    "[0;5;0]&7---------&b-&7",
    "[0;2;0]&7--------&b-&7-",
    "[0;2;0]&7-------&b-&7--",
    "[0;2;0]&7------&b-&7---",
    "[0;2;0]&7-----&b-&7----",
    "[0;2;0]&7----&b-&7-----",
    "[0;2;0]&7---&b-&7------",
    "[0;2;0]&7--&b-&7-------",
    "[0;2;0]&7-&b-&7--------",
  ].join("\n"),
  "right-to-left": [
    "[0;5;0]&7---------&b-&7",
    "[0;2;0]&7--------&b-&7-",
    "[0;2;0]&7-------&b-&7--",
    "[0;2;0]&7------&b-&7---",
    "[0;2;0]&7-----&b-&7----",
    "[0;2;0]&7----&b-&7-----",
    "[0;2;0]&7---&b-&7------",
    "[0;2;0]&7--&b-&7-------",
    "[0;2;0]&7-&b-&7--------",
    "[0;5;0]&7&b-&7---------",
    "[0;2;0]&7-&b-&7--------",
    "[0;2;0]&7--&b-&7-------",
    "[0;2;0]&7---&b-&7------",
    "[0;2;0]&7----&b-&7-----",
    "[0;2;0]&7-----&b-&7----",
    "[0;2;0]&7------&b-&7---",
    "[0;2;0]&7-------&b-&7--",
    "[0;2;0]&7--------&b-&7-",
  ].join("\n"),
}

export default function AnimationPreview({
  title,
  text = "",
  scale = 50,
  kind = "timeline",
  label = "████████",
  gradient,
  colorSpace,
  precision = defaultGradientPrecision,
  separator = "",
  preset,
  controls = false,
  limits = defaultLimits,
  autoplay = true,
}: AnimationPreviewProps) {
  const result = useMemo(
    () =>
      createFrames({
        text,
        scale,
        kind,
        label,
        gradient,
        colorSpace,
        precision,
        separator,
        preset,
        limits,
      }),
    [text, scale, kind, label, gradient, colorSpace, precision, separator, preset, limits],
  )
  const frames = typeof result === "string" ? [] : result
  const totalMilliseconds = calculateTotalMilliseconds(frames)
  const [elapsedMilliseconds, setElapsedMilliseconds] = useState(0)
  const [startedAt, setStartedAt] = useState<number | null>(null)
  const end = Math.max(
    0,
    totalMilliseconds === null ? (frames.at(-1)?.startMilliseconds ?? 0) : totalMilliseconds - 1,
  )
  const download = useMemo(() => {
    if (!controls || typeof result === "string" || !result.length) return null
    const json = JSON.stringify(
      { text, timingScale: scale, limits, totalMilliseconds, frames: result },
      null,
      2,
    )
    return "data:application/json;charset=utf-8," + encodeURIComponent(json)
  }, [controls, result, text, scale, limits, totalMilliseconds])

  useEffect(() => {
    const reduceMotion = matchMedia("(prefers-reduced-motion: reduce)").matches
    setStartedAt(autoplay && !(controls && reduceMotion) ? performance.now() : null)
    setElapsedMilliseconds(0)
  }, [autoplay, controls, result])

  useEffect(() => {
    if (startedAt === null || frames.length <= 1) return
    let request = 0
    const tick = (now: number) => {
      setElapsedMilliseconds(previewTime(now, startedAt, totalMilliseconds))
      request = requestAnimationFrame(tick)
    }
    request = requestAnimationFrame(tick)
    return () => cancelAnimationFrame(request)
  }, [startedAt, frames.length, totalMilliseconds])

  function seek(position: number) {
    setStartedAt(null)
    setElapsedMilliseconds(position)
  }

  const activeFrame = findFrame(frames, elapsedMilliseconds)

  return (
    <div className="tm-animation-preview">
      {title ? <div className="tm-animation-preview__title">{title}</div> : null}
      <div className="tm-animation-preview__output">
        {typeof result === "string"
          ? result
          : activeFrame
            ? renderLegacySegments(activeFrame.text)
            : "No preview frames"}
      </div>
      <div className="tm-animation-preview__status">
        {totalMilliseconds === null
          ? `${elapsedMilliseconds}ms`
          : `${elapsedMilliseconds}ms / ${totalMilliseconds}ms`}
      </div>
      {download && (
        <div className="tm-animation-playground__examples">
          {frames.length > 1 && (
            <>
              <input
                aria-label="Position in milliseconds"
                type="range"
                min={0}
                max={end}
                value={Math.min(end, elapsedMilliseconds)}
                onChange={(event) => seek(event.target.valueAsNumber)}
              />
              <button
                type="button"
                onClick={() =>
                  setStartedAt(startedAt === null ? performance.now() - elapsedMilliseconds : null)
                }
              >
                {startedAt === null ? "Play" : "Pause"}
              </button>
              <button type="button" onClick={() => seek(0)}>
                Restart
              </button>
            </>
          )}
          <a download="timeline.json" href={download}>
            Download timeline JSON
          </a>
        </div>
      )}
    </div>
  )
}

function createFrames(
  props: Required<
    Pick<
      AnimationPreviewProps,
      "text" | "scale" | "limits" | "kind" | "label" | "precision" | "separator"
    >
  > &
    Pick<AnimationPreviewProps, "gradient" | "colorSpace" | "preset">,
): TimelineFrame[] | string {
  if (props.kind === "cycle") {
    return createCycleFrames(props)
  }
  if (props.kind === "gradient" || props.kind === "cgradient") {
    return createGradientFrames(props, props.kind === "cgradient")
  }

  const animationText = props.preset === undefined ? props.text : animationPresets[props.preset]
  const result = api.createAnimationTimelineWithSafetyLimits(
    animationText,
    props.scale,
    props.limits.maxInputCharacters,
    props.limits.maxLines,
    props.limits.maxFrames,
    props.limits.maxOutputCharacters,
  )

  if (!result.isSuccess) return result.errors.map((error) => error.message).join("\n")

  return Array.from(result.frames, (frame) => ({
    startMilliseconds: frame.startMilliseconds,
    endMilliseconds: frame.endMilliseconds,
    text: frame.text,
  }))
}

function createCycleFrames(
  props: Pick<AnimationPreviewProps, "gradient" | "colorSpace" | "label" | "precision">,
): TimelineFrame[] {
  const gradient = namedGradient(props.gradient, props.colorSpace)
  const colors = gradient.sampleColors(props.precision ?? defaultGradientPrecision, true)
  const label = props.label ?? "████████"

  return colors.map((color, index) => ({
    startMilliseconds: index * 50,
    endMilliseconds: (index + 1) * 50,
    text: `${color}${label}`,
  }))
}

function createGradientFrames(
  props: Pick<
    AnimationPreviewProps,
    "gradient" | "colorSpace" | "precision" | "separator" | "text"
  >,
  clamped: boolean,
): TimelineFrame[] {
  const text = props.text ?? "Gradient text"
  const gradient = namedGradient(props.gradient, props.colorSpace)
  const precision = clamped
    ? gradient.clampedPrecision(text)
    : (props.precision ?? defaultGradientPrecision)
  const colors = gradient.sampleColors(precision, true)

  return colors.map((_, frameIndex) => ({
    startMilliseconds: frameIndex * 50,
    endMilliseconds: (frameIndex + 1) * 50,
    text: gradient.renderFrame(text, props.separator ?? "", colors, frameIndex),
  }))
}

function namedGradient(
  gradient: string | undefined,
  colorSpace: AnimationPreviewProps["colorSpace"],
): NamedGradient {
  const stops = gradient
    ?.split(",")
    .map((color) => color.trim())
    .filter(Boolean)
  const base = stops && stops.length >= 2 ? stops : defaultGradient
  return new NamedGradient(base, colorSpace ?? "HSL")
}

function calculateTotalMilliseconds(frames: TimelineFrame[]): number | null {
  const lastFrame = frames[frames.length - 1]
  return lastFrame?.endMilliseconds ?? null
}

function previewTime(now: number, startedAt: number, totalMilliseconds: number | null): number {
  const elapsed = Math.max(0, Math.floor(now - startedAt))
  return totalMilliseconds !== null && totalMilliseconds > 0 ? elapsed % totalMilliseconds : elapsed
}

function findFrame(frames: TimelineFrame[], milliseconds: number): TimelineFrame | null {
  const activeFrame = frames.find(
    (frame) =>
      frame.startMilliseconds <= milliseconds &&
      (frame.endMilliseconds == null || milliseconds < frame.endMilliseconds),
  )

  if (activeFrame !== undefined) {
    return activeFrame
  }

  for (let index = frames.length - 1; index >= 0; index -= 1) {
    if (frames[index].startMilliseconds <= milliseconds) {
      return frames[index]
    }
  }

  return frames[0] ?? null
}

function renderLegacySegments(text: string): ReactNode[] {
  return api.renderLegacyText(text).map((segment, index) => {
    const decorations = []
    if (segment.underlined) {
      decorations.push("underline")
    }
    if (segment.strikethrough) {
      decorations.push("line-through")
    }

    return (
      <span
        className={segment.obfuscated ? "tm-animation-preview__obfuscated" : undefined}
        key={index}
        style={{
          color: segment.color ?? undefined,
          fontWeight: segment.bold ? 700 : undefined,
          fontStyle: segment.italic ? "italic" : undefined,
          textDecoration: decorations.length > 0 ? decorations.join(" ") : undefined,
        }}
      >
        {segment.text}
      </span>
    )
  })
}
