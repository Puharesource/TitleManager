import React, { useEffect, useRef, useState } from "react";
import styles from "./ChatPrompt.module.css";

export default function ChatPrompt({ text, label }: { text: string; label: string }) {
  const details = useRef<HTMLDetailsElement>(null);
  const field = useRef<HTMLTextAreaElement>(null);
  const [status, setStatus] = useState("");

  useEffect(() => {
    if (!status) return;
    const timeout = window.setTimeout(() => setStatus(""), 6000);
    return () => window.clearTimeout(timeout);
  }, [status]);

  async function copy() {
    try {
      await navigator.clipboard.writeText(text);
      setStatus("Copied. Paste into your chat.");
    } catch {
      if (!details.current || !field.current) return;
      details.current.open = true;
      field.current.focus();
      field.current.select();
      setStatus("Clipboard blocked. Copy the selected text manually.");
    }
  }

  return (
    <div className={styles.prompt}>
      <div className={styles.actions}>
        <button type="button" onClick={copy}>Copy {label}</button>
        <span role="status">{status}</span>
      </div>
      <details ref={details}>
        <summary>Read the {label}</summary>
        <textarea readOnly aria-label={label} ref={field} rows={10} value={text} />
      </details>
    </div>
  );
}
