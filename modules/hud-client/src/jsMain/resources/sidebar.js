'use strict';

function formattedText(text) {
    const line = document.createDocumentFragment();
    const palette = [
        '#000', '#00a', '#0a0', '#0aa', '#a00', '#a0a', '#fa0', '#aaa',
        '#555', '#55f', '#5f5', '#5ff', '#f55', '#f5f', '#ff5', '#fff'
    ];
    let style = {};
    for (const token of text.split(/(§x(?:§[0-9a-f]){6}|§[0-9a-fk-or])/i)) {
        if (!token) continue;
        if (!/^§[0-9a-fk-orx]/i.test(token)) {
            const struck = style.textDecorationLine?.includes('line-through');
            for (const part of struck ? token.match(/-+|[^-]+/g) : [token]) {
                const span = document.createElement('span');
                span.textContent = part;
                Object.assign(span.style, style);
                if (struck && part.startsWith('-')) {
                    // Keep the glyph advances, but paint only the strike. The bundled
                    // font's hyphen sits above the browser's line-through.
                    span.className = 'struck-dashes';
                    span.style.textDecorationColor = style.color ?? '#fff';
                    span.style.color = 'transparent';
                }
                line.append(span);
            }
            continue;
        }
        const code = token[1].toLowerCase();
        if (code === 'l') style.fontWeight = 'bold';
        else if (code === 'o') style.fontStyle = 'italic';
        else if (code === 'n' || code === 'm') {
            const decoration = code === 'n' ? 'underline' : 'line-through';
            const applied = style.textDecorationLine ?? '';
            if (!applied.includes(decoration)) style.textDecorationLine = (applied + ' ' + decoration).trim();
        }
        else if (code === 'r') style = {};
        else if (code === 'x') style = { color: '#' + token.slice(2).replaceAll('§', '') };
        else if (code !== 'k') style = { color: palette[parseInt(code, 16)] };
    }
    return line;
}

function renderSidebar(sidebar) {
    const board = document.getElementById('sidebar');
    board.replaceChildren();
    if (!sidebar || !sidebar.rows.length) return;
    const heading = document.createElement('div');
    heading.append(formattedText(sidebar.title));
    board.append(heading);
    for (const row of sidebar.rows) {
        const line = document.createElement('div');
        const text = document.createElement('span');
        text.append(formattedText(row.text));
        line.append(text);
        if (row.score !== null) {
            const number = document.createElement('span');
            number.className = 'score';
            number.textContent = row.score;
            line.append(number);
        }
        board.append(line);
    }
}
