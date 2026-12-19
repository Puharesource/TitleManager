import "@ui-sdk/web/select"

export const choice = (id: string) =>
  document.querySelector<HTMLElementTagNameMap["ui-select"]>("#" + id)!
export function replaceChoices(id: string, values: string[]) {
  const menu = choice(id)
  const previous = String(menu.value)
  menu.items = values
  menu.value = values.includes(previous) ? previous : (values[0] ?? null)
  menu.disabled = !values.length
}
