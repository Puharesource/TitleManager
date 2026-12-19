import { zipSync, strToU8 } from "fflate"
export function download(files: Record<string, string>, name: string) {
  const bytes = zipSync(Object.fromEntries(Object.entries(files).map(([k, v]) => [k, strToU8(v)])))
  save(new Blob([new Uint8Array(bytes)], { type: "application/zip" }), name + ".zip")
}

export function downloadYaml(name: string, yaml: string) {
  save(new Blob([yaml], { type: "application/yaml;charset=utf-8" }), name)
}

function save(blob: Blob, name: string) {
  const link = document.createElement("a")
  link.href = URL.createObjectURL(blob)
  link.download = name
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href), 10000)
}
