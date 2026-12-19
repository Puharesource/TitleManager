import "@ui-sdk/web/button"

export function onAction(button: HTMLElement, run: () => void) {
  button.closest("ui-button")!.addEventListener("action", run)
}

export function onFrameStep(playback: HTMLElement, step: (delta: number) => void) {
  const panel = playback.closest(".sample, .preview")!
  for (const button of panel.querySelectorAll<HTMLElement>("[data-step]")) {
    onAction(button, () => step(Number(button.dataset.step)))
  }
  playback.addEventListener("keydown", (event) => {
    if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") return
    event.preventDefault()
    step(event.key === "ArrowLeft" ? -1 : 1)
  })
}
