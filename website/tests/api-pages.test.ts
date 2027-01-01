import { expect, test } from "vite-plus/test"
import { apiPage } from "../api-pages"

test("API metadata preserves breadcrumb text without interpreting it as markup", () => {
  const html = `<head><title>Example</title></head>
    <div class="breadcrumbs"><a href="/">Root</a>/<span title="a > b">A &amp; B</span>/&lt;T&gt; &quot;name&quot;</div>`
  const page = apiPage("javadoc", "example.html", html)
  expect(page).toContain('<title>A &amp; B.&lt;T&gt; "name" · TitleManager Bukkit Javadoc</title>')
  expect(page).toContain(
    'content="TitleManager Bukkit Javadoc for A &amp; B.&lt;T&gt; &quot;name&quot;.',
  )
})
