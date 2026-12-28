import { useEffect, useRef, useState } from "react"
import styles from "./ChatPrompt.module.css"

export default function ChatPrompt({ text, label }: { text: string; label: string }) {
  const details = useRef<HTMLDetailsElement>(null)
  const field = useRef<HTMLTextAreaElement>(null)
  const [ready, setReady] = useState(false)
  useEffect(() => setReady(true), [])
  const [status, setStatus] = useState<"copied" | "blocked" | null>(null)

  useEffect(() => {
    if (status !== "copied") return
    const timeout = window.setTimeout(() => setStatus(null), 6000)
    return () => window.clearTimeout(timeout)
  }, [status])

  async function copy() {
    try {
      await navigator.clipboard.writeText(text)
      setStatus("copied")
    } catch {
      if (!details.current || !field.current) return
      details.current.open = true
      field.current.focus()
      field.current.select()
      setStatus("blocked")
    }
  }

  return (
    <div className={styles.prompt}>
      <div className={styles.actions}>
        <button type="button" disabled={!ready} onClick={copy}>
          Copy {label}
        </button>
        <span role="status">
          {status === "copied" && "Copied. Paste into your chat."}
          {status === "blocked" && "Clipboard blocked. Copy the selected text manually."}
        </span>
      </div>
      <details ref={details}>
        <summary>Read the {label}</summary>
        <textarea readOnly aria-label={label} ref={field} rows={10} value={text} />
      </details>
    </div>
  )
}
