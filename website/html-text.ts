import { DomUtils, parseDocument } from "htmlparser2"

export function htmlText(html: string) {
  return DomUtils.textContent(parseDocument(html))
}
