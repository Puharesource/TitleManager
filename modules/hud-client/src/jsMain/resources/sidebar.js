'use strict';

const palette = {
    black: '#000', dark_blue: '#00a', dark_green: '#0a0', dark_aqua: '#0aa',
    dark_red: '#a00', dark_purple: '#a0a', gold: '#fa0', gray: '#aaa',
    dark_gray: '#555', blue: '#55f', green: '#5f5', aqua: '#5ff',
    red: '#f55', light_purple: '#f5f', yellow: '#ff5', white: '#fff'
};
const legacyColors = Object.values(palette);

function formattedText(text, runs) {
    const line = document.createDocumentFragment();
    for (const run of runs ?? [{text}]) {
        if (run.image) {
            line.append(previewObject(run));
            continue;
        }
        const style = {};
        if (run.color && run.color !== 'reset') style.color = palette[run.color] ?? run.color;
        if (run.bold) style.fontWeight = 'bold';
        if (run.italic) style.fontStyle = 'italic';
        if (run.underlined || run.strikethrough) {
            style.textDecorationLine = [run.underlined && 'underline', run.strikethrough && 'line-through']
                .filter(Boolean).join(' ');
        }
        appendRun(line, run, style);
    }
    return line;
}

// Minecraft packs ARGB into a signed integer. CSS expects the alpha byte last.
function textShadow(shadow) {
    if (shadow === 0) return 'none';
    const argb = (shadow >>> 0).toString(16).padStart(8, '0');
    return 'var(--shadow-offset) #' + argb.slice(2) + argb.slice(0, 2);
}

// Some paths carry literal section codes even inside a component.
function appendRun(line, {text, font, obfuscated, shadow}, style) {
    const override = shadow == null ? null : textShadow(shadow);
    for (const token of text.split(/(§x(?:§[0-9a-f]){6}|§[0-9a-fk-or])/i)) {
        if (!token) continue;
        if (!/^§[0-9a-fk-orx]/i.test(token)) {
            const struck = style.textDecorationLine?.includes('line-through');
            for (const part of struck ? token.match(/-+|[^-]+/g) : [token]) {
                const span = document.createElement('span');
                span.textContent = part;
                if (obfuscated) span.dataset.obfuscated = part;
                if (font && font !== 'minecraft:default') span.dataset.previewFont = font;
                Object.assign(span.style, style);
                if (!obfuscated && struck && part.startsWith('-')) {
                    // Keep the glyph advances, but paint only the strike. The bundled
                    // font's hyphen sits above the browser's line-through.
                    span.className = 'struck-dashes';
                    span.style.textDecorationColor = style.color ?? '#fff';
                    span.style.color = 'transparent';
                    if (override) span.style.filter = shadow === 0 ? 'none' : 'drop-shadow(' + override + ')';
                } else if (override) span.style.textShadow = override;
                line.append(span);
            }
            continue;
        }
        const code = token[1].toLowerCase();
        if (code === 'k') obfuscated = true;
        else if (code === 'l') style.fontWeight = 'bold';
        else if (code === 'o') style.fontStyle = 'italic';
        else if (code === 'n' || code === 'm') {
            const decoration = code === 'n' ? 'underline' : 'line-through';
            const applied = style.textDecorationLine ?? '';
            if (!applied.includes(decoration)) style.textDecorationLine = (applied + ' ' + decoration).trim();
        }
        else {
            obfuscated = false;
            if (code === 'r') style = {};
            else if (code === 'x') style = { color: '#' + token.slice(2).replaceAll('§', '') };
            else style = { color: legacyColors[parseInt(code, 16)] };
        }
    }
}

// Use a repeatable sequence tied to client time, even while the server is lagging.
function scrambleText() {
    const glyphs = 'ABCDEFGHJKLMNOPQRSTUVWXYZ0123456789';
    const frame = Math.floor(elapsed / 50);
    for (const span of byId('viewport').querySelectorAll('[data-obfuscated]')) {
        span.textContent = span.dataset.obfuscated.replace(/\S/gu, (char, index) =>
            glyphs[(char.codePointAt(0) + index * 7 + frame * 13) % glyphs.length]);
    }
}

function renderSidebar(sidebar) {
    const board = document.getElementById('sidebar');
    board.replaceChildren();
    if (!sidebar || !sidebar.rows.length) return;
    const heading = document.createElement('div');
    heading.append(formattedText(sidebar.title, sidebar.titleRuns));
    board.append(heading);
    for (const row of sidebar.rows) {
        const line = document.createElement('div');
        const text = document.createElement('span');
        text.append(formattedText(row.text, row.textRuns));
        line.append(text);
        // A formatting-only value has no glyphs and must not add a column gap.
        const runs = row.value && formattedText(row.value, row.valueRuns);
        if (runs?.firstChild) {
            const value = document.createElement('span');
            value.className = 'score';
            value.append(runs);
            line.append(value);
        }
        board.append(line);
    }
}
