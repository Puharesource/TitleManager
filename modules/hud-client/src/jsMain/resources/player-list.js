'use strict';

const listToggle = document.getElementById('toggleList');
listToggle.onclick = () => {
    listToggle.setAttribute('aria-pressed', listToggle.getAttribute('aria-pressed') !== 'true');
    showPlayerList();
    showPreviewWarnings();
    scrambleText();
};

function showPlayerList() {
    const overlay = byId('playerList');
    overlay.replaceChildren();
    listToggle.disabled = !recipient.value;
    const list = client.playerList(!listToggle.disabled && listToggle.getAttribute('aria-pressed') === 'true');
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
        for (const { name, ping } of players) {
            const row = element('div', '');
            row.append(element('span', name));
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
