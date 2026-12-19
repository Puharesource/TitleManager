import { execFile } from "node:child_process"
import { readFileSync } from "node:fs"
import { promisify } from "node:util"
import { chromium } from "@playwright/test"
import { preview } from "vite-plus"

const run = promisify(execFile)
const paths = Array.from(
  readFileSync("dist/sitemap.xml", "utf8").matchAll(/<loc>(.*?)<\/loc>/g),
  (match) => new URL(match[1]).pathname,
)
const options = process.argv.slice(2)
const requested = options.filter((option) => option.startsWith("/"))
const targets = requested.length
  ? requested
  : paths.filter((path) => options.includes("--all") || !path.startsWith("/api/"))
for (const path of targets) {
  if (!paths.includes(path)) throw new Error("Missing from sitemap: " + path)
}

// Run one navigation at a time so tabs don't compete for CPU or bandwidth.
const server = await preview({ preview: { host: "127.0.0.1" } })
try {
  const origin = server.resolvedUrls.local[0]
  for (const profile of ["mobile", "desktop"]) {
    for (const path of targets) {
      const { stdout } = await run(
        "bunx",
        [
          "lighthouse@13.9.1",
          new URL(path, origin).href,
          "--quiet",
          "--output=json",
          "--chrome-flags=--headless=new",
          ...(profile === "desktop" ? ["--preset=desktop"] : []),
        ],
        {
          env: { ...process.env, CHROME_PATH: chromium.executablePath() },
          maxBuffer: 16 * 1024 * 1024,
        },
      )
      const report = JSON.parse(stdout)
      if (report.runtimeError) throw new Error(report.runtimeError.message)
      const failures = new Set()
      const scores = Object.entries(report.categories).map(([name, category]) => {
        if (category.score !== 1) {
          process.exitCode = 1
          for (const { id, weight } of category.auditRefs) {
            const audit = report.audits[id]
            if (weight && audit.score != null && audit.score < 1)
              failures.add([audit.title, audit.displayValue].filter(Boolean).join(" "))
          }
        }
        return name + "=" + Math.round(category.score * 100)
      })
      console.log(profile, path, ...scores)
      for (const failure of failures) console.log("  " + failure)
    }
  }
} finally {
  await server.close()
}
