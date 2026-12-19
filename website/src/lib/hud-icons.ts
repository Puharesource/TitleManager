// Match Lucide's 24-unit grid, rounded ends and two-unit strokes.
function glyph(shapes: string) {
  return {
    body: `<g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${shapes}</g>`,
  }
}

export const hudIcons = {
  prefix: "tm",
  width: 24,
  height: 24,
  icons: {
    welcome: glyph(`
      <path d="M2 18q1 2 3 3M18 2q2 0 3 1M8 15l-4-4a1.5 1.5 0 0 1 2.12-2.12L9 11.76M6.12 8.88 4.7 7.46a1.5 1.5 0 0 1 2.12-2.12l4.3 4.3M7 5.52a1.5 1.5 0 0 1 2.12-2.12l4.12 4.12M10.5 4.78a1.5 1.5 0 0 1 2.12-2.12l5.5 5.5-.2-1c-.4-2.2 2.5-2.7 3-.6l.82 5a8.6 8.6 0 0 1-14.58 7.5L3.5 15.4a1.5 1.5 0 0 1 2.12-2.12L8 15"/>
    `),
    sidebar: glyph(`
      <rect x="2" y="3" width="20" height="18" rx="2"/>
      <path d="M11 3v18m4-13h3m-3 4h3m-3 4h2"/>
    `),
    actionbar: glyph(`
      <path d="M8 5V3h8v2m-4-2v7m-2 0h4"/>
      <rect x="2" y="14" width="20" height="7" rx="1.5"/>
      <path d="M9 14v7m6-7v7"/>
    `),
    "boss-bar": glyph(`
      <path d="m4 3 3 2h10l3-2-2 4v3l-2 2H8l-2-2V7Zm5 5 1 1m5-1-1 1"/>
      <rect x="2" y="16" width="20" height="5" rx="1"/>
      <path d="M3 16h11v5H3z" fill="currentColor" stroke="none"/>
    `),
  },
}
