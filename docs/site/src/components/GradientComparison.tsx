import { useState } from "react";
import { TitleManagerCoreApi } from "@titlemanager/core";

const api = TitleManagerCoreApi.getInstance();
const palettes = [
  { name: "Pink to mint", stops: ["#ff6a90", "#42ebcf"] },
  { name: "Across zero", stops: ["oklch(74% .18 350)", "oklch(74% .18 10)"] },
  { name: "Full turn", stops: ["oklch(74% .18 20)", "oklch(74% .18 20)"] },
  { name: "Fade to gray", stops: ["oklch(74% .18 20)", "#b9b9b9"] },
];
const letters = Array.from("TitleManager!");

export default function GradientComparison() {
  const [selected, setSelected] = useState(0);
  const { stops } = palettes[selected];

  return (
    <figure className="tm-animation-preview tm-comparison">
      <figcaption>
        <label>
          Palette
          <select value={selected} onChange={(event) => setSelected(Number(event.target.value))}>
            {palettes.map(({ name }, index) => (
              <option key={name} value={index}>
                {name}
              </option>
            ))}
          </select>
        </label>
        <div className="tm-comparison__stops">
          <span>{stops[0]}</span> → <span>{stops[1]}</span>
        </div>
      </figcaption>
      {["RGB", "HSL", "OKLCH", "OKLCH Long"].map((mode) => {
        const sampler = api.createGradient(stops, mode);
        const colorAt = (t: number) => `#${sampler.sampleRgb(t).toString(16).padStart(6, "0")}`;
        return (
          <div className="tm-comparison__row" key={mode}>
            <strong>{mode}</strong>
            <div className="tm-animation-preview__output">
              {letters.map((letter, index) => (
                <span key={index} style={{ color: colorAt(index / (letters.length - 1)) }}>
                  {letter}
                </span>
              ))}
            </div>
          </div>
        );
      })}
    </figure>
  );
}
