'use strict';

function element(tag, text) {
    const node = document.createElement(tag);
    node.textContent = text;
    return node;
}

function drawBars(stack, bars, guiHeight, formattedText) {
    stack.replaceChildren();
    // The client stops drawing at one third of the screen. The other
    // bars remain active, including their effects, when changing scale.
    for (const bar of bars) {
        if (12 + 19 * stack.childElementCount >= Math.floor(guiHeight / 3)) break;
        const row = element('div', '');
        row.append(formattedText(bar.text, bar.runs));
        const track = element('div', '');
        track.setAttribute('role', 'progressbar');
        track.setAttribute('aria-label', row.textContent);
        track.setAttribute('aria-valuenow', String(bar.progress * 100));
        track.dataset.color = bar.color;
        const fill = element('div', '');
        // The progress edge advances in whole GUI pixels.
        fill.style.width = Math.round(bar.progress * 182) / 182 * 100 + '%';
        track.append(fill);
        for (let i = 1; i < bar.segments; i++) {
            const divider = element('span', '');
            // The frame takes one pixel off either end of the 182-pixel sprite.
            divider.style.left = (1 + i * 180 / bar.segments) / 182 * 100 + '%';
            track.append(divider);
        }
        row.append(track);
        stack.append(row);
    }
}

function drawBoard(board, sidebar, formattedText) {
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

function drawList(overlay, list, formattedText) {
    overlay.replaceChildren();
    overlay.hidden = !list;
    if (!list) return;

    function panel(text, runs) {
        if (!text) return;
        const block = element('div', '');
        block.append(formattedText(text, runs));
        // Preserve the last empty line when a component ends with a newline.
        if (text.endsWith('\n')) block.append('\u200b');
        overlay.append(block);
    }

    panel(list.header, list.headerRuns);
    const roster = element('div', '');
    roster.className = 'roster';
    for (const players of list.columns) {
        const column = element('div', '');
        for (const { name, ping, portrait } of players) {
            const row = element('div', '');
            const label = element('span', name);
            if (portrait) label.prepend(portrait);
            row.append(label);
            const signal = element('span', '');
            signal.className = 'signal';
            signal.title = ping + ' ms';
            for (const threshold of [Infinity, 1000, 600, 300, 150]) {
                const bar = element('span', '');
                if (ping < threshold) bar.className = 'lit';
                signal.append(bar);
            }
            row.append(signal);
            column.append(row);
        }
        roster.append(column);
    }
    const background = element('div', '');
    background.append(roster);
    overlay.append(background);
    panel(list.footer, list.footerRuns);
}
