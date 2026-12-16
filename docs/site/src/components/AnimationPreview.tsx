import type { ReactNode } from "react";
import { useEffect, useMemo, useRef, useState } from "react";
import { TitleManagerCoreApi } from "@titlemanager/core";

type TimelineFrame = {
  startMilliseconds: number;
  endMilliseconds?: number | null;
  text: string;
};

type AnimationPreviewProps = {
  title?: string;
  text?: string;
  scale?: number;
  kind?: "timeline" | "cycle" | "gradient" | "cgradient";
  label?: string;
  gradient?: string;
  colorSpace?: "HSL" | "HSL Long" | "OKLCH" | "OKLCH Long";
  precision?: number;
  separator?: string;
  preset?: "left-to-right" | "right-to-left";
  autoplay?: boolean;
};

const api = TitleManagerCoreApi.getInstance();

const defaultLimits = {
  maxInputCharacters: 10_000,
  maxLines: 500,
  maxFrames: 2_000,
  maxOutputCharacters: 100_000,
};

const defaultGradient = ["#833AB4", "#FD1D1D", "#FCB045"];
const defaultGradientPrecision = 100;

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
};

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
  autoplay = true,
}: AnimationPreviewProps) {
  const frames = useMemo(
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
      }),
    [text, scale, kind, label, gradient, colorSpace, precision, separator, preset],
  );
  const totalMilliseconds = useMemo(() => calculateTotalMilliseconds(frames), [frames]);
  const [elapsedMilliseconds, setElapsedMilliseconds] = useState(0);
  const startedAt = useRef(0);

  useEffect(() => {
    startedAt.current = performance.now();
    setElapsedMilliseconds(0);

    if (!autoplay || frames.length <= 1) {
      return undefined;
    }

    let request = 0;
    const tick = (now: number) => {
      setElapsedMilliseconds(previewTime(now, startedAt.current, totalMilliseconds));
      request = requestAnimationFrame(tick);
    };

    request = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(request);
  }, [autoplay, frames, totalMilliseconds]);

  const activeFrame = findFrame(frames, elapsedMilliseconds);

  return (
    <div className="tm-animation-preview">
      {title ? <div className="tm-animation-preview__title">{title}</div> : null}
      <div className="tm-animation-preview__output">
        {activeFrame ? renderLegacySegments(activeFrame.text) : "No preview frames"}
      </div>
      <div className="tm-animation-preview__status">
        {totalMilliseconds === null
          ? `${elapsedMilliseconds}ms`
          : `${elapsedMilliseconds}ms / ${totalMilliseconds}ms`}
      </div>
    </div>
  );
}

function createFrames(
  props: Required<
    Pick<AnimationPreviewProps, "text" | "scale" | "kind" | "label" | "precision" | "separator">
  > &
    Pick<AnimationPreviewProps, "gradient" | "colorSpace" | "preset">,
): TimelineFrame[] {
  if (props.kind === "cycle") {
    return createCycleFrames(props);
  }
  if (props.kind === "gradient" || props.kind === "cgradient") {
    return createGradientFrames(props, props.kind === "cgradient");
  }

  const animationText = props.preset === undefined ? props.text : animationPresets[props.preset];
  const result = api.createAnimationTimelineWithSafetyLimits(
    animationText,
    props.scale,
    defaultLimits.maxInputCharacters,
    defaultLimits.maxLines,
    defaultLimits.maxFrames,
    defaultLimits.maxOutputCharacters,
  );

  if (!result.isSuccess) {
    return [
      {
        startMilliseconds: 0,
        endMilliseconds: null,
        text: result.errors.map((error) => error.message).join("\n"),
      },
    ];
  }

  return Array.from(result.frames, (frame) => ({
    startMilliseconds: frame.startMilliseconds,
    endMilliseconds: frame.endMilliseconds,
    text: frame.text,
  }));
}

function createCycleFrames(
  props: Pick<AnimationPreviewProps, "gradient" | "colorSpace" | "label" | "precision">,
): TimelineFrame[] {
  const colors = gradientColors(
    props.gradient,
    props.colorSpace,
    props.precision ?? defaultGradientPrecision,
  );
  const label = props.label ?? "████████";

  return colors.map((color, index) => ({
    startMilliseconds: index * 50,
    endMilliseconds: (index + 1) * 50,
    text: `${api.legacyRgbIntColorCode(color)}${label}`,
  }));
}

function createGradientFrames(
  props: Pick<
    AnimationPreviewProps,
    "gradient" | "colorSpace" | "precision" | "separator" | "text"
  >,
  clamped: boolean,
): TimelineFrame[] {
  const text = props.text ?? "Gradient text";
  const precision = clamped
    ? Array.from(text).length + 1
    : (props.precision ?? defaultGradientPrecision);
  const colors = gradientColors(props.gradient, props.colorSpace, precision);

  return colors.map((_, frameIndex) => ({
    startMilliseconds: frameIndex * 50,
    endMilliseconds: (frameIndex + 1) * 50,
    text: colorText(text, props.separator ?? "", colors, frameIndex),
  }));
}

function gradientColors(
  gradient: string | undefined,
  colorSpace: AnimationPreviewProps["colorSpace"],
  precision: number,
): number[] {
  const stops = gradient
    ?.split(",")
    .map((color) => color.trim())
    .filter(Boolean);
  const base = stops && stops.length >= 2 ? stops : defaultGradient;
  const mirrored = [...base, ...base.slice(0, -1).reverse()];
  const sampler = api.createGradient(mirrored, colorSpace ?? "HSL");
  return Array.from({ length: precision }, (_, index) => sampler.sampleRgb(index / precision));
}

function colorText(text: string, separator: string, colors: number[], frameIndex: number): string {
  return Array.from(text)
    .map(
      (character, textIndex) =>
        `${api.legacyRgbIntColorCode(colors[(frameIndex + textIndex) % colors.length])}${separator}${character}`,
    )
    .join("");
}

function calculateTotalMilliseconds(frames: TimelineFrame[]): number | null {
  const lastFrame = frames[frames.length - 1];
  return lastFrame?.endMilliseconds ?? null;
}

function previewTime(now: number, startedAt: number, totalMilliseconds: number | null): number {
  const elapsed = Math.max(0, Math.floor(now - startedAt));
  return totalMilliseconds !== null && totalMilliseconds > 0
    ? elapsed % totalMilliseconds
    : elapsed;
}

function findFrame(frames: TimelineFrame[], milliseconds: number): TimelineFrame | null {
  const activeFrame = frames.find(
    (frame) =>
      frame.startMilliseconds <= milliseconds &&
      (frame.endMilliseconds == null || milliseconds < frame.endMilliseconds),
  );

  if (activeFrame !== undefined) {
    return activeFrame;
  }

  for (let index = frames.length - 1; index >= 0; index -= 1) {
    if (frames[index].startMilliseconds <= milliseconds) {
      return frames[index];
    }
  }

  return frames[0] ?? null;
}

function renderLegacySegments(text: string): ReactNode[] {
  return api.renderLegacyText(text).map((segment, index) => {
    const decorations = [];
    if (segment.underlined) {
      decorations.push("underline");
    }
    if (segment.strikethrough) {
      decorations.push("line-through");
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
    );
  });
}
