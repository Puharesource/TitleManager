import type { APIRoute } from "astro"
import { landscape } from "../../../scenery"
import { designs } from "../../lib/content"

export function getStaticPaths() {
  return designs.map((_, i) => ({ params: { scene: String(i) } }))
}

export const GET: APIRoute = ({ params }) =>
  new Response(landscape(Number(params.scene), true), {
    headers: { "Content-Type": "image/svg+xml" },
  })
