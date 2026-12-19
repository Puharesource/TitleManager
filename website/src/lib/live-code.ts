import type { LiveLanguage } from "./syntax"

export function liveCode(pre: HTMLElement, lang: LiveLanguage) {
  const disclosure = pre.closest("ui-collapsible")!
  pre.classList.add("shiki")
  pre.dataset.language = lang
  let source = ""
  let pending = false

  // The text is immediately copyable. Only load Shiki for an expanded file,
  // and use the latest edit if the content changes while the module loads.
  async function highlight() {
    if (pending) return
    pending = true
    try {
      const { tokens } = await import("./syntax")
      if (!pre.isConnected || !disclosure.open) return
      const fragment = document.createDocumentFragment()
      for (const { content, color } of tokens(source, lang)) {
        if (!color) fragment.append(content)
        else {
          const span = document.createElement("span")
          span.style.color = color
          span.textContent = content
          fragment.append(span)
        }
      }
      pre.replaceChildren(fragment)
    } catch (error) {
      // Editing and copying must keep working if the optional chunk fails to load.
      console.warn("Could not highlight the configuration", error)
    } finally {
      pending = false
    }
  }
  disclosure.addEventListener("openchange", (event) => {
    if (event.detail.value) void highlight()
  })
  return (value: string) => {
    source = value
    pre.textContent = value
    if (disclosure.open) void highlight()
  }
}
