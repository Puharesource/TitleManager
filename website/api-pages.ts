import { decodeHTML, escapeAttribute, escapeText } from "entities"
import { htmlText } from "./html-text"

const site = "https://titlemanager.tarkan.dev"

// Cloudflare Pages redirects HTML files to these public URLs.
export function apiPath(file: string) {
  return "/api/" + file.replace(/\/index\.html$/, "/").replace(/\.html$/, "")
}

function javaPage(html: string, path: string) {
  if (!path.includes("/") || path.startsWith("index-files/")) {
    const root = path.startsWith("index-files/") ? "../" : ""
    html = html.replaceAll(
      'href="package-summary.html"',
      'href="' + root + 'dev/tarkan/titlemanager/bukkit/api/package-summary.html"',
    )
  }
  return html
    .replace(/^<html /, "<!doctype html>\n<html ")
    .replace(
      "</head>",
      `
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <link rel="icon" href="/logo.svg">
    <style>
      main a[href], .indexContainer a[href] { text-decoration: underline; text-underline-offset: .15em }
      .indexContainer li a { display: inline-block; line-height: 28px }
      main .contentContainer > a[href^="index-"] { display: inline-flex; min-width: 28px; min-height: 32px; align-items: center; justify-content: center }
      .fixedNav { position: static; float: none; display: flow-root }
      .navPadding { display: none }
      main, .header, .contentContainer { overflow-wrap: anywhere; min-width: 0 }
      .contentContainer { overflow-x: auto }
      pre { white-space: pre-wrap; overflow-wrap: anywhere }
      @media (max-width: 720px) {
        .topNav, .subNav, .bottomNav { height: auto; overflow: auto; float: none; width: auto }
        .navListSearch { float: left; padding: 6px 0 }
        .subNav .navList { padding-inline: 5px }
      }
    </style></head>`,
    )
    .replaceAll('<section role="region">', "<section>")
    .replaceAll(/<script type="text\/javascript"><!--\s*\$\('\.navPadding'\)[^<]*<\/script>/g, "")
    .replaceAll('<script type="text/javascript" src=', '<script defer type="text/javascript" src=')
    .replaceAll("jquery/jquery-ui.js", "jquery/jquery-ui.min.js")
    .replaceAll("jquery/jquery-ui.css", "jquery/jquery-ui.min.css")
    .replaceAll(/<li><a href="(?:package|overview)-tree.html">Tree<\/a><\/li>/g, "")
}

export function dokkaPage(html: string) {
  // Start loading the fonts alongside Dokka's blocking styles and scripts.
  // A late font swap can wrap a package name and move every row below it.
  const root = html.match(/<link href="([^"]*ui-kit\/)ui-kit\.min\.css"/)?.[1]
  if (!root) throw new Error("Missing Dokka UI kit stylesheet")
  const fonts = ["inter-latin-400-normal", "inter-latin-600-normal"]
  if (html.includes('class="symbol monospace"')) fonts.push("jetbrains-mono-latin-400-normal")
  const preloads = fonts
    .map(
      (font) =>
        `<link rel="preload" as="font" type="font/woff2" crossorigin href="${root}fonts/${font}.woff2">`,
    )
    .join("\n")
  const tabs = html
    .match(/<button class="section-tab" data-active="" data-togglable="([^"]+)"/)?.[1]
    .split(",")
  return html
    .replace("<head>", "<head>\n" + preloads)
    .replace(
      "</head>",
      `<style>
        :root { --code-area-punctuation: #60616b; --code-area-operator: #825524 }
        #sideMenu { --color-key-blue: #204ac4; --color-key-blue-hover: #254fa9 }
        :root.theme-dark { --code-area-keyword: #ffa663; --code-area-punctuation: #c2c6d1 }
        .main-content h2.api-subheading { font-size: 16px; line-height: 24px; margin-block: 24px }
        /* Lay out signatures before Dokka measures them and inserts indentation. */
        .symbol .parameters.wrapped > .parameter { display: inline }
        .symbol .parameters:has(.parameter + .parameter) > .parameter { display: block; padding-inline-start: 2ch }
        .symbol .parameters .nbsp-indent { display: none }
        @media (max-width: 700px) {
          .symbol .parameters > .parameter, .symbol .parameters.wrapped > .parameter {
            display: block; padding-inline-start: 2ch
          }
        }
      </style></head>`,
    )
    .replace('tabindex="1"', "")
    .replace(
      /<ul role="listbox" id="toc-listbox"([^>]*)>([\s\S]*?)<\/ul>/,
      '<div role="group" id="toc-listbox"$1>$2</div>',
    )
    .replace(
      'href="-start/index.html"><span><span>Start</span>',
      'href="-start/index.html"><span><span>CountdownTransition.Start</span>',
    )
    .replace('id="go-to-top-link"', 'id="go-to-top-link" aria-label="Back to content"')
    .replace(
      /<ul class="filter-section ([^>]+)>([\s\S]*?)<\/ul>(\s*<div class="dropdown--overlay"><\/div>\s*<\/div>\s*)<\/ul>/,
      '<div role="group" class="filter-section $1>$2</ul>$3</div>',
    )
    .replaceAll(/<h4 class="([^"]*)">([^<]+)<\/h4>/g, '<h2 class="api-subheading $1">$2</h2>')
    .replaceAll(/<div(?: class="[^"]*")? data-togglable="([^"]+)"/g, (original, group) =>
      tabs?.includes(group) ? original.replace("<div ", '<div data-active="" ') : original,
    )
}

export function apiPage(part: string, path: string, html: string) {
  if (path === "navigation.html")
    return html.replace(">Start</span>", ">CountdownTransition.Start</span>")
  const java = part === "javadoc"
  const library = part === "core" ? "shared core" : "Bukkit"
  const label = html
    .match(/<title>(.*?)<\/title>/)?.[1]
    .replace(/ \d+\.\S+ API\s*$/, "")
    .trim()
  if (!label) throw new Error("Missing API title in " + path)
  const breadcrumbs = html.match(/<div class="breadcrumbs">(.+?)<\/div>/)?.[1]
  const crumbs = breadcrumbs && htmlText(breadcrumbs).split("/").slice(1).join(".")
  const name = path === "index.html" ? "Overview" : crumbs || decodeHTML(label)
  const format = java ? "Javadoc" : "Dokka"
  const heading = "TitleManager " + library + " " + format
  const title = name + " · " + heading
  const url = new URL(apiPath(part + "/" + path), site).href
  const page = html.replace(
    /<title>.*?<\/title>/,
    () => `<title>${escapeText(title)}</title>
    <meta name="description" content="${heading} for ${escapeAttribute(name)}. Browse the API declarations and related types for plugin development.">
    <link rel="canonical" href="${url}">
    <link rel="ai-catalog" type="application/ai-catalog+json" href="/.well-known/ai-catalog.json">`,
  )
  return java ? javaPage(page, path) : dokkaPage(page)
}
